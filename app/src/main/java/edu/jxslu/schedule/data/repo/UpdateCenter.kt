package edu.jxslu.schedule.data.repo

import android.os.SystemClock
import android.util.Log
import edu.jxslu.schedule.BuildConfig
import edu.jxslu.schedule.data.net.NetworkGuard
import edu.jxslu.schedule.data.net.allowsTraffic
import edu.jxslu.schedule.data.prefs.DisplayPrefsStore
import edu.jxslu.schedule.domain.UpdateCheck
import edu.jxslu.schedule.domain.UpdateManifest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 自动检查更新的唯一调度与状态源（DESIGN §3.3）。
 *
 * - 触发：回前台、防护解除、自动检查重新打开。10 分钟内不重复请求。
 * - 失败：30 秒起步指数退避、最长 30 分钟；成功、手动检查成功或关闭开关即清零。
 * - 结果：发现新版本只更新 [available]，由今日页顶部橙色卡片消费，不再自动弹窗。
 * - 「稍后更新」：同版本 24 小时内隐藏卡片；更高版本立即重新提示。手动检查不读延后。
 *
 * 网络请求全部在 [scope]（`Graph.appScope`）的 IO 线程上；[available] 只存内存，
 * 进程重启后由新一次检查恢复，不落盘旧清单。
 */
class UpdateCenter(
    private val scope: CoroutineScope,
    private val client: UpdateCheckClient,
    private val prefs: DisplayPrefsStore,
    private val currentVersionName: String = BuildConfig.VERSION_NAME,
    private val elapsedMillis: () -> Long = SystemClock::elapsedRealtime,
    private val wallMillis: () -> Long = System::currentTimeMillis,
) {
    private val stateLock = Any()
    private val checkMutex = Mutex()

    private val _available = MutableStateFlow<UpdateManifest?>(null)

    /** 今日页更新卡的数据源；null = 无更新 / 已稍后 / 检查失败。 */
    val available: StateFlow<UpdateManifest?> = _available.asStateFlow()

    @Volatile
    private var foreground = false

    private var lastAttemptElapsed = 0L
    private var failures = 0
    private var retryAtElapsed = 0L
    private var inFlight = false
    private var cachedManifest: UpdateManifest? = null
    private var retryJob: Job? = null

    init {
        // 防护解除（VPN / 代理关闭，或用户关闭检测）后若仍在前台，补查一次。
        scope.launch {
            NetworkGuard.state.collect { state ->
                if (state.allowsTraffic) autoCheckIfDue()
            }
        }
        // 开关关闭：收起卡片并撤掉待执行的重试；重新打开则立即按当前状态判断。
        scope.launch {
            prefs.autoUpdateCheckEnabled.collect { enabled ->
                if (!enabled) {
                    synchronized(stateLock) {
                        cachedManifest = null
                        failures = 0
                        retryAtElapsed = 0L
                        lastAttemptElapsed = 0L
                        retryJob?.cancel()
                        retryJob = null
                    }
                    _available.value = null
                } else {
                    autoCheckIfDue()
                }
            }
        }
    }

    /** 主界面回到前台：先用已有结果刷新卡片可见性，再按节流 / 退避决定是否检查。 */
    fun onForeground() {
        foreground = true
        scope.launch {
            refreshVisibility()
            autoCheckIfDue()
        }
    }

    /** 主界面退到后台：只撤定时重试；已经在飞的请求让它自然收尾，结果留给下次前台。 */
    fun onBackground() {
        foreground = false
        val pending = synchronized(stateLock) {
            retryJob.also { retryJob = null }
        }
        pending?.cancel()
    }

    /**
     * 关于页手动检查：绕过 10 分钟节流与「稍后更新」，也不增加自动失败的退避次数。
     * 与自动检查共用一把网络锁，同一时刻只跑一轮请求。
     */
    suspend fun checkNow(): UpdateCheckResult {
        val result = checkMutex.withLock { client.check() }
        when (result) {
            is UpdateCheckResult.UpdateAvailable -> {
                synchronized(stateLock) {
                    failures = 0
                    retryAtElapsed = 0L
                    cachedManifest = result.latest
                    lastAttemptElapsed = elapsedMillis()
                }
                refreshVisibility()
            }
            is UpdateCheckResult.UpToDate -> {
                synchronized(stateLock) {
                    failures = 0
                    retryAtElapsed = 0L
                    cachedManifest = null
                    lastAttemptElapsed = elapsedMillis()
                }
                _available.value = null
            }
            is UpdateCheckResult.Failed -> Unit
        }
        return result
    }

    /** 用户点「稍后更新」：立刻收起卡片，同版本 24 小时内不再自动出现。 */
    fun snooze(version: String) {
        if (_available.value?.version == version) _available.value = null
        scope.launch {
            runCatching {
                prefs.setUpdateSnooze(version, UpdateCheck.snoozeUntil(wallMillis()))
            }.onFailure { Log.w(TAG, "persist update snooze failed", it) }
        }
    }

    private suspend fun autoCheckIfDue() {
        if (!foreground) return
        if (NetworkGuard.isBlocked()) return
        if (!prefs.autoUpdateCheckEnabled.first()) return

        val now = elapsedMillis()
        var runNow = false
        var retryIn = 0L
        synchronized(stateLock) {
            if (!foreground || inFlight) return
            if (failures > 0) {
                val left = retryAtElapsed - now
                if (left > 0L) retryIn = left else runNow = true
            } else if (UpdateCheck.shouldAutoCheck(now, lastAttemptElapsed)) {
                runNow = true
            }
            if (runNow) {
                inFlight = true
                lastAttemptElapsed = now
            }
        }
        if (!runNow) {
            if (retryIn > 0L) scheduleRetry(retryIn)
            return
        }

        try {
            val result = checkMutex.withLock { client.check() }
            applyAutoResult(result)
        } finally {
            synchronized(stateLock) { inFlight = false }
        }
    }

    private suspend fun applyAutoResult(result: UpdateCheckResult) {
        // 请求在飞时用户可能刚关掉自动检查：迟到的结果不再出卡。
        if (!prefs.autoUpdateCheckEnabled.first()) return
        when (result) {
            is UpdateCheckResult.UpdateAvailable -> {
                synchronized(stateLock) {
                    failures = 0
                    retryAtElapsed = 0L
                    cachedManifest = result.latest
                }
                refreshVisibility()
                Log.i(TAG, "update available: ${result.latest.version}")
            }
            is UpdateCheckResult.UpToDate -> {
                synchronized(stateLock) {
                    failures = 0
                    retryAtElapsed = 0L
                    cachedManifest = null
                }
                _available.value = null
                Log.i(TAG, "update check: up to date (${result.latest.version})")
            }
            is UpdateCheckResult.Failed -> {
                val delayMs = synchronized(stateLock) {
                    failures++
                    val nextDelay = UpdateCheck.retryDelayMillis(failures)
                    retryAtElapsed = elapsedMillis() + nextDelay
                    nextDelay
                }
                Log.i(TAG, "update check failed; retry in ${delayMs / 1000}s")
                if (foreground) scheduleRetry(delayMs)
            }
        }
    }

    /** 读取延后记录，只在确实该展示时把清单交给今日页。 */
    private suspend fun refreshVisibility() {
        val manifest = synchronized(stateLock) { cachedManifest } ?: return
        val snooze = runCatching { prefs.updateSnooze() }.getOrNull()
        val visible = UpdateCheck.shouldShowUpdateCard(
            latestVersion = manifest.version,
            currentVersionName = currentVersionName,
            snoozedVersion = snooze?.version.orEmpty(),
            snoozedUntilWallMillis = snooze?.untilWallMillis ?: 0L,
            nowWallMillis = wallMillis(),
        )
        _available.value = if (visible) manifest else null
    }

    private fun scheduleRetry(delayMs: Long) {
        val job = scope.launch {
            delay(delayMs)
            autoCheckIfDue()
        }
        val previous = synchronized(stateLock) {
            retryJob.also { retryJob = job }
        }
        previous?.cancel()
    }

    private companion object {
        const val TAG = "UpdateCenter"
    }
}

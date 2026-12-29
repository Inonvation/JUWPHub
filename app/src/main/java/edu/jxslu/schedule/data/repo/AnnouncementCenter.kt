package edu.jxslu.schedule.data.repo

import android.os.SystemClock
import android.util.Log
import edu.jxslu.schedule.BuildConfig
import edu.jxslu.schedule.data.net.NetworkGuard
import edu.jxslu.schedule.data.net.allowsTraffic
import edu.jxslu.schedule.domain.AnnouncementPopup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean

/** 当前要展示的弹窗条目与进度（[index] 从 0 起，[total] 是本轮冷启动队列总数）。 */
data class AnnouncementPopupState(
    val current: AnnouncementPopup,
    val index: Int,
    val total: Int,
)

/**
 * 公告功能唯一的调度与状态源（DESIGN §3.34 / §4.53）。
 *
 * - 前台刷新：冷启动 / 回前台时触发，10 分钟内不重复请求；手动刷新绕过节流。
 * - 冷启动弹窗：每个进程只在第一次前台检查时组装一次队列（先等首轮拉取完成，最多几秒），
 *   之后同一次运行里新拉到的公告只更新角标、不打断用户，留到下次启动再弹。
 * - 「我知道了」：只把当前这条标记已读并从队列移除，下一条接着弹；不删除、不进收件箱。
 * - 返回 / 点外部：本次会话收起整个队列，不标已读，下次冷启动还会出现。
 * - 断网 / 镜像全失败：不产生新的未读、不清已读状态；已落库的未读仍按本次冷启动队列弹出
 *   （例如上次点返回没确认的条目），页面展示上次成功同步的本地历史。
 */
class AnnouncementCenter(
    private val scope: CoroutineScope,
    private val repository: AnnouncementRepository,
    private val client: AnnouncementClient,
    private val currentVersionName: String = BuildConfig.VERSION_NAME,
    private val wallMillis: () -> Long = System::currentTimeMillis,
    private val elapsedMillis: () -> Long = SystemClock::elapsedRealtime,
) {
    /** null = Room 首帧未到（页面显示骨架）；空快照 = 确实没有内容。 */
    val snapshot: StateFlow<AnnouncementSnapshot?> = repository.snapshot.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = null,
    )

    private val _popupState = MutableStateFlow<AnnouncementPopupState?>(null)
    val popupState: StateFlow<AnnouncementPopupState?> = _popupState.asStateFlow()

    /** 本轮弹窗队列的原始顺序（不随确认删除，进度用 index / total 表达）。 */
    private val popupLock = Any()
    private var popupItems: List<AnnouncementPopup> = emptyList()
    private var popupEpoch = 0L

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val refreshMutex = Mutex()
    private val firstLaunchDone = AtomicBoolean(false)
    private val seeded = AtomicBoolean(false)

    @Volatile
    private var foreground = false

    @Volatile
    private var lastAttemptElapsed = 0L

    init {
        // VPN / 代理拦截解除（含用户关闭检测）后若主界面在前台，补一次；首次启动被拦时尚未消费弹窗队列。
        scope.launch {
            NetworkGuard.state.collect { state ->
                if (state.allowsTraffic && foreground) onForeground()
            }
        }
    }

    /** 主界面回到前台（MainActivity.onResume）。 */
    fun onForeground() {
        foreground = true
        if (NetworkGuard.isBlocked()) return
        scope.launch {
            if (firstLaunchDone.compareAndSet(false, true)) {
                val epoch = synchronized(popupLock) { popupEpoch }
                refreshAuto()
                startPopupQueue(repository.pendingPopups(currentVersionName), epoch)
            } else {
                refreshAuto()
            }
        }
    }

    /** 主界面退到后台：只影响防护解除后的补查，不取消已在飞的请求。 */
    fun onBackground() {
        foreground = false
    }

    private suspend fun refreshAuto() {
        refreshMutex.withLock {
            val now = elapsedMillis()
            if (lastAttemptElapsed != 0L && now - lastAttemptElapsed < AUTO_REFRESH_INTERVAL_MILLIS) return
            performRefreshLocked()
        }
    }

    private suspend fun performRefreshLocked(): Boolean {
        if (seeded.compareAndSet(false, true)) {
            try {
                repository.seedBundled(wallMillis())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "seed bundled changelog failed", e)
            }
        }
        lastAttemptElapsed = elapsedMillis()
        _refreshing.value = true
        return try {
            val feed = client.fetchFeed() ?: return false
            repository.applyFeed(feed, wallMillis())
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "refresh announcements failed", e)
            false
        } finally {
            _refreshing.value = false
        }
    }

    /** 公告页手动刷新：不弹窗，只更新本地数据并返回是否成功（页面据此提示）。 */
    suspend fun refreshNow(): Boolean = refreshMutex.withLock { performRefreshLocked() }

    private fun startPopupQueue(items: List<AnnouncementPopup>, expectedEpoch: Long) {
        synchronized(popupLock) {
            // 首轮拉取期间用户已点「全部已读」/ 关闭会话：旧查询结果不能把队列重新点亮。
            if (expectedEpoch != popupEpoch) return@synchronized
            popupItems = items
            _popupState.value = items.firstOrNull()?.let {
                AnnouncementPopupState(it, index = 0, total = items.size)
            }
        }
    }

    private fun advancePopup() {
        synchronized(popupLock) {
            val current = _popupState.value ?: return
            val next = current.index + 1
            _popupState.value = if (next < popupItems.size) {
                AnnouncementPopupState(popupItems[next], index = next, total = popupItems.size)
            } else {
                null
            }
        }
    }

    /** 弹窗「我知道了」：当前条目落库已读，界面立即切到下一条（进度保持原总数）。 */
    fun acknowledgePopup(key: String) {
        val current = _popupState.value ?: return
        if (current.current.key != key) return
        // 先切 UI 防连点重复确认；写库在 appScope 里完成，失败只留日志、下次启动再提醒。
        advancePopup()
        scope.launch {
            try {
                repository.markRead(key, wallMillis())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "mark announcement read failed: $key", e)
            }
        }
    }

    /** 返回键 / 点弹窗外：本次会话不再弹，未读状态保持不变，下次启动继续提醒。 */
    fun dismissPopupsForSession() {
        clearPopupQueue()
    }

    /** 公告页「全部已读」：两个页签一次清干净，只写 readAt，不删行。 */
    suspend fun markAllRead() {
        repository.markAllRead(wallMillis())
        clearPopupQueue()
    }

    /** 公告页「全部已读」在软件公告页签：只清公告，弹窗队列一并收起。 */
    suspend fun markNoticesRead() {
        repository.markNoticesRead(wallMillis())
        clearPopupQueue()
    }

    /** 公告页「全部已读」在更新公告页签：只清版本日志。 */
    suspend fun markReleasesRead() {
        repository.markReleasesRead(wallMillis())
        clearPopupQueue()
    }

    private fun clearPopupQueue() {
        synchronized(popupLock) {
            popupItems = emptyList()
            popupEpoch++
            _popupState.value = null
        }
    }

    private companion object {
        const val TAG = "AnnouncementCenter"
        const val AUTO_REFRESH_INTERVAL_MILLIS = 10L * 60L * 1000L
    }
}

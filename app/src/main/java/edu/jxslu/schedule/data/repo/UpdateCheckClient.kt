package edu.jxslu.schedule.data.repo

import android.os.SystemClock
import android.util.Log
import edu.jxslu.schedule.BuildConfig
import edu.jxslu.schedule.data.net.AppHttp
import edu.jxslu.schedule.domain.UpdateCheck
import edu.jxslu.schedule.domain.UpdateManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 检查更新的网络执行：拉版本清单、解析、比对版本。
 *
 * 取数采用「对冲请求」：主源立即发，[HEDGE_DELAY_MILLIS] 内没有合法响应就并行启动备用源；
 * 首个合法清单胜出并取消其余请求，整轮 [OVERALL_TIMEOUT_MILLIS] 封顶。此前逐源串行、
 * 每源最多 10 秒，前一个源卡住就要白等 10 秒，最坏会超过 50 秒。
 *
 * 调度、退避与「稍后更新」在 [UpdateCenter]；本类只负责一次网络检查，不落盘。
 */
class UpdateCheckClient(private val currentVersionName: String) {

    constructor() : this(BuildConfig.VERSION_NAME)

    // 清单只有几 KB，4 秒足够覆盖一次正常 TLS + 下载；慢尾交给备用源，不拖整轮。
    private val http: OkHttpClient = AppHttp.base.newBuilder()
        .callTimeout(ATTEMPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    /**
     * 执行一次检查。**任何失败都不抛**：全源失败返回 [UpdateCheckResult.Failed]，
     * 由调用方决定静默、短退避重试或给手动检查提示。
     */
    suspend fun check(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val latest = fetchFirstAvailableManifest()
        when {
            latest == null -> UpdateCheckResult.Failed(UpdateCheckResult.FailReason.Network)
            !UpdateCheck.isNewer(latest.version, currentVersionName) -> UpdateCheckResult.UpToDate(latest)
            else -> UpdateCheckResult.UpdateAvailable(latest)
        }
    }

    /**
     * 并发对冲取首个合法清单。
     *
     * 最多同时挂两个请求；任一个失败立刻补下一个源，任一个成功立刻返回并取消其余
     * 正在飞的 OkHttp Call。用 `enqueue` 而不是阻塞 `execute()`，取消能真正落到连接上。
     */
    private suspend fun fetchFirstAvailableManifest(): UpdateManifest? {
        val results = Channel<SourceAttempt>(Channel.UNLIMITED)
        val calls = mutableMapOf<Int, Call>()
        var next = 0
        var inFlight = 0

        fun launchNext() {
            val index = next++
            val url = UpdateCheck.LIST_URLS[index]
            val call = http.newCall(
                Request.Builder()
                    .url(url)
                    // 提醒中间代理别把旧版本清单当成新内容；jsDelivr 那类长缓存源已不在表里。
                    .header("Cache-Control", "no-cache")
                    .build(),
            )
            calls[index] = call
            inFlight++
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    // 对冲胜出后取消的落败请求是正常收尾，不记成源不可达。
                    if (call.isCanceled()) return
                    Log.w(TAG, "manifest source unreachable: $url", e)
                    results.trySend(SourceAttempt(null))
                }

                override fun onResponse(call: Call, response: Response) {
                    val manifest = try {
                        response.use { resp ->
                            if (!resp.isSuccessful) {
                                null
                            } else {
                                resp.body?.string()?.let(UpdateCheck::parseManifest)
                            }
                        }
                    } catch (e: IOException) {
                        Log.w(TAG, "manifest source read failed: $url", e)
                        null
                    }
                    results.trySend(SourceAttempt(manifest))
                }
            })
        }

        val startedAt = SystemClock.elapsedRealtime()
        var lastLaunchAt = startedAt
        return try {
            launchNext()
            while (inFlight > 0) {
                val now = SystemClock.elapsedRealtime()
                val remaining = OVERALL_TIMEOUT_MILLIS - (now - startedAt)
                if (remaining <= 0L) break

                val canHedge = next < UpdateCheck.LIST_URLS.size && inFlight < MAX_IN_FLIGHT
                val untilHedge = if (canHedge) {
                    (HEDGE_DELAY_MILLIS - (now - lastLaunchAt)).coerceAtLeast(0L)
                } else {
                    Long.MAX_VALUE
                }
                val waitMillis = minOf(remaining, untilHedge)
                val attempt = if (waitMillis == 0L) {
                    null
                } else {
                    withTimeoutOrNull(waitMillis) { results.receive() }
                }

                if (attempt != null) {
                    inFlight--
                    if (attempt.manifest != null) return attempt.manifest
                    // 失败（网络错 / 非 2xx / 脏清单）立刻补下一个源。
                    if (next < UpdateCheck.LIST_URLS.size) {
                        launchNext()
                        lastLaunchAt = SystemClock.elapsedRealtime()
                    }
                } else {
                    if (SystemClock.elapsedRealtime() - startedAt >= OVERALL_TIMEOUT_MILLIS) break
                    if (canHedge) {
                        launchNext()
                        lastLaunchAt = SystemClock.elapsedRealtime()
                    }
                }
            }
            null
        } finally {
            calls.values.forEach { it.cancel() }
            results.close()
        }
    }

    private data class SourceAttempt(val manifest: UpdateManifest?)

    private companion object {
        const val TAG = "UpdateCheck"
        const val HEDGE_DELAY_MILLIS = 900L
        const val OVERALL_TIMEOUT_MILLIS = 6_000L
        const val ATTEMPT_TIMEOUT_SECONDS = 4L
        const val MAX_IN_FLIGHT = 2
    }
}

/** 一次检查的结论（UI 按此给提示与详情弹层）。 */
sealed interface UpdateCheckResult {

    /** 已是最新（含解析到的清单，供手动检查给结果文案）。 */
    data class UpToDate(val latest: UpdateManifest) : UpdateCheckResult

    /** 有新版本：自动路径交今日页更新卡，手动路径打开详情弹层。 */
    data class UpdateAvailable(val latest: UpdateManifest) : UpdateCheckResult

    /** 检查失败。 */
    data class Failed(val reason: FailReason) : UpdateCheckResult

    /** 失败原因细分（文案由 UI 出；当前实际只有网络一类）。 */
    enum class FailReason {
        /** 所有清单源都不可达 / 内容不合法。 */
        Network,
    }
}

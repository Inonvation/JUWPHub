package edu.jxslu.schedule.data.repo

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException

/**
 * 仓库镜像文件的「并发对冲」取数（2026-12-24 自 UpdateCheckClient 抽出，公告与检查更新共用）。
 *
 * 主源立即发，[HEDGE_DELAY_MILLIS] 内没有合法响应就并行启动备用源；首个通过 [parse]
 * 的响应胜出并取消其余请求，整轮 [OVERALL_TIMEOUT_MILLIS] 封顶。失败 / 非 2xx /
 * 解析不合法都视为该源失败，立刻补下一个源。任何失败都不抛，全失败返回 null。
 */
internal class MirrorHedgeFetcher(
    private val http: OkHttpClient,
    private val urls: List<String>,
    private val tag: String,
) {
    suspend fun <T : Any> firstValid(parse: (String) -> T?): T? {
        val results = Channel<SourceAttempt<T>>(Channel.UNLIMITED)
        val calls = mutableMapOf<Int, Call>()
        var next = 0
        var inFlight = 0

        fun launchNext() {
            val index = next++
            val url = urls[index]
            val call = http.newCall(
                Request.Builder()
                    .url(url)
                    // 提醒中间代理别把旧文件当新内容；jsDelivr 那类长缓存源已不在表里。
                    .header("Cache-Control", "no-cache")
                    .build(),
            )
            calls[index] = call
            inFlight++
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    // 对冲胜出后取消的落败请求是正常收尾，不记成源不可达。
                    if (call.isCanceled()) return
                    Log.w(tag, "mirror source unreachable: $url", e)
                    results.trySend(SourceAttempt(null))
                }

                override fun onResponse(call: Call, response: Response) {
                    val value = try {
                        response.use { resp ->
                            if (!resp.isSuccessful) {
                                null
                            } else {
                                resp.body?.string()?.let(parse)
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(tag, "mirror source read failed: $url", e)
                        null
                    }
                    results.trySend(SourceAttempt(value))
                }
            })
        }

        val startedAt = SystemClock.elapsedRealtime()
        var lastLaunchAt = startedAt
        return try {
            if (urls.isEmpty()) return null
            launchNext()
            while (inFlight > 0) {
                val now = SystemClock.elapsedRealtime()
                val remaining = OVERALL_TIMEOUT_MILLIS - (now - startedAt)
                if (remaining <= 0L) break

                val canHedge = next < urls.size && inFlight < MAX_IN_FLIGHT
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
                    if (attempt.value != null) return attempt.value
                    // 失败（网络错 / 非 2xx / 脏文件）立刻补下一个源。
                    if (next < urls.size) {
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

    private data class SourceAttempt<T : Any>(val value: T?)

    private companion object {
        const val HEDGE_DELAY_MILLIS = 900L
        const val OVERALL_TIMEOUT_MILLIS = 6_000L
        const val MAX_IN_FLIGHT = 2
    }
}

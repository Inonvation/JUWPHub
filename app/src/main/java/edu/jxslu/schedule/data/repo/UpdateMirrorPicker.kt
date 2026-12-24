package edu.jxslu.schedule.data.repo

import android.util.Log
import edu.jxslu.schedule.data.net.AppHttp
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 国内镜像下载源探测（2026-12-24）。
 *
 * 清单可带多个镜像前缀，点下载前对全部候选并发发 Range 请求，首个真正返回 APK
 * 内容的镜像胜出并取消其余请求。公共加速站会整站下线（ghfast.top 2026-12-17 起
 * DNS 失效），不能假设清单里第一个前缀还活着。
 *
 * 判据是响应 2xx 且正文前两字节为 ZIP 的 `PK`：有的代理对失效资源回 200 + HTML
 * 错误页，只看状态码会选中假活源。APK 一定是 ZIP；完整性仍由清单 SHA-256 兜底。
 */
object UpdateMirrorPicker {

    private val http = AppHttp.base.newBuilder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    /** 并发探测 [urls]；返回首个可用的地址，全部失败或超时返回 null。 */
    suspend fun firstAvailable(urls: List<String>): String? = coroutineScope {
        if (urls.isEmpty()) return@coroutineScope null
        val results = Channel<String?>(Channel.UNLIMITED)
        val calls = urls.map { url ->
            val call = http.newCall(
                Request.Builder()
                    .url(url)
                    // 只要头两个字节，不把整个 APK 拉进 App。
                    .header("Range", "bytes=0-1")
                    .header("Cache-Control", "no-cache")
                    .build(),
            )
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!call.isCanceled()) Log.w(TAG, "mirror probe failed: $url", e)
                    results.trySend(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val ok = try {
                        response.use { resp ->
                            if (!resp.isSuccessful) {
                                false
                            } else {
                                val head = resp.peekBody(2).bytes()
                                head.size == 2 &&
                                    head[0] == 'P'.code.toByte() &&
                                    head[1] == 'K'.code.toByte()
                            }
                        }
                    } catch (e: IOException) {
                        false
                    }
                    results.trySend(if (ok) url else null)
                }
            })
            call
        }
        try {
            withTimeoutOrNull(OVERALL_TIMEOUT_MILLIS) {
                var pending = calls.size
                while (pending > 0) {
                    val hit = results.receive()
                    pending--
                    if (hit != null) return@withTimeoutOrNull hit
                }
                null
            }
        } finally {
            calls.forEach { it.cancel() }
            results.close()
        }
    }

    private const val TAG = "UpdateMirrorPicker"
    private const val OVERALL_TIMEOUT_MILLIS = 6_000L
}

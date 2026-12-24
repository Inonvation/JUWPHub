package edu.jxslu.schedule.data.repo

import android.os.SystemClock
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
 * 一次镜像探测的测速结果：读到的有效字节数与耗时（含建连与首包，即用户实际感受到的速度）。
 */
internal data class MirrorSpeed(
    val url: String,
    val bytes: Long,
    val elapsedMillis: Long,
)

/** 在有效候选里挑速度最快的；并列时取清单里靠前的那个（[maxByOrNull] 取首个最大值）。 */
internal fun pickFastestMirror(candidates: List<MirrorSpeed>): String? =
    candidates.maxByOrNull { it.bytes.toDouble() / it.elapsedMillis.coerceAtLeast(1L) }?.url

/**
 * 国内镜像下载源探测 + 测速（2026-12-24）。
 *
 * 清单可带多个镜像前缀，点下载前对全部候选并发发 Range 请求，各读固定分片测实际速度，
 * 挑最快且有效的镜像交给浏览器。公共加速站会整站下线（ghfast.top 2026-12-17 起
 * DNS 失效），且各家速度差异很大，不能假设清单里第一个前缀还活着或最快。
 *
 * 有效性判据：响应 2xx、正文前两字节为 ZIP 的 `PK`，且预算内至少读到 [MIN_VALID_BYTES]。
 * 有的代理对失效资源回 200 + HTML 错误页，只看状态码会选中假活源；APK 一定是 ZIP。
 * 完整性仍由清单 SHA-256 兜底。
 */
object UpdateMirrorPicker {

    private val http = AppHttp.base.newBuilder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()

    /** 并发探测并测速 [urls]；返回速度最快的可用地址，全部失败或超时返回 null。 */
    suspend fun fastestAvailable(urls: List<String>): String? = coroutineScope {
        if (urls.isEmpty()) return@coroutineScope null
        val results = Channel<MirrorSpeed?>(Channel.UNLIMITED)
        val calls = urls.map { url ->
            val startedAt = SystemClock.elapsedRealtime()
            val call = http.newCall(
                Request.Builder()
                    .url(url)
                    // 只取固定大小的分片测速，不把整个 APK 拉进 App。
                    .header("Range", "bytes=0-${PROBE_BYTES - 1}")
                    .header("Cache-Control", "no-cache")
                    .build(),
            )
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!call.isCanceled()) Log.w(TAG, "mirror probe failed: $url", e)
                    results.trySend(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val measured = try {
                        response.use { resp -> measure(url, resp, startedAt) }
                    } catch (e: IOException) {
                        null
                    }
                    results.trySend(measured)
                }
            })
            call
        }
        try {
            val speeds = mutableListOf<MirrorSpeed>()
            withTimeoutOrNull(OVERALL_TIMEOUT_MILLIS) {
                repeat(calls.size) {
                    results.receive()?.let { speeds += it }
                }
            }
            pickFastestMirror(speeds)
        } finally {
            calls.forEach { it.cancel() }
            results.close()
        }
    }

    /** 读最多 [PROBE_BYTES] 字节并计时；不是 APK / 读得太少返回 null。 */
    private fun measure(url: String, resp: Response, startedAt: Long): MirrorSpeed? {
        if (!resp.isSuccessful) return null
        val source = resp.body?.source() ?: return null
        // 先确认是 ZIP（APK）：头两字节必须是 PK，否则是 HTML 错误页之类。
        if (source.readByte() != 'P'.code.toByte() || source.readByte() != 'K'.code.toByte()) return null
        val buffer = ByteArray(READ_BUFFER_BYTES)
        var total = 2
        while (total < PROBE_BYTES) {
            if (SystemClock.elapsedRealtime() - startedAt > PROBE_BUDGET_MILLIS) break
            val read = source.read(buffer, 0, minOf(buffer.size, PROBE_BYTES - total))
            if (read == -1) break
            total += read
        }
        if (total < MIN_VALID_BYTES) return null
        val elapsed = (SystemClock.elapsedRealtime() - startedAt).coerceAtLeast(1L)
        return MirrorSpeed(url = url, bytes = total.toLong(), elapsedMillis = elapsed)
    }

    private const val TAG = "UpdateMirrorPicker"

    /** 每路测速读取的分片大小：足够区分快慢，又不至于让用户等太久。 */
    private const val PROBE_BYTES = 256 * 1024

    /** 单路测速预算；到点按已读字节计速，慢线自然落选。 */
    private const val PROBE_BUDGET_MILLIS = 3_000L

    /** 整轮等待上限（略大于单路预算，留出收尾时间）。 */
    private const val OVERALL_TIMEOUT_MILLIS = 4_000L

    /** 预算内至少读到这么多字节才算有效源（约 10KB/s 以下本来也下不动 17MB 的包）。 */
    private const val MIN_VALID_BYTES = 32 * 1024

    private const val READ_BUFFER_BYTES = 16 * 1024
}

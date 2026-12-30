package edu.jxslu.schedule.data.diag

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.Response

/**
 * 诊断日志的 HTTP 拦截器（DESIGN §4.55），挂在 [edu.jxslu.schedule.data.net.AppHttp.base] 最前面，
 * 一次覆盖所有走共享 OkHttp 的模块（快趣 / 趣智 / 胖乖 / 一卡通 / 电费 / 问渠 / 天气 / 教务 / 学工 / 更新 / 公告）。
 *
 * 开关关着时只做一次 volatile 读就放行，零额外开销。开着时记：method、脱敏 URL、状态码、
 * 耗时、请求/响应大小、异常类型；文本类响应（JSON / text / XML）再记截断并脱敏的响应体。
 * `text/event-stream`（AI 流式）不读响应体，否则 peekBody 会等到流结束。
 */
class DiagLogInterceptor : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        if (!DiagLog.isEnabled) return chain.proceed(chain.request())
        val request = chain.request()
        val startNs = System.nanoTime()
        return try {
            val response = chain.proceed(request)
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
            val fields = LinkedHashMap<String, Any?>()
            fields["method"] = request.method
            fields["url"] = request.url.toString()
            fields["status"] = response.code
            fields["ms"] = elapsedMs
            fields["reqBytes"] = request.body?.contentLength() ?: -1L
            fields["respBytes"] = response.body?.contentLength() ?: -1L
            response.header("Content-Type")?.substringBefore(';')?.let { fields["ctype"] = it }
            snippet(response)?.let { fields["body"] = it }
            DiagLog.event("http", "response", fields)
            response
        } catch (error: IOException) {
            DiagLog.event(
                "http",
                "failed",
                mapOf(
                    "method" to request.method,
                    "url" to request.url.toString(),
                    "ms" to TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs),
                    "error" to error.javaClass.simpleName,
                    "message" to (error.message ?: ""),
                ),
            )
            throw error
        }
    }

    /** 文本类响应取前 [SNIPPET_BYTES] 字节；二进制与流式响应不读。 */
    private fun snippet(response: Response): String? {
        val ctype = response.header("Content-Type")?.lowercase() ?: return null
        if (ctype.contains("event-stream")) return null
        val textual = ctype.startsWith("application/json") ||
            ctype.startsWith("text/") ||
            ctype.contains("+json") ||
            ctype.contains("xml")
        if (!textual) return null
        return runCatching { response.peekBody(SNIPPET_BYTES.toLong()).string() }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    private companion object {
        /** 响应体截断长度：够看出接口报错原因，又不至于把整页 HTML 写进日志。 */
        const val SNIPPET_BYTES = 2048L
    }
}

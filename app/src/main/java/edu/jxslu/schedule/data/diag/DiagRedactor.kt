package edu.jxslu.schedule.data.diag

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * 诊断日志脱敏（DESIGN §4.55）。
 *
 * 日志会被用户导出后发给开发者，所以这里按「键名 + 文本正则」两道兜底：
 * - 键名命中 [isSensitiveKey] 的值整段替换成 `***`（JSON 正文与 query 参数都走这条）；
 * - 字符串里的手机号、学号样式数字串、MAC 地址按正则打码。
 *
 * 宁可多遮一点，也不能把密码 / token / 学号写进要发出去的日志。
 */
object DiagRedactor {

    private const val MASK = "***"

    private val PHONE = Regex("(?<!\\d)1[3-9]\\d{9}(?!\\d)")
    private val STUDENT_ID = Regex("(?<!\\d)20\\d{10,12}(?!\\d)")
    private val MAC = Regex("(?i)(?:[0-9a-f]{2}:){5}[0-9a-f]{2}")

    private val SENSITIVE_KEYS = setOf(
        "password", "passwd", "pwd", "token", "access_token", "refresh_token", "accesstoken",
        "authorization", "cookie", "set-cookie", "sign", "signature", "ticket", "session",
        "sessionid", "jsessionid", "logincode", "secret", "api_key", "apikey", "key",
        "openid", "unionid", "phone", "mobile", "tel", "xm", "xh", "sfzh", "idcard",
        "id_card", "cardno", "card_no", "account", "username", "userid", "user_id", "stuid",
        "studentid", "studentname", "realname", "roomname", "room_name",
    )

    /** 键名是否敏感：精确命中名单，或带 token / password / secret / signature 后缀。 */
    fun isSensitiveKey(name: String): Boolean {
        val n = name.lowercase()
        if (n in SENSITIVE_KEYS) return true
        return n.endsWith("token") || n.endsWith("password") ||
            n.endsWith("secret") || n.endsWith("signature")
    }

    /** 纯文本脱敏：手机号、学号样式数字串、MAC 地址。 */
    fun redactText(text: String): String =
        text.replace(PHONE, MASK).replace(STUDENT_ID, MASK).replace(MAC, MASK)

    /** URL 脱敏：保留 scheme / host / path，query 里敏感的键值替换成 `***`。 */
    fun redactUrl(url: HttpUrl): String {
        val out = StringBuilder()
        out.append(url.scheme).append("://").append(url.host)
        if (url.port != HttpUrl.defaultPort(url.scheme)) out.append(':').append(url.port)
        out.append(redactText(url.encodedPath))
        if (url.querySize > 0) {
            out.append('?')
            out.append(
                (0 until url.querySize).joinToString("&") { i ->
                    val name = url.queryParameterName(i)
                    if (isSensitiveKey(name)) "$name=$MASK"
                    else "$name=" + redactText(url.queryParameterValue(i).orEmpty())
                },
            )
        }
        return out.toString()
    }

    /** URL 字符串脱敏：绝对地址按 [redactUrl]，相对路径补一个临时 host 再按 query 键脱敏。 */
    fun redactUrlString(raw: String): String {
        raw.toHttpUrlOrNull()?.let { return redactUrl(it) }
        if (raw.startsWith("/")) {
            ("http://localhost" + raw).toHttpUrlOrNull()?.let { return redactUrl(it).removePrefix("http://localhost") }
        }
        return redactText(raw)
    }

    /** JSON 正文脱敏：敏感键的值整段替换，其余字符串过文本正则；解析失败退回纯文本脱敏。 */
    fun redactJson(text: String): String {
        val element = runCatching { Json.parseToJsonElement(text) }.getOrNull()
        // 只处理 JSON 对象/数组；HTML、纯文本（可能被宽松解析成一个字符串字面量）退回文本脱敏。
        if (element !is JsonObject && element !is JsonArray) return redactText(text)
        return runCatching { Json.encodeToString(walk(element)) }.getOrDefault(redactText(text))
    }

    private fun walk(element: JsonElement): JsonElement = when (element) {
        is JsonObject -> JsonObject(
            element.mapValues { (key, value) ->
                if (isSensitiveKey(key)) JsonPrimitive(MASK) else walk(value)
            },
        )
        is JsonArray -> JsonArray(element.map { walk(it) })
        is JsonPrimitive -> if (element.isString) JsonPrimitive(redactText(element.content)) else element
        else -> JsonNull
    }
}

package edu.jxslu.schedule.data.diag

import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 诊断日志的一行（JSON Lines，DESIGN §4.55）。
 *
 * 一行一条：`{"t":毫秒时间戳,"cat":类别,"ev":事件,<字段…>}`。字段在写盘前统一过 [DiagRedactor]：
 * 敏感键名整段替换，url 字段按 URL 脱敏，body 字段按 JSON 脱敏，其余字符串按文本正则脱敏。
 */
object DiagFormat {

    /** 单个字符串字段的上限：响应体只留前一段，避免一行日志过大。 */
    const val MAX_FIELD_CHARS = 2048

    fun line(nowMillis: Long, category: String, name: String, fields: Map<String, Any?>): String {
        val obj = buildJsonObject {
            put("t", nowMillis)
            put("cat", category)
            put("ev", name)
            fields.forEach { (key, value) ->
                if (value != null) put(key, toJson(key, value))
            }
        }
        return obj.toString()
    }

    private fun toJson(key: String, value: Any): JsonPrimitive = when (value) {
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is String -> JsonPrimitive(redactField(key, value))
        else -> JsonPrimitive(redactField(key, value.toString()))
    }

    private fun redactField(key: String, value: String): String {
        val clipped = if (value.length > MAX_FIELD_CHARS) {
            value.take(MAX_FIELD_CHARS) + "…(截断)"
        } else {
            value
        }
        val k = key.lowercase()
        return when {
            DiagRedactor.isSensitiveKey(key) -> "***"
            k == "url" || k.endsWith("url") -> DiagRedactor.redactUrlString(clipped)
            k == "body" -> DiagRedactor.redactJson(clipped)
            else -> DiagRedactor.redactText(clipped)
        }
    }
}

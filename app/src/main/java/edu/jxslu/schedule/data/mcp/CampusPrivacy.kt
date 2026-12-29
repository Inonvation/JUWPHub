package edu.jxslu.schedule.data.mcp

import java.text.Normalizer
import kotlinx.serialization.json.*

private val invisible = Regex("""[\s\p{Z}\p{Cf}]+""")
private val sensitive = Regex(
    """学号|身份证|学生姓名|宿舍|寝室|证件号|手机号|联系方式|邮箱|账号|口令|令牌|姓名|班级|密码[:=]|""" +
        """cookie|authorization|bearer|token|password|passwd|api[_-]?key|sessionid|""" +
        """@|https?://|\d{8,}|1[3-9](?:-?\d){9}|[a-z0-9_-]{32,}""",
    RegexOption.IGNORE_CASE,
)

private fun normalized(value: String) =
    Normalizer.normalize(value, Normalizer.Form.NFKC).replace(invisible, "")

/** 业务字段由各工具逐项列出。再整格挡住误填在课名、地点等展示文本中的个人信息。 */
internal fun protectCampusData(data: JsonObject, identities: List<String>): JsonObject {
    val privateValues = identities.map(::normalized).filter { it.isNotBlank() }
    fun protect(value: JsonElement): JsonElement = when (value) {
        is JsonObject -> JsonObject(value.mapValues { protect(it.value) })
        is JsonArray -> JsonArray(value.map(::protect))
        is JsonPrimitive -> if (!value.isString) value else {
            val text = normalized(value.content)
            if (sensitive.containsMatchIn(text) || privateValues.any { text.contains(it, ignoreCase = true) })
                JsonPrimitive("[已隐藏]") else value
        }
    }
    return protect(data).jsonObject
}

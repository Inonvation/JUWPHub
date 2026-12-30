package edu.jxslu.schedule.data.diag

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * 把一行原始诊断日志（JSON Lines）转成设置页「查看最近日志」里给人看的一句话（DESIGN §4.55）。
 *
 * 只做展示：读不出来的行原样返回；每行截到 [MAX_CHARS] 字符，免得一条长 URL 撑满屏。
 */
object DiagLogLineFormat {

    private val TIME = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())
    private const val MAX_CHARS = 300

    fun display(raw: String): String {
        val obj = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
            ?: return clip(raw)
        val time = obj.long("t")?.let { TIME.format(Instant.ofEpochMilli(it)) } ?: "--:--:--"
        val cat = obj.str("cat")
        val ev = obj.str("ev")
        val body = when (cat) {
            "http" -> if (ev == "failed") {
                "${obj.str("method")} ${obj.str("url")} → 失败 ${obj.str("error")} · ${obj.long("ms")}ms"
            } else {
                "${obj.str("method")} ${obj.str("url")} → ${obj.str("status")} · ${obj.long("ms")}ms"
            }
            "web" -> when (ev) {
                "page_error" -> "加载失败 ${obj.long("code")} ${obj.str("url")}"
                "page_start" -> "打开 ${obj.str("url")}"
                else -> "${obj.str("method")} ${obj.str("url")} → ${obj.str("status")} · ${obj.long("ms")}ms"
            }
            "ble" -> bleText(obj, ev)
            "refresh" -> "刷新触发：$ev"
            "map" -> "地图：$ev"
            "app" -> "应用：$ev"
            else -> "$ev ${obj.str("message")}".trim()
        }
        return clip("$time [$cat] $body")
    }

    private fun bleText(obj: JsonObject, ev: String): String = when (ev) {
        "notify" -> "收到通知 ${obj.str("summary").ifBlank { obj.str("hex") }}"
        "write" -> "写入 ${obj.str("hex")} → ${obj.str("reply")} · ${obj.long("ms")}ms"
        "timeout" -> "写入超时 ${obj.str("hex")} · ${obj.long("ms")}ms"
        "error" -> "写入失败 ${obj.str("error")} ${obj.str("message")} · ${obj.long("ms")}ms"
        "state" -> "连接状态 status=${obj.str("status")} state=${obj.str("state")}"
        "services" -> "服务发现 status=${obj.str("status")} 特征值=${obj.str("count")}"
        "mtu" -> "MTU ${obj.str("mtu")} status=${obj.str("status")}"
        else -> ev
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull

    private fun clip(text: String): String =
        if (text.length > MAX_CHARS) text.take(MAX_CHARS) + "…" else text
}

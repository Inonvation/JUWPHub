package edu.jxslu.schedule.data.mcp

import edu.jxslu.schedule.domain.TermNaming
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.*

internal enum class CampusTool(val key: String, val title: String, val description: String) {
    Schedule("get_schedule", "课表", "当前课表的课名、教师、教室、节次和手机本地时间，含实验与调休。默认今天，可查连续 1–7 天，考试另查。"),
    Exams("get_exams", "考试", "最近同步的科目、手机本地时间、状态、校区、考场及已有的座位、授课教师。默认含已结束考试，问下一场时用 upcomingOnly。"),
    Scores("get_scores", "成绩", "默认返回全学期各科成绩（字符串，含等级）、绩点、学分、课程属性和汇总。仅问绩点或学分时用 summaryOnly。"),
    Progress("get_academic_progress", "学业进度", "按课程体系统计要求、已修、在修和剩余学分。");

    fun definition() = buildJsonObject {
        put("name", key)
        put("description", "只读手机本地数据。$description")
        putJsonObject("annotations") {
            put("readOnlyHint", true)
            put("destructiveHint", false)
            put("openWorldHint", false)
        }
        putJsonObject("inputSchema") {
            put("type", "object")
            put("additionalProperties", false)
            putJsonObject("properties") {
                if (this@CampusTool == Schedule) {
                    putJsonObject("date") {
                        put("type", "string")
                        put("description", "开始日期，YYYY-MM-DD，按手机本地时间")
                        put("format", "date")
                    }
                    putJsonObject("days") {
                        put("type", "integer")
                        put("minimum", 1)
                        put("maximum", 7)
                    }
                }
                if (this@CampusTool == Scores) putJsonObject("term") {
                    put("type", "string")
                    put("description", "学年学期，例如 2025-2026-2，留空或省略查最近有成绩的学期")
                }
                if (this@CampusTool == Scores) putJsonObject("summaryOnly") {
                    put("type", "boolean")
                    put("description", "只查未锁定门数、锁定门数、修得学分、加权均分和加权绩点，默认 false")
                }
                if (this@CampusTool == Exams) putJsonObject("upcomingOnly") {
                    put("type", "boolean")
                    put("description", "只查可确认尚未开始的考试，按时间升序，默认 false")
                }
            }
        }
    }
}

internal data class CampusQuery(
    val date: LocalDate = LocalDate.now(),
    val days: Int = 1,
    val term: String? = null,
    val summaryOnly: Boolean = false,
    val upcomingOnly: Boolean = false,
)

// 错误只使用固定提示，不回显客户端输入和底层异常。
private class InvalidArgument(val hint: String) : Exception()

private fun CampusTool.parse(args: JsonObject): CampusQuery {
    val allowed = when (this) {
        CampusTool.Schedule -> setOf("date", "days")
        CampusTool.Scores -> setOf("term", "summaryOnly")
        CampusTool.Exams -> setOf("upcomingOnly")
        CampusTool.Progress -> emptySet()
    }
    if (!allowed.containsAll(args.keys)) throw InvalidArgument(
        if (allowed.isEmpty()) "No arguments allowed" else "Allowed arguments: " + allowed.joinToString()
    )
    fun flag(key: String): Boolean {
        val value = args[key] ?: return false
        return (value as? JsonPrimitive)?.takeUnless { it.isString }?.booleanOrNull
            ?: throw InvalidArgument("$key must be true or false")
    }
    val days = args["days"]?.let {
        (it as? JsonPrimitive)?.takeUnless { p -> p.isString }?.intOrNull?.takeIf { n -> n in 1..7 }
            ?: throw InvalidArgument("days must be 1..7")
    } ?: 1
    val start = args["date"]?.let {
        val invalid = InvalidArgument("date must be YYYY-MM-DD")
        if (it !is JsonPrimitive || !it.isString || it.content.length != 10) throw invalid
        try {
            LocalDate.parse(it.content)
        } catch (_: DateTimeParseException) {
            throw invalid
        }
    } ?: LocalDate.now()
    val term = args["term"]?.let {
        if (it !is JsonPrimitive || !it.isString || (it.content.isNotBlank() && TermNaming.parse(it.content) == null))
            throw InvalidArgument("term must match YYYY-YYYY-1 or YYYY-YYYY-2 (consecutive years), or be blank")
        it.content.trim().ifEmpty { null }
    }
    return CampusQuery(start, days, term, flag("summaryOnly"), flag("upcomingOnly"))
}

internal class CampusRpc(
    private val enabled: () -> Set<CampusTool>,
    /** 设置页「记录」的回调：只记工具与结果，调用方不得把参数或返回内容带进来。 */
    private val record: (CampusCallRecord) -> Unit = {},
    private val query: suspend (CampusTool, CampusQuery) -> JsonObject,
) {
    suspend fun handle(body: String): String? {
        val request = try {
            Json.parseToJsonElement(body)
        } catch (_: SerializationException) {
            return error(JsonNull, -32700, "Parse error")
        }
        // parseToJsonElement 会把未加引号的单词也当成 JsonPrimitive。
        if (request is JsonPrimitive && !request.isString && request != JsonNull &&
            request.booleanOrNull == null && request.doubleOrNull == null
        ) return error(JsonNull, -32700, "Parse error")
        if (request !is JsonObject || request["jsonrpc"] != JsonPrimitive("2.0"))
            return error(JsonNull, -32600, "Invalid Request")
        val id = request["id"]
        val method = (request["method"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        if (method == null || (id != null && (id !is JsonPrimitive || (!id.isString && id.longOrNull == null))))
            return error(JsonNull, -32600, "Invalid Request")
        // 无 id 的通知不读取任何数据，也不发送 JSON-RPC 回复。
        if (id == null) return null
        // 握手与刷新工具也记一条：客户端点了「同步工具」时，设置页能看出请求确实到了。
        if (method == "initialize" || method == "tools/list") {
            record(CampusCallRecord(method, ok = true))
        }
        val params = request["params"] ?: JsonObject(emptyMap())
        if (params !is JsonObject) return error(id, -32602, "Invalid params")
        val modern = (params["_meta"] as? JsonObject)?.containsKey("io.modelcontextprotocol/protocolVersion") == true
        val result = when (method) {
            "initialize" -> buildJsonObject {
                val requested = (params["protocolVersion"] as? JsonPrimitive)?.content
                put("protocolVersion", when (requested) {
                    "2025-03-26", "2025-11-25" -> requested
                    else -> "2025-06-18"
                })
                putJsonObject("capabilities") { putJsonObject("tools") {} }
                putJsonObject("serverInfo") { put("name", "campus"); put("version", "1.0") }
            }
            "ping" -> JsonObject(emptyMap())
            "tools/list" -> buildJsonObject {
                // 新版客户端可以直接发现工具，旧版走 initialize。
                if (modern) put("resultType", "complete")
                putJsonArray("tools") { enabled().forEach { add(it.definition()) } }
            }
            "tools/call" -> {
                val name = (params["name"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                val known = CampusTool.entries.find { it.key == name }
                val tool = enabled().find { it.key == name }
                if (tool == null) {
                    record(CampusCallRecord(
                        tool = known?.key ?: "未知工具",
                        ok = false,
                        reason = if (known != null) "未授权" else "未知工具",
                    ))
                    return error(id, -32602, "Unknown or disabled tool")
                }
                val args = params["arguments"] ?: JsonObject(emptyMap())
                if (args !is JsonObject) {
                    record(CampusCallRecord(tool.key, ok = false, reason = "参数错误"))
                    return error(id, -32602, "arguments must be an object")
                }
                val input = try {
                    tool.parse(args)
                } catch (e: InvalidArgument) {
                    record(CampusCallRecord(tool.key, ok = false, reason = "参数错误"))
                    return error(id, -32602, e.hint)
                }
                val data = try {
                    query(tool, input).toString()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                if (tool !in enabled()) {
                    record(CampusCallRecord(tool.key, ok = false, reason = "已关闭"))
                    return error(id, -32602, "Tool disabled")
                }
                val text = data?.takeIf { it.toByteArray().size < 400_000 }
                record(CampusCallRecord(
                    tool = tool.key,
                    ok = text != null,
                    reason = when {
                        text != null -> ""
                        data == null -> "读取失败"
                        else -> "结果过大"
                    },
                ))
                buildJsonObject {
                    if (modern) put("resultType", "complete")
                    put("isError", text == null)
                    putJsonArray("content") {
                        addJsonObject {
                            put("type", "text")
                            put("text", text ?: if (data == null) "读取本地数据失败，请在手机上检查。"
                            else "查询结果过大，请缩小范围或在手机上查看。")
                        }
                    }
                }
            }
            else -> return error(id, -32601, "Method not found")
        }
        return buildJsonObject {
            put("jsonrpc", "2.0")
            put("id", id)
            put("result", result)
        }.toString()
    }

    private fun error(id: JsonElement, code: Int, message: String) = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        putJsonObject("error") { put("code", code); put("message", message) }
    }.toString()
}

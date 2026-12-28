package edu.jxslu.schedule.data.jw

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * 学生评教平台的 JSON 解析与提交体拼装（DESIGN §4.44）。
 *
 * 纯 Kotlin（不碰 Android）→ 字段落位与提交体契约都能在 JVM 单测里钉住。
 * 所有字段名来自 2026-12-14 真机抓包，见 DESIGN §4.44 的接口表。
 */
object EvalParser {

    private val json = Json { ignoreUnknownKeys = true }

    /** 平台域，与 [JwTeachingEval.PLATFORM_HOST] 单一来源。 */
    private const val PLATFORM = "http://${JwTeachingEval.PLATFORM_HOST}"

    /** 取 token 的教务接口（POST，无参数；返回 `…/authentication/<JWT>` 纯文本）。 */
    const val TOKEN_PATH = "/jsxsd/qzzlpt/getToken_11319"

    /** 任务状态接口：拿当前学期的评教任务 id。 */
    const val TASK_STATE_API = "$PLATFORM/api/TSysDdJxapController/findPjTaskState"

    /**
     * 任务汇总接口：**不带 taskid**，只带学期。首页「阶段评价」卡片的红点数就是它给的，
     * 也是整条链路唯一能从「学期」推出「任务 id」的入口。
     */
    const val SUMMARY_API = "$PLATFORM/api/TSysDdJxapController/tSysDdJxap/findJdpXqByTaskidHZ"

    /** 课程列表接口：`taskid` = 外层任务 id，返回该任务下所有待评课程。 */
    const val COURSE_LIST_API = "$PLATFORM/api/TSysDdJxapController/tSysDdJxap/findJdpXqByTaskid"

    /** 指标库接口：`GET` 形态，返回该任务的指标库 id（提交体 `libid`）。 */
    const val TASK_LIB_API = "$PLATFORM/api/TSysDdKbxxController/getTasklib"

    /** 表单结构接口：**POST**，参数在 URL 上，body 为空。 */
    const val FORM_API = "$PLATFORM/api/TSysDdEvalTargetController/queryEvalTargetTreeForEval"

    /** 提交接口。 */
    const val SUBMIT_API = "$PLATFORM/api/TSysDdEvalResultJdpController/tSysDdEvalResultJdp/saveJdp"

    /**
     * 从 `getToken_11319` 的应答里抠出 JWT。
     *
     * 实测应答是一整条 URL：`http://jiaowupj.juwp.edu.cn/api/…/authentication/<JWT>`。
     * 取最后一段；不像 JWT（没有两个点）就当失败，**不把整条 URL 当 token** ——
     * 那样会把带主机名的脏值塞进 Authorization 头，服务端回 401，看起来像凭证问题。
     */
    fun extractToken(raw: String?): String? {
        val s = raw?.trim().orEmpty()
        if (!s.startsWith("http")) return null
        // **先砍查询串与片段再取最后一段**（2026-12-14 真机踩到）：应答可能带
        // `?xlgToken=…` / `#/…`，不砍的话截出来的「token」多出 8 个字符，
        // 平台一律回 401——现象和「凭据错」一模一样，极难查。
        val clean = s.substringBefore('?').substringBefore('#').trimEnd('/')
        val last = clean.substringAfterLast('/')
        return last.takeIf { it.count { c -> c == '.' } == 2 && it.length > 20 }
    }

    /** 解析 `findPjTaskState`，拿任务 id（`id`）。没有任务返回 null。 */
    fun parseTaskId(jsonText: String): String? =
        runCatching { json.parseToJsonElement(jsonText).jsonObject.str("id") }.getOrNull()

    /**
     * 从任务汇总里挖任务 id。
     *
     * 实测该接口的形态是「汇总行」而不是标准列表（首页只拿它画红点数），字段位置
     * 没有文档，所以这里**按优先级宽松找**：顶层 `taskid` → `items[].taskid` →
     * `items[].id`。一个都找不到就返回 null，由界面报「本学期暂无评教任务」，
     * 而不是拿一个猜出来的值去撞后面的接口（那会表现成「表单解析失败」）。
     */
    fun parseTaskIdFromSummary(jsonText: String): String? {
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return null
        root.str("taskid")?.let { return it }
        val items = root["items"] as? JsonArray
        items?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            o.str("taskid")?.let { return it }
        }
        items?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            o.str("id")?.let { return it }
        }
        return null
    }

    /**
     * 解析课程列表；`rowCount` 只作参考，**不当作翻页依据**（一次取 50 条够用）。
     *
     * 返回 `null` = 应答根本不是 JSON（平台回 HTML 错误页 / 登录页时 HTTP 仍是 200）。
     * 这种情况**不能退化成空列表**——界面会显示「本学期还没有评教任务」，
     * 用户以为评教没发布，实际是会话掉了或接口挂了。空数组才返回空列表。
     */
    fun parseCourses(jsonText: String): List<EvalCourse>? {
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return null
        val items = root["items"]?.jsonArray ?: return emptyList()
        return items.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val xspjid = o.str("xspjid") ?: return@mapNotNull null
            EvalCourse(
                xspjid = xspjid,
                taskid = o.str("taskid").orEmpty(),
                pjsjid = o.str("pjsjid").orEmpty(),
                courseName = o.str("kcmc").orEmpty(),
                teacherName = o.str("jgxm").orEmpty(),
                term = o.str("xnxqid").orEmpty(),
                endDate = o.str("jkrq").orEmpty(),
                // `issubmit` 是「**还需不需要**提交」，1 = 待评、0 = 已评（2026-12-14 实测：
                // 提交前 22 门全是 "1"，评完那一门变 "0"）。别按字面当成「已提交」——
                // 反了会把 21 门待评全标成「已完成」，用户以为没得评。
                submitted = o.str("issubmit") == "0" || o.str("pjtime") != null,
                kkdwid = o.str("kkdwid").orEmpty(),
                // 已评课程的分数字段（2026-12-28 只读抓包）：`zpf` = 评教得分（98.0），
                // `score` = 指标库满分（100.0），`pjtime` = 提交时间，`pjsc` = 用时秒。
                score = o.num("zpf"),
                fullScore = o.num("score"),
                evalTime = o.long("pjtime"),
                durationSeconds = o.num("pjsc")?.toInt(),
                libid = o.str("libid").orEmpty(),
                jxapid = o.str("jxapid").orEmpty(),
                jg0101id = o.str("jg0101id").orEmpty(),
                kcsxcode = o.str("kcsxcode").orEmpty(),
                dtzblx = o.str("dtzblx").orEmpty(),
                categoryName = o.str("kcsxname").orEmpty(),
                taskName = o.str("taskname").orEmpty(),
                lowScoreReason = o.str("dfyy").orEmpty(),
            )
        }
    }

    /**
     * 解析指标库，拿 `libid`（提交体要用）。
     *
     * 应答是数组：`[{"id":"17a1…","libname":"期末学生评价-2026版","score":100.0}]`。
     * 取第一条——实测每个任务只挂一个指标库。
     */
    fun parseLibId(jsonText: String): String? =
        runCatching {
            (json.parseToJsonElement(jsonText) as? JsonArray)
                ?.firstOrNull()
                ?.jsonObject
                ?.str("id")
        }.getOrNull()

    /**
     * 解析表单结构。
     *
     * `list[]` 是指标（实测每门课只有一条），`leveljson` 是**字符串形式的数组**，
     * 里面每个 `{level, weight}` 是一个等级。等级按分数**降序**排列——原生界面默认
     * 选中第一项就是最高分（用户口径「给最高分」）。
     */
    fun parseForm(jsonText: String): EvalForm? {
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return null
        val first = (root["list"] as? JsonArray)?.firstOrNull()?.jsonObject ?: return null
        val zbid = first.str("zbid") ?: return null
        val levels = parseLevels(first.str("leveljson")).sortedByDescending { it.score }
        if (levels.isEmpty()) return null
        return EvalForm(
            zbid = zbid,
            question = first.str("zbmc").orEmpty(),
            libid = first.str("libid").orEmpty(),
            mlid = first.str("ts1id").orEmpty(),
            mlmc = first.str("systemname1").orEmpty(),
            levels = levels,
            // 已评课程：服务端回已选等级 `dfdj`、指标满分 `fz`、学生备注 `result`；
            // 待评时前三者为空（`selectedLevel` / `remark` 为 null）。
            selectedLevel = first.str("dfdj"),
            fullScore = first.num("fz"),
            remark = first.str("result"),
            note = root.str("remark"),
        )
    }

    /** `leveljson` 是字符串里的数组，单独解一次；`weight` 才是分数。 */
    private fun parseLevels(raw: String?): List<EvalLevel> {
        val text = raw?.trim().orEmpty()
        if (!text.startsWith("[")) return emptyList()
        val arr = runCatching { json.parseToJsonElement(text).jsonArray }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val label = o.str("level")?.trim() ?: return@mapNotNull null
            val score = o["weight"]?.jsonPrimitive?.doubleOrNull?.toInt()
                ?: o["weight"]?.jsonPrimitive?.intOrNull
                ?: return@mapNotNull null
            EvalLevel(label = label, score = score)
        }
    }

    /**
     * 表单接口的完整 URL（参数全在查询串上，body 空）。
     *
     * 扩展参数口径与平台「查看 / 评价」弹层一致：`dtzblx=2` 带 `jxapid` / `jg0101id`，
     * `dtzblx=1` 带 `kkdwid` / `kclbcode`，其余为空。已评课程的只读详情走同一个接口，
     * 响应里多出 `dfdj` / `fz` / `result`（见 [parseForm]）。
     */
    fun formUrl(course: EvalCourse, libId: String): String {
        val jxapid = if (course.dtzblx == "2") course.jxapid else ""
        val jg0101id = if (course.dtzblx == "2") course.jg0101id else ""
        val kkdwid = if (course.dtzblx == "1") course.kkdwid else ""
        val kclbcode = if (course.dtzblx == "1") course.kcsxcode else ""
        return "$FORM_API?libid=$libId&tkid=&taskid=${course.xspjid}&xnxqid=${course.term}" +
            "&type=student_jdp&jxapid=$jxapid&jg0101id=$jg0101id" +
            "&libtaskid=${course.taskid}&kkdwid=$kkdwid&kclbcode=$kclbcode"
    }

    /** 课程列表请求体（`pjfs=4` 是学生阶段评，`pageSize` 一次取够）。 */
    fun courseListBody(taskId: String, term: String): String = buildJsonObject {
        put("page", buildJsonObject {
            put("conditions", "")
            put("custom", buildJsonObject { })
            put("orderBy", "")
            put("pageIndex", 1)
            put("pageSize", 100)
            put("paginationEnable", false)
        })
        put("kcmc", "")
        put("jgxm", "")
        put("pjfs", "4")
        put("xnxq", term)
        put("taskid", taskId)
    }.toString()

    /** 任务状态请求体。 */
    fun taskStateBody(taskId: String, term: String): String = buildJsonObject {
        put("taskid", taskId)
        put("xnxqid", term)
    }.toString()

    /** 任务汇总请求体（只带学期）。 */
    fun summaryBody(term: String): String = buildJsonObject {
        put("page", buildJsonObject {
            put("conditions", "")
            put("custom", buildJsonObject { })
            put("orderBy", "")
            put("pageIndex", 1)
            put("pageSize", 20)
            put("paginationEnable", false)
        })
        put("xnxq", term)
    }.toString()

    /**
     * 提交体。
     *
     * 字段口径来自 2026-12-14 真机抓包（一次真实的 A+ 提交）。几处别改坏：
     * - `taskid` / `task.id` 都是**课程的 `xspjid`**，不是外层任务 id；外层任务 id 走 `rwid`。
     * - `issubmit` 是 **0**（数字），不是字符串；`task.issave` 反而是字符串 `"0"`。
     * - `pjsc` 是评教时长（秒），实测 110。给个保守的 60，不拿 0 去撞「用时过短」校验。
     */
    fun submitBody(s: EvalSubmission, pjsc: Int = 60): String {
        val c = s.course
        val f = s.form
        return buildJsonObject {
            put("resultList", buildJsonArray {
                add(buildJsonObject {
                    put("id", "")
                    put("taskid", c.xspjid)
                    put("zbid", f.zbid)
                    put("dfdj", s.level.label)
                    put("subjectContent", s.remark)
                    put("xnxqid", c.term)
                    put("zblx", "")
                    put("rwid", c.taskid)
                    put("kkdwid", c.kkdwid)
                    put("dwid", c.kkdwid)
                    put("libid", f.libid)
                    put("score", s.level.score)
                    put("evaltype", 1)
                    put("mlid", f.mlid)
                    put("mlmc", f.mlmc)
                    put("pjsjid", c.pjsjid)
                    put("cpztcode", "1")
                    put("issubmit", 0)
                    put("cydj", "")
                    put("cyfz", null)
                    put("kqyzzb", null)
                    put("yzbdid", null)
                    put("dbfs", 1)
                    put("sfdx", 0)
                    put("sfkyd", 0)
                    put("isgrading", 1)
                })
            })
            put("task", buildJsonObject {
                put("id", c.xspjid)
                put("zpf", s.level.score)
                put("issave", "0")
                put("issubmit", 0)
                put("libid", f.libid)
                put("dfyy", "")
                put("pjsc", pjsc)
            })
        }.toString()
    }

    private fun JsonObject.str(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.num(key: String): Double? =
        this[key]?.jsonPrimitive?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }

    private fun JsonObject.long(key: String): Long? =
        this[key]?.jsonPrimitive?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }
}

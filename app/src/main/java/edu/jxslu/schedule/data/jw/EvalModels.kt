package edu.jxslu.schedule.data.jw

/**
 * 学生评教（教学质量评价平台）的数据模型（DESIGN §4.44，2026-12-14 原生化）。
 *
 * 为什么不再走 WebView：评教平台是 980~1285 宽的桌面 SPA，手机视口只有 980（铺满）
 * 或更窄——「查看」「评价」按钮在 `el-table` 最后一列，被挤到屏幕外，用户点不进去
 * （2026-12-14 真机实测 CSS x=998 / 1094）。原生界面直接把两屏画出来。
 *
 * **红线口径（用户 2026-12-14 拍板）**：App 调平台的**读写接口**，但答案是用户逐项选的、
 * 提交是用户点的——不是自动评教。默认选中最高档（A+ 98 分），可改。
 */
data class EvalCourse(
    /** 课程评教 id：表单接口的 `taskid` 参数，也是提交体里的 `taskid`。 */
    val xspjid: String,
    /** 外层任务 id：`libtaskid` 参数与提交体里的 `rwid`。 */
    val taskid: String,
    /** 评教数据 id：提交体里的 `pjsjid`。 */
    val pjsjid: String,
    val courseName: String,
    val teacherName: String,
    val term: String,
    val endDate: String,
    /** `issubmit == "1"` 已提交（列表里显示为已完成）。 */
    val submitted: Boolean,
    /** 开课单位 id：提交体里的 `kkdwid` / `dwid`。 */
    val kkdwid: String,
    /** 评教得分：列表接口的 `zpf`（已评 98.0；待评为空）。 */
    val score: Double? = null,
    /** 指标库满分：列表接口的 `score`（实测 100.0）。 */
    val fullScore: Double? = null,
    /** 评教提交时间（毫秒时间戳）：列表接口的 `pjtime`。 */
    val evalTime: Long? = null,
    /** 评教用时（秒）：列表接口的 `pjsc`。 */
    val durationSeconds: Int? = null,
    /** 指标库 id（列表行自带，详情表单的 `libid` 参数）。 */
    val libid: String = "",
    val jxapid: String = "",
    val jg0101id: String = "",
    val kcsxcode: String = "",
    /** 动态指标类型：`1` / `2` 决定详情表单带哪组扩展参数（与平台页面一致）。 */
    val dtzblx: String = "",
    /** 课程性质名（如「理论课（含实践）」），详情里展示。 */
    val categoryName: String = "",
    /** 评教任务名（列表接口 `taskname`），详情里展示。 */
    val taskName: String = "",
    /** 低分原因（列表接口 `dfyy`），有才展示。 */
    val lowScoreReason: String = "",
)

/** 评教表单：一个指标 + 一组等级。实测每门课只有一个指标（总体评价）。 */
data class EvalForm(
    val zbid: String,
    val question: String,
    val libid: String,
    /** 目录 id（提交体 `mlid`）。 */
    val mlid: String,
    /** 目录名（提交体 `mlmc`）。 */
    val mlmc: String,
    val levels: List<EvalLevel>,
    /** 已评时服务端回的已选等级（`dfdj`，如 `A+ (98分)`）；待评为空。 */
    val selectedLevel: String? = null,
    /** 指标满分（`fz`）。 */
    val fullScore: Double? = null,
    /** 学生已提交的备注（`list[].result`）；待评/未填为空。 */
    val remark: String? = null,
    /** 指标库的「注」（顶层 `remark`）；有才展示。 */
    val note: String? = null,
)

/** 一个等级：`A+ (98分)` + 98 分。 */
data class EvalLevel(
    val label: String,
    val score: Int,
)

/**
 * 一门课的提交内容。
 *
 * [level] 默认取表单里的最高档（[EvalForm.levels] 按分数降序，见 `EvalParser`）。
 * [remark] 备注（提交体 `subjectContent`），可空。
 */
data class EvalSubmission(
    val course: EvalCourse,
    val form: EvalForm,
    val level: EvalLevel,
    val remark: String = "",
)

/** 评教接口结果：成功带数据，失败带可展示的原因（与 `FetchResult` 同风格）。 */
sealed class EvalResult<out T> {
    data class Ok<T>(val value: T) : EvalResult<T>()

    /** 会话没了（要用户重登）。 */
    data class NeedLogin(val message: String) : EvalResult<Nothing>()

    /** 网络 / 协议 / 服务端错误。 */
    data class Failed(val message: String) : EvalResult<Nothing>()
}

/** 评教结果的展示口径（纯函数，单测钉住）。 */
object EvalDisplay {
    /** 得分：`98.0` → `98`，`98.5` → `98.5`。 */
    fun score(value: Double?): String? {
        val v = value ?: return null
        return if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()
    }

    /** 评教用时：`12` → `12 秒`，`191` → `3 分 11 秒`。 */
    fun duration(seconds: Int?): String? {
        val s = seconds ?: return null
        if (s < 0) return null
        return if (s < 60) "$s 秒" else "${s / 60} 分 ${s % 60} 秒"
    }

    /** 评教时间（毫秒时间戳）→ `yyyy-MM-dd HH:mm`（本地时区）。 */
    fun time(epochMillis: Long?): String? {
        val ms = epochMillis ?: return null
        return java.time.Instant.ofEpochMilli(ms)
            .atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    }
}

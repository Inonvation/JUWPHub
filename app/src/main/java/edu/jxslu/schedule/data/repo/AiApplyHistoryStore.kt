package edu.jxslu.schedule.data.repo

import android.content.Context
import edu.jxslu.schedule.data.local.MirroredJsonStore
import edu.jxslu.schedule.domain.AppliedEntry
import edu.jxslu.schedule.domain.ScheduleChangeRow
import edu.jxslu.schedule.domain.ScheduleCourseRow
import edu.jxslu.schedule.domain.ScheduleDiff
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 落盘文件名与日志 tag：基类构造参数里要用，所以放在文件级（不进 companion）。 */
private const val HISTORY_FILE = "ai_apply_history.json"
private const val TAG = "AiApplyHistory"

/**
 * 课表改动的应用留痕（DESIGN §4.39 / §4.17，2026-10-07；2026-11-03 起收录两路写入口）：
 * 每次**成功落库**记一条，`filesDir` 一份 JSON（新记录在顶、上限 [CAP] 条），供
 * 「调课记录」页查看；AI 调课那部分还能**撤销**。
 *
 * 两个来源（[AiApplyRecord.source]）：
 * - [AiApplyRecord.SOURCE_AI]：智能调课（`applyLocalChanges`）。存档行带 before/after，
 *   可栈式撤销；另存**通知原文**与**产出引擎**（文字识别 / AI，2026-12-11）。
 * - [AiApplyRecord.SOURCE_DETECT]：调课检测的自动合并（`applyScheduleChanges`）。
 *   只留痕**不可撤销**——那次合并推进了检测基线，反向撤课表却不退基线会让 App
 *   以为已与教务一致、差异从此不再提醒（要撤得连基线一起退，见 §4.17 的取舍）。
 *   因此这类记录不存 entries，只存摘要、计数与**本次落库的差异明细**
 *   （[AiApplyRecord.changes]，2026-12-11 起「调课记录」点开看变动卡片）。
 *
 * 为什么不是 Room：这层只是「用户做过什么」的旁路账本——语义与收件箱（留痕层）同类，
 * 与业务表没有外键关系；文件坏了按空处理，不影响主链路。选型与 `ScheduleBaselineStore`
 * 一致（filesDir + kotlinx JSON），数据是用户自己课表的派生记录，不加密、随备份走。
 *
 * **撤销是栈式的**：只能撤「最新一条未撤销」的 AI 记录（`latestUndoable`）。撤掉它之后，
 * 上一条才轮到可撤——调课是一串累积改动，倒着剥才是安全语义；跳着撤会让后来的改动
 * 压在旧快照上，产生半截还原。状态闸（`ScheduleUndo.plan` 逐条比指纹、对不上就跳过）
 * 仍然兜底：应用之后用户手动改过的行不会被静默吞掉。
 *
 * 记录里的 [AiApplyRecord.entries] 用 [ScheduleCourseRow]（带 id 与自定义时间）存档，
 * 反序列化后能原样重建 `AppliedEntry` 走同一条撤销事务。
 *
 * 骨架（内存 StateFlow 是真值 + 整份落盘镜像）已收进 `data/local/MirroredJsonStore`，
 * 本类只剩留痕语义与纯逻辑；落盘失败留痕的 tag 也从构造参数传过去。
 */
class AiApplyHistoryStore(context: Context) : MirroredJsonStore<List<AiApplyRecord>>(
    file = File(context.filesDir, HISTORY_FILE),
    serializer = ListSerializer(AiApplyRecord.serializer()),
    empty = emptyList(),
    tag = TAG,
) {

    /**
     * 记一条应用（新记录在顶）。写盘落 IO 线程。
     *
     * **本方法必须不抛**（2026-11-06 审计 A4 复核）。调用点在**落库事务之后**：
     * 事务已经提交、课表与日期覆盖都改完了，这里再抛出去会让整次「应用」显示为失败 ——
     * 用户以为没生效、再点一次，结果是**日期覆盖重复插入**（同一个 override 落两行，
     * 撤销时按 id 只撤得掉一条）。
     *
     * 所以写盘失败只在内存里记着 + `Log.w` 留痕（落盘那半在基类 `MirroredJsonStore`，
     * tag 由构造参数传进来），不向上传播；也别「顺手」把它改成会抛的实现。
     */
    suspend fun append(record: AiApplyRecord) {
        mutate { upsertInto(it, record) }
    }

    /** 标记一条记录已撤销（撤销动作完成后调用；找不到是空操作）。写盘落 IO 线程。 */
    suspend fun markUndone(id: Long) {
        mutate { markUndoneIn(it, id) }
    }

    /** 按 id 找一条（会话里的回执要核对它的撤销状态）。 */
    fun find(id: Long): AiApplyRecord? = state.value.firstOrNull { it.id == id }

    companion object {
        /** 留痕上限：50 条（与 U净 历史账单同量级），超出截掉最老的。 */
        const val CAP = 50

        private val json = Json { ignoreUnknownKeys = true }

        // ---- 纯逻辑（JVM 可测；落盘路径不进单测，同 UjingHistoryStore 口径） ----

        /** 新记录在顶；同 id 去重（不吃掉旧条目）。 */
        fun upsertInto(list: List<AiApplyRecord>, record: AiApplyRecord, cap: Int = CAP): List<AiApplyRecord> =
            (listOf(record) + list.filterNot { it.id == record.id }).take(cap)

        /** 标记已撤销（幂等）。 */
        fun markUndoneIn(list: List<AiApplyRecord>, id: Long): List<AiApplyRecord> =
            list.map { if (it.id == id && !it.undone) it.copy(undone = true) else it }

        /**
         * 可撤销的记录 = 最新一条**未撤销的 AI 记录**（列表新在前）。
         *
         * 不存在「跳着撤」：更早的记录要等它上面的都撤掉之后才轮到。
         * [aliveTimetableIds] 非空时跳过**课表已被删除**的记录——它们永远撤不动，
         * 但不该把栈堵死（用户还得能撤更早的记录）；`null` = 未知（不跳过，兜底旧行为）。
         * **教务合并的记录同样不挡栈**：它们本就不可撤销，堵在上面会让之后的 AI 应用
         * 永远撤不了（这类记录只留痕，见类注释）。
         */
        fun latestUndoable(
            list: List<AiApplyRecord>,
            aliveTimetableIds: Set<Long>? = null,
        ): AiApplyRecord? = list.firstOrNull {
            !it.undone && it.source == AiApplyRecord.SOURCE_AI &&
                (aliveTimetableIds == null || it.timetableId in aliveTimetableIds)
        }

        /** 序列化（纯函数，round-trip 有单测）。 */
        fun encode(list: List<AiApplyRecord>): String = json.encodeToString(list)

        /** 反序列化；坏数据抛给调用方兜（[load] 已兜成空表）。 */
        fun decode(raw: String): List<AiApplyRecord> = json.decodeFromString(raw)
    }
}

/** 一次应用的留痕。时间显示由 UI 从 [id]（epoch millis）格式化，不存字符串。 */
@Serializable
data class AiApplyRecord(
    val id: Long = 0L,
    /**
     * 写入口：[SOURCE_AI]（AI 调课）或 [SOURCE_DETECT]（调课检测的合并）。
     * 缺省按 AI 兜底——2026-11-03 之前的旧文件里全是 AI 记录。
     */
    val source: String = SOURCE_AI,
    val appliedCourses: Int = 0,
    val appliedOverrides: Int = 0,
    val skipped: Int = 0,
    /**
     * 按「处」计的条数（调课检测：**有落库的组**数——一次单周调课 = 1 处 / 库里 2 行，
     * 组里一行被指纹挡掉时仍算这一处已生效；AI 调课按行计，故为 0）。两种口径别混着显示。
     */
    val appliedGroups: Int = 0,
    /** 落库时的课表 id：撤销要按它落，不能按「撤销那一刻的当前课表」。 */
    val timetableId: Long = 0L,
    /** 一行摘要（受影响的课程名），列表里显示。 */
    val summary: String = "",
    /**
     * 本次应用的通知原文（2026-12-11，截断 [NOTICE_CAP] 字）：「调课记录」点开能回看
     * 当初贴的是什么。教务合并（[SOURCE_DETECT]）没有原文，留空。
     */
    val noticeText: String = "",
    /**
     * 产出这条记录的引擎（2026-12-11）：[ENGINE_AI] / [ENGINE_LOCAL]，只在
     * `source = ai` 时有意义；`source = detect` 写空串（不适用）。
     * 旧文件缺这个字段时按 [ENGINE_AI] 兜底——那之前只有 AI 一条链。
     */
    val engine: String = ENGINE_AI,
    /** 撤销所需的存档行；[SOURCE_DETECT] 不存（不可撤销）。 */
    val entries: List<AiAppliedEntryRow> = emptyList(),
    /**
     * 本次落库的差异明细（2026-12-11，只给 [SOURCE_DETECT] 用）：记录卡点开能看
     * 具体调了哪几门（与待处置缓存同型，展示口径复用 `ScheduleDiff.group`）。
     * AI 记录留空——它已有 [entries]，明细在 AI 调课页。
     */
    val changes: List<ScheduleChangeRow> = emptyList(),
    val overrideIds: List<Long> = emptyList(),
    val undone: Boolean = false,
) {
    /** 合计处数（课表改动 + 日期覆盖）。 */
    val applied: Int get() = appliedCourses + appliedOverrides

    /** 这条记录能不能撤销：只有 AI 调课那条链存了反向存档行。 */
    val undoable: Boolean get() = source == SOURCE_AI

    companion object {
        /** AI 调课（`applyLocalChanges`）。 */
        const val SOURCE_AI = "ai"

        /** 调课检测的「合并所选」（`applyScheduleChanges`）：只留痕，不可撤销。 */
        const val SOURCE_DETECT = "detect"

        /** 智能调课 · AI 分析（`AiScheduleClient`）。 */
        const val ENGINE_AI = "ai"

        /** 智能调课 · 本地文字识别（`NoticeParser`，2026-12-11）。 */
        const val ENGINE_LOCAL = "local"

        /** 通知原文的留痕上限（字）：一条通知通常几十到几百字，够回看又不撑大 JSON。 */
        const val NOTICE_CAP = 500
    }
}

/** [AppliedEntry] 的可序列化形态（before / after 走 [ScheduleCourseRow]，带 id）。 */
@Serializable
data class AiAppliedEntryRow(
    val kind: String = "",
    val before: ScheduleCourseRow? = null,
    val after: ScheduleCourseRow? = null,
)

/** 落库前：域对象 → 存档行。 */
internal fun AppliedEntry.toRow() = AiAppliedEntryRow(
    kind = kind.name,
    before = before?.let(ScheduleCourseRow::of),
    after = after?.let(ScheduleCourseRow::of),
)

/** 撤销前：存档行 → 域对象；kind 认不出（脏数据）时返回 null，调用方跳过该条。 */
internal fun AiAppliedEntryRow.toEntry(): AppliedEntry? {
    val k = runCatching { ScheduleDiff.ChangeKind.valueOf(kind) }.getOrNull() ?: return null
    return AppliedEntry(
        kind = k,
        before = before?.toCourse(),
        after = after?.toCourse(),
    )
}

package edu.jxslu.schedule.domain

import java.time.LocalDate

/**
 * 「当前课表」按日期自动选定（DESIGN §4.17）。
 *
 * 根因：归档会给每个学期各建一张课表，若「当前课表」只在导入那一刻定一次，开学后
 * 用户看到的还是上学期的表。这里把选择规则抽成纯函数，冷启动 / 导入完成 / 周期检查
 * 三处共用同一套判定。
 *
 * 三条口径：
 * 1. **只认带学期号的课表**：手建表也有默认开学日，参与判定会误命中；
 * 2. 今天落在某张表的学期区间内就选它，多张命中取 term 最大者（学期延长 / 重叠时
 *    以新学期为准）；
 * 3. 假期（没有任何表命中）退回「教务最近一次给出的当前学期」那张，再没有就返回 null
 *    ——保持现状，不回退到历史表。
 *
 * 判定不读写 DataStore，调用方拿结果去 `setCurrentTimetable`。
 */
object CurrentTimetableRules {

    /** 一张课表参与判定所需的全部信息。 */
    data class Candidate(
        val timetableId: Long,
        val term: String?,
        /** yyyy-MM-dd；null = 没配过学期，不参与日期判定。 */
        val startDate: LocalDate?,
        val totalWeeks: Int,
    )

    fun pick(candidates: List<Candidate>, today: LocalDate, preferredTerm: String?): Long? {
        val covering = candidates.filter { covers(it, today) }
        if (covering.isNotEmpty()) {
            return covering.maxByOrNull { TermNaming.sortKey(it.term) ?: Int.MIN_VALUE }?.timetableId
        }
        val preferred = preferredTerm?.takeIf { it.isNotBlank() } ?: return null
        return candidates.firstOrNull { it.term == preferred }?.timetableId
    }

    /** 今天是否落在该表的学期区间 `[开学日, 开学日 + 总周数×7)` 内。 */
    fun covers(candidate: Candidate, today: LocalDate): Boolean {
        if (candidate.term.isNullOrBlank()) return false
        val start = candidate.startDate ?: return false
        val weeks = candidate.totalWeeks.coerceIn(1, 30)
        return !today.isBefore(start) && today.isBefore(start.plusWeeks(weeks.toLong()))
    }

    /** 自动选表对当前课表的动作。 */
    enum class SyncAction {
        /** 应用自动选出的课表（若与当前相同则不必写，但基线仍更新），自动规则在学期边界接管。 */
        Apply,

        /** 保持用户当前选择不动：自动规则的目标没变，或首次升级识别出用户提前停在后续学期。 */
        Keep,
    }

    /** [syncCurrentTimetableToDate] 的决策结果；[baseline] 要写回偏好，供下次比较。 */
    data class SyncDecision(val action: SyncAction, val baseline: Long)

    /**
     * 自动选表与用户手动选择的协调。
     *
     * [autoBaseline] 是上一次自动规则选出的课表 id：手动选到别的表时，调用方记下「自动规则此刻
     * 会选谁」。之后只要自动规则算出的还是这个目标（[pickedId] == [autoBaseline]），说明只是
     * 日期还没走到新学期，必须保留用户的手动选择；只有目标变了（新学期开学 / 教务当前学期变了）
     * 才接管切表。
     *
     * [autoBaseline] 为 null 是升级迁移场景：老版本没有记录基线。此时若用户当前停在比自动目标
     * 更靠后的学期（[currentTerm] 的学期号大于 [pickedTerm]），说明是提前选择后续学期，保留；
     * 其余（当前就是目标 / 停在更早的旧学期 / 没得选）按原规则应用自动选择。
     */
    fun decideSync(
        pickedId: Long,
        currentId: Long?,
        autoBaseline: Long?,
        currentTerm: String?,
        pickedTerm: String?,
    ): SyncDecision {
        if (autoBaseline != null) {
            return if (pickedId == autoBaseline) {
                SyncDecision(SyncAction.Keep, autoBaseline)
            } else {
                SyncDecision(SyncAction.Apply, pickedId)
            }
        }
        val currentKey = TermNaming.sortKey(currentTerm)
        val pickedKey = TermNaming.sortKey(pickedTerm)
        val preserveAhead = currentId != null && currentId != pickedId &&
            currentKey != null && pickedKey != null && currentKey > pickedKey
        return SyncDecision(
            action = if (preserveAhead) SyncAction.Keep else SyncAction.Apply,
            baseline = pickedId,
        )
    }
}

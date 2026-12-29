package edu.jxslu.schedule.ui.inbox

import edu.jxslu.schedule.data.repo.AiApplyRecord
import edu.jxslu.schedule.domain.Course
import edu.jxslu.schedule.domain.CourseKind
import edu.jxslu.schedule.domain.InboxKeys
import edu.jxslu.schedule.domain.ScheduleChangeRow
import edu.jxslu.schedule.domain.ScheduleDiff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 收件箱消息 → 「调课记录」记录 id 的回查（2026-12-30）。
 *
 * 钉住的是旧消息的落点修复：2026-12-30 之前入箱的 `SCHEDULE_CHANGE` 消息 route 写的是
 * 处置页、没有 focusItemId，靠去重键里的差异指纹回查那次自动合并的记录。
 * 指纹算法一改（`ScheduleDiff.fingerprint` / `fingerprintOf`），这个回查就静默失效——
 * 旧消息又会落回空态处置页，所以用真实形态的 MODIFIED 夹具钉住。
 */
class InboxLandingTest {

    private fun course(position: String, start: Int) = Course(
        id = 0,
        name = "液压与气压传动A",
        teacher = "唐刚",
        position = position,
        day = 3,
        startSection = start,
        endSection = start + 1,
        weeks = setOf(18),
        kind = CourseKind.Theory,
    )

    private fun movedChange() = ScheduleDiff.Change(
        ScheduleDiff.ChangeKind.MODIFIED,
        old = course("教学北大楼(北B104)", 3),
        new = course("教学北大楼(北B213)", 7),
    )

    private fun detectRecord(id: Long, change: ScheduleDiff.Change) = AiApplyRecord(
        id = id,
        source = AiApplyRecord.SOURCE_DETECT,
        changes = listOf(ScheduleChangeRow.of(change)),
    )

    @Test
    fun `旧消息按去重键指纹回查到那次自动合并的记录`() {
        val change = movedChange()
        val key = InboxKeys.SCHEDULE_PREFIX + ScheduleDiff.fingerprintOf(listOf(change))
        val record = detectRecord(1798560522208L, change)

        assertEquals(1798560522208L, scheduleChangeRecordId(listOf(record), key))
    }

    @Test
    fun `纯冲突或混合轮的消息匹配不到记录`() {
        val change = movedChange()
        val record = detectRecord(1L, change)
        val other = ScheduleDiff.Change(
            ScheduleDiff.ChangeKind.ADDED,
            new = course("教学北大楼(北B213)", 7),
        )

        // 消息指纹含未合并的那条（混合轮）：与记录里「已落库」的差异指纹不同 → 不命中
        val mixedKey = InboxKeys.SCHEDULE_PREFIX + ScheduleDiff.fingerprintOf(listOf(change, other))
        assertNull(scheduleChangeRecordId(listOf(record), mixedKey))
        // 记录不是教务合并（AI 调课）→ 不参与回查
        assertNull(scheduleChangeRecordId(listOf(record.copy(source = AiApplyRecord.SOURCE_AI)), keyOf(change)))
        // 键不是调课消息的键
        assertNull(scheduleChangeRecordId(listOf(record), "score|2026-2027-1|abc"))
    }

    private fun keyOf(change: ScheduleDiff.Change): String =
        InboxKeys.SCHEDULE_PREFIX + ScheduleDiff.fingerprintOf(listOf(change))
}

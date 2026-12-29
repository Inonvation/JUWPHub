package edu.jxslu.schedule.data.repo

import edu.jxslu.schedule.domain.Course
import edu.jxslu.schedule.domain.CourseKind
import edu.jxslu.schedule.domain.Timetable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 新学期分阶段发布规则（DESIGN §4.17）：
 * - 理论 0 门、实验有课只算「实验课表已出」；理论有课且实验页可信才算完整；
 * - 只有实验课、理论未出的阶段课表不进入差异比对、不当检测目标（2026-12-29 修：
 *   此前按「term 最大」选目标，下学期实验课表一出，本学期的调课就再也检不到）。
 */
class ScheduleTermImportRulesTest {

    private fun lesson(name: String, kind: CourseKind = CourseKind.Theory) = Course(
        id = 0,
        name = name,
        teacher = "张三",
        position = "教一101",
        day = 3,
        startSection = 3,
        endSection = 4,
        weeks = setOf(1, 2, 3),
        kind = kind,
    )

    private fun timetable(id: Long, term: String?) = Timetable(
        id = id,
        name = "课表$id",
        createdAt = 0,
        sortOrder = 0,
        slotsCustomized = false,
        term = term,
    )

    @Test
    fun `理论为零实验有课只算实验课表已出`() {
        assertEquals(
            ScheduleTermImport.PublishStage.LabOnly,
            ScheduleTermImport.publishStage(theoryCount = 0, labCount = 4, labReliable = true),
        )
    }

    @Test
    fun `理论有课且实验页可信才算完整`() {
        assertEquals(
            ScheduleTermImport.PublishStage.Theory,
            ScheduleTermImport.publishStage(theoryCount = 20, labCount = 4, labReliable = true),
        )
        assertEquals(
            ScheduleTermImport.PublishStage.Theory,
            ScheduleTermImport.publishStage(theoryCount = 20, labCount = 0, labReliable = true),
        )
    }

    @Test
    fun `两页都空是未排课`() {
        assertEquals(
            ScheduleTermImport.PublishStage.Empty,
            ScheduleTermImport.publishStage(theoryCount = 0, labCount = 0, labReliable = true),
        )
    }

    @Test
    fun `实验页不可信时不发布也不补全`() {
        assertEquals(
            ScheduleTermImport.PublishStage.LabUnreliable,
            ScheduleTermImport.publishStage(theoryCount = 20, labCount = 0, labReliable = false),
        )
        assertEquals(
            ScheduleTermImport.PublishStage.LabUnreliable,
            ScheduleTermImport.publishStage(theoryCount = 0, labCount = 4, labReliable = false),
        )
    }

    @Test
    fun `只有实验课的阶段课表等待理论补全`() {
        val lab = lesson("实验课", CourseKind.Lab)
        assertTrue(ScheduleSync.isStagedLabOnly(listOf(lab)))
    }

    @Test
    fun `有理论课或没有实验课就不是阶段课表`() {
        val lab = lesson("实验课", CourseKind.Lab)
        val theory = lesson("高等数学")
        assertFalse(ScheduleSync.isStagedLabOnly(listOf(lab, theory)))
        assertFalse(ScheduleSync.isStagedLabOnly(listOf(theory)))
        // 空表不是阶段课表（没有可补全的实验课），不能靠它跳过检测
        assertFalse(ScheduleSync.isStagedLabOnly(emptyList()))
    }

    @Test
    fun `下学期只有实验课时检测目标仍是本学期的完整课表`() {
        val lab = lesson("实验课", CourseKind.Lab)
        val theory = lesson("高等数学")
        val current = timetable(1, "2026-2027-1") to listOf(theory, lab)
        val staged = timetable(6, "2026-2027-2") to listOf(lab)

        assertEquals(current.first, ScheduleSync.pickCheckTarget(listOf(current, staged)))
    }

    @Test
    fun `term 最大的完整课表才是检测目标`() {
        val old = timetable(1, "2026-2027-1") to listOf(lesson("高等数学"))
        val newer = timetable(6, "2026-2027-2") to listOf(lesson("大学物理"))
        assertEquals(newer.first, ScheduleSync.pickCheckTarget(listOf(old, newer)))
    }

    @Test
    fun `同一学期有复制表时取 id 最小的那张`() {
        val original = timetable(6, "2026-2027-2") to listOf(lesson("大学物理"))
        val copy = timetable(9, "2026-2027-2") to listOf(lesson("大学物理"))
        assertEquals(original.first, ScheduleSync.pickCheckTarget(listOf(copy, original)))
    }

    @Test
    fun `没有带学期的完整课表就不检测`() {
        val manual = timetable(1, null) to listOf(lesson("高等数学"))
        val staged = timetable(6, "2026-2027-2") to listOf(lesson("实验课", CourseKind.Lab))
        assertNull(ScheduleSync.pickCheckTarget(listOf(manual, staged)))
        assertNull(ScheduleSync.pickCheckTarget(emptyList()))
    }
}

package edu.jxslu.schedule.data.repo

import edu.jxslu.schedule.domain.Course
import edu.jxslu.schedule.domain.CourseKind
import edu.jxslu.schedule.domain.ScheduleCourseRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 新学期分阶段发布规则（DESIGN §4.17）：
 * - 理论 0 门、实验有课只算「实验课表已出」；理论有课且实验页可信才算完整；
 * - 只有实验课、理论未出的阶段课表不进入差异比对，理论公布时走补全而不是调课。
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
        val baseline = ScheduleBaselineStore.Snapshot(
            timetableId = 7,
            term = "2026-2027-2",
            courses = listOf(ScheduleCourseRow.of(lab)),
        )

        assertTrue(
            ScheduleSync.awaitingTheory(
                baseline = baseline,
                timetableId = 7,
                term = "2026-2027-2",
                current = listOf(lab),
            ),
        )
    }

    @Test
    fun `基线或库里已有理论课就不再是阶段课表`() {
        val lab = lesson("实验课", CourseKind.Lab)
        val theory = lesson("高等数学")
        val labOnly = ScheduleBaselineStore.Snapshot(
            timetableId = 7,
            term = "2026-2027-2",
            courses = listOf(ScheduleCourseRow.of(lab)),
        )
        val withTheory = ScheduleBaselineStore.Snapshot(
            timetableId = 7,
            term = "2026-2027-2",
            courses = listOf(ScheduleCourseRow.of(lab), ScheduleCourseRow.of(theory)),
        )

        assertFalse(
            ScheduleSync.awaitingTheory(withTheory, 7, "2026-2027-2", listOf(lab)),
        )
        assertFalse(
            ScheduleSync.awaitingTheory(labOnly, 7, "2026-2027-2", listOf(lab, theory)),
        )
    }

    @Test
    fun `基线不属于这张表或这个学期时不误判`() {
        val lab = lesson("实验课", CourseKind.Lab)
        val baseline = ScheduleBaselineStore.Snapshot(
            timetableId = 8,
            term = "2026-2027-2",
            courses = listOf(ScheduleCourseRow.of(lab)),
        )

        assertFalse(ScheduleSync.awaitingTheory(baseline, 7, "2026-2027-2", listOf(lab)))
        assertFalse(
            ScheduleSync.awaitingTheory(
                baseline.copy(timetableId = 7, term = "2026-2027-1"),
                7,
                "2026-2027-2",
                listOf(lab),
            ),
        )
    }
}

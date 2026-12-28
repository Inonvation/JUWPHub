package edu.jxslu.schedule.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 成绩变更检测（DESIGN §4.33）：钉住「什么算出分、什么算改分、什么不打扰」。
 */
class ScoreChangeDetectorTest {

    private fun record(
        term: String = "2025-2026-1",
        courseNo: String = "MATH101",
        name: String = "高等数学",
        score: Double? = null,
        scoreStr: String = "",
        status: String = "",
        pendingReview: Boolean = false,
    ) = ScoreRecord(
        term = term,
        courseNo = courseNo,
        name = name,
        score = score,
        scoreStr = scoreStr,
        status = status,
        pendingReview = pendingReview,
    )

    @Test
    fun `出分被识别`() {
        val changes = ScoreChangeDetector.detect(
            old = listOf(record()),
            new = listOf(record(score = 84.0, scoreStr = "84")),
        )
        assertEquals(1, changes.size)
        assertEquals(ScoreChangeDetector.Kind.PUBLISHED, changes[0].kind)
        assertEquals("2025-2026-1", changes[0].term)
        assertEquals("高等数学", changes[0].name)
        assertEquals("84", changes[0].scoreStr)
    }

    @Test
    fun `新出现的带分课程也算出分`() {
        // 教务后补录一门课（重修、缓考），旧库根本没这条
        val changes = ScoreChangeDetector.detect(
            old = emptyList(),
            new = listOf(record(score = 91.0, scoreStr = "91")),
        )
        assertEquals(1, changes.size)
        assertEquals(ScoreChangeDetector.Kind.PUBLISHED, changes[0].kind)
    }

    @Test
    fun `待评教解锁算出分`() {
        val changes = ScoreChangeDetector.detect(
            old = listOf(record(pendingReview = true, score = 84.0, scoreStr = "84")),
            new = listOf(record(score = 84.0, scoreStr = "84")),
        )
        assertEquals(1, changes.size)
        assertEquals(ScoreChangeDetector.Kind.PUBLISHED, changes[0].kind)
    }

    @Test
    fun `等级制成绩算出分`() {
        // 等级制 score 为 null，只有 scoreStr
        val changes = ScoreChangeDetector.detect(
            old = listOf(record(name = "体育")),
            new = listOf(record(name = "体育", scoreStr = "优")),
        )
        assertEquals(1, changes.size)
        assertEquals("优", changes[0].scoreStr)
    }

    @Test
    fun `改分被识别`() {
        val changes = ScoreChangeDetector.detect(
            old = listOf(record(score = 84.0, scoreStr = "84")),
            new = listOf(record(score = 91.0, scoreStr = "91")),
        )
        assertEquals(1, changes.size)
        assertEquals(ScoreChangeDetector.Kind.UPDATED, changes[0].kind)
        assertEquals("91", changes[0].scoreStr)
    }

    @Test
    fun `两侧都没分不算变更`() {
        val changes = ScoreChangeDetector.detect(
            old = listOf(record()),
            new = listOf(record()),
        )
        assertEquals(0, changes.size)
    }

    @Test
    fun `新侧待评教不出通知`() {
        val changes = ScoreChangeDetector.detect(
            old = listOf(record()),
            new = listOf(record(score = 84.0, scoreStr = "84", pendingReview = true)),
        )
        assertEquals(0, changes.size)
    }

    @Test
    fun `完全没变化返回空`() {
        val both = listOf(
            record(score = 84.0, scoreStr = "84"),
            record(courseNo = "ENG101", name = "大学英语", scoreStr = "优"),
        )
        assertEquals(0, ScoreChangeDetector.detect(both, both).size)
    }

    @Test
    fun `旧有新无的记录忽略`() {
        val changes = ScoreChangeDetector.detect(
            old = listOf(
                record(score = 84.0, scoreStr = "84"),
                record(courseNo = "GONE1", name = "退掉的课", score = 70.0, scoreStr = "70"),
            ),
            new = listOf(record(score = 84.0, scoreStr = "84")),
        )
        assertEquals(0, changes.size)
    }

    @Test
    fun `结果按学期与课程名排序`() {
        val changes = ScoreChangeDetector.detect(
            old = emptyList(),
            new = listOf(
                record(term = "2026-2027-1", courseNo = "B", name = "大学英语", score = 88.0, scoreStr = "88"),
                record(term = "2025-2026-1", courseNo = "Z", name = "体育", scoreStr = "优"),
                record(term = "2025-2026-1", courseNo = "A", name = "高等数学", score = 84.0, scoreStr = "84"),
            ),
        )
        // 课程名按码点序（体 U+4F53 < 高 U+9AD8），跨学期按学期串升序
        assertEquals(
            listOf("2025-2026-1|体育", "2025-2026-1|高等数学", "2026-2027-1|大学英语"),
            changes.map { "${it.term}|${it.name}" },
        )
    }

    @Test
    fun `同学期同课程含补考记录且无变化时不误报`() {
        val both = listOf(
            record(score = 45.0, scoreStr = "45", status = "正常考试"),
            record(score = 72.0, scoreStr = "72", status = "补考"),
        )
        assertEquals(0, ScoreChangeDetector.detect(both, both).size)
    }

    @Test
    fun `补考新出分仅报告补考一条不误报原成绩`() {
        val old = listOf(
            record(score = 45.0, scoreStr = "45", status = "正常考试"),
        )
        val new = listOf(
            record(score = 45.0, scoreStr = "45", status = "正常考试"),
            record(score = 72.0, scoreStr = "72", status = "补考"),
        )
        val changes = ScoreChangeDetector.detect(old, new)
        assertEquals(1, changes.size)
        assertEquals(ScoreChangeDetector.Kind.PUBLISHED, changes[0].kind)
        assertEquals("72", changes[0].scoreStr)
    }

    @Test
    fun `同一批成绩仅自增 id 与返回顺序变化不误报`() {
        // 按学期替换写库会重建 id，检测不能依赖它
        val old = listOf(
            record(score = 45.0, scoreStr = "45").copy(id = 1),
            record(score = 72.0, scoreStr = "72").copy(id = 2),
        )
        val new = listOf(
            record(score = 72.0, scoreStr = "72").copy(id = 7),
            record(score = 45.0, scoreStr = "45").copy(id = 8),
        )
        assertEquals(0, ScoreChangeDetector.detect(old, new).size)
    }

    @Test
    fun `不同考试性质的成绩不互相抵消`() {
        // 若分组不含考试性质，补考 45 会抵消掉旧正考 45，只报一条
        val changes = ScoreChangeDetector.detect(
            old = listOf(record(score = 45.0, scoreStr = "45", status = "正常考试")),
            new = listOf(
                record(score = 50.0, scoreStr = "50", status = "正常考试"),
                record(score = 45.0, scoreStr = "45", status = "补考"),
            ),
        )
        assertEquals(
            listOf(
                ScoreChangeDetector.Kind.PUBLISHED to "45",
                ScoreChangeDetector.Kind.UPDATED to "50",
            ),
            changes.map { it.kind to it.scoreStr },
        )
    }

    @Test
    fun `正考不变仅补考记录消失不报变更`() {
        val changes = ScoreChangeDetector.detect(
            old = listOf(
                record(score = 45.0, scoreStr = "45", status = "正常考试"),
                record(score = 72.0, scoreStr = "72", status = "补考"),
            ),
            new = listOf(record(score = 45.0, scoreStr = "45", status = "正常考试")),
        )
        assertEquals(0, changes.size)
    }

    @Test
    fun `同键同分重复记录按条数抵消`() {
        val two = listOf(record(score = 80.0, scoreStr = "80"), record(score = 80.0, scoreStr = "80"))
        assertEquals(0, ScoreChangeDetector.detect(two, two).size)
        assertEquals(0, ScoreChangeDetector.detect(two, two.take(1)).size)

        val changes = ScoreChangeDetector.detect(two, two + record(score = 80.0, scoreStr = "80"))
        assertEquals(1, changes.size)
        assertEquals(ScoreChangeDetector.Kind.PUBLISHED, changes[0].kind)
    }

    @Test
    fun `新增成绩排在原成绩前面不误报原成绩`() {
        val changes = ScoreChangeDetector.detect(
            old = listOf(record(score = 60.0, scoreStr = "60")),
            new = listOf(record(score = 75.0, scoreStr = "75"), record(score = 60.0, scoreStr = "60")),
        )
        assertEquals(1, changes.size)
        assertEquals(ScoreChangeDetector.Kind.PUBLISHED, changes[0].kind)
        assertEquals("75", changes[0].scoreStr)
    }

    @Test
    fun `同键等级制成绩只报真正变化的一条`() {
        val changes = ScoreChangeDetector.detect(
            old = listOf(record(scoreStr = "合格"), record(scoreStr = "良")),
            new = listOf(record(scoreStr = "优"), record(scoreStr = "合格")),
        )
        assertEquals(1, changes.size)
        assertEquals(ScoreChangeDetector.Kind.UPDATED, changes[0].kind)
        assertEquals("优", changes[0].scoreStr)
    }

    @Test
    fun `同键待评教记录解锁只报解锁的一条`() {
        val changes = ScoreChangeDetector.detect(
            old = listOf(
                record(score = 84.0, scoreStr = "84"),
                record(score = 70.0, scoreStr = "70", pendingReview = true),
            ),
            new = listOf(record(score = 70.0, scoreStr = "70"), record(score = 84.0, scoreStr = "84")),
        )
        assertEquals(1, changes.size)
        assertEquals(ScoreChangeDetector.Kind.PUBLISHED, changes[0].kind)
        assertEquals("70", changes[0].scoreStr)
    }

    @Test
    fun `同组同时出分与改分时结果不随返回顺序变化`() {
        val old = listOf(record(score = 60.0, scoreStr = "60"), record())
        val new = listOf(record(score = 65.0, scoreStr = "65"), record(score = 90.0, scoreStr = "90"))
        val expected = listOf(
            ScoreChangeDetector.Kind.UPDATED to "65",
            ScoreChangeDetector.Kind.PUBLISHED to "90",
        )
        fun kinds(o: List<ScoreRecord>, n: List<ScoreRecord>) =
            ScoreChangeDetector.detect(o, n).map { it.kind to it.scoreStr }
        assertEquals(expected, kinds(old, new))
        assertEquals(expected, kinds(old.reversed(), new.reversed()))
    }

    @Test
    fun `同键含一条已出分和一条待评教锁定时无变化不误报`() {
        val both = listOf(
            record(score = 84.0, scoreStr = "84"),
            record(score = 70.0, scoreStr = "70", pendingReview = true),
        )
        assertEquals(0, ScoreChangeDetector.detect(both, both).size)
    }
}

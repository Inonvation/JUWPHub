package edu.jxslu.schedule.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 本地文字识别（`NoticeParser`，2026-12-11）的契约用例。
 *
 * 钉住四件容易被顺手改坏的事：
 * 1. **单次调课落成「缩周 + 目标周新增」两行**——只改 weeks 会把整门课挪走；
 * 2. **停一门课的一次是缩周，不是整天停课**——SUSPENDED 会误伤同一天别的课；
 * 3. **认不出的句子必须可见**（rejected），不许静默吞；
 * 4. **中文数字 / 全角字符**能进解析（通知里这两种写法最常见）。
 *
 * 语料故意用真实通知的写法（书名号、括号里的星期、`第N周`、区间放假、按课表上课）。
 */
class NoticeParserTest {

    /** 2026-09-07 是周一：第 1 周 = 09-07…09-13，第 16 周周一 = 12-21。 */
    private val semester = SemesterConfig(startDate = "2026-09-07", totalWeeks = 20)

    private val today = LocalDate.of(2026, 12, 11)

    private fun course(
        id: Long,
        name: String,
        day: Int,
        start: Int,
        end: Int,
        position: String = "教一101",
    ) = Course(
        id = id,
        name = name,
        teacher = "张三",
        position = position,
        day = day,
        startSection = start,
        endSection = end,
        weeks = (1..16).toSet(),
        kind = CourseKind.Theory,
    )

    private val courses = listOf(
        course(1, "高等数学", day = 3, start = 3, end = 4),
        course(2, "线性代数", day = 5, start = 5, end = 6, position = "教一202"),
        course(3, "大学物理", day = 1, start = 3, end = 4),
    )

    private fun parse(text: String, existing: List<ScheduleOverride> = emptyList()) =
        NoticeParser.parse(text, NoticeParser.Context(courses, semester, today, existing))

    // ------------------------------------------------------------------
    // 单次调课
    // ------------------------------------------------------------------

    @Test
    fun `第N周某天的课调到另一天 = 缩周 + 目标周新增`() {
        val result = parse(
            "因老师出差，第16周周三（12月23日）第3-4节《高等数学》调至第16周周五（12月25日）" +
                "第5-6节，教室改为教二202。",
        )

        assertEquals(2, result.changes.size)
        val modified = result.changes[0]
        assertEquals(ScheduleDiff.ChangeKind.MODIFIED, modified.kind)
        assertEquals("高等数学", modified.old!!.name)
        // 只摘掉第 16 周：其余 15 周必须原样保留（整门课挪走是最常见的错法）
        assertEquals((1..15).toSet(), modified.new!!.weeks)

        val added = result.changes[1]
        assertEquals(ScheduleDiff.ChangeKind.ADDED, added.kind)
        assertEquals(setOf(16), added.new!!.weeks)
        assertEquals(5, added.new!!.day)
        assertEquals(5, added.new!!.startSection)
        assertEquals(6, added.new!!.endSection)
        assertEquals("教二202", added.new!!.position)
        // 计数按「一次调课」= 1 处，不是 2 行
        assertTrue(result.message.contains("1 处"))
        assertTrue(result.rejected.isEmpty())
    }

    @Test
    fun `目标没写周次时按同周处理`() {
        val result = parse("第16周周三第3-4节《高等数学》调到周五第5-6节。")

        assertEquals(2, result.changes.size)
        assertEquals(setOf(16), result.changes[1].new!!.weeks)
        assertEquals(5, result.changes[1].new!!.day)
    }

    @Test
    fun `只写日期不写周次也能定位到那一周`() {
        // 12-16 是第 15 周周三，12-18 是同周周五
        val result = parse("12月16日（周三）的《高等数学》调到12月18日（周五）第5-6节。")

        assertEquals(2, result.changes.size)
        assertEquals(setOf(15), result.changes[1].new!!.weeks)
        assertEquals(5, result.changes[1].new!!.day)
    }

    @Test
    fun `本周下周按今天换算周次`() {
        // today = 2026-12-11（第 14 周周五）
        val result = parse("本周三第3-4节《高等数学》调到本周五第5-6节。")

        assertEquals(2, result.changes.size)
        assertEquals(setOf(14), result.changes[1].new!!.weeks)
        assertEquals(5, result.changes[1].new!!.day)
    }

    // ------------------------------------------------------------------
    // 停课 / 放假
    // ------------------------------------------------------------------

    @Test
    fun `停一门课的一次 = 缩周，不是整天停课`() {
        val result = parse("10月14日（第6周周三）第3-4节《高等数学》停课一次。")

        assertEquals(1, result.changes.size)
        assertEquals(ScheduleDiff.ChangeKind.MODIFIED, result.changes.single().kind)
        assertEquals((1..16).toSet() - 6, result.changes.single().new!!.weeks)
        // 关键：不能退化成日期覆盖（那会把同一天别的课一起停掉）
        assertTrue(result.overrides.isEmpty())
    }

    @Test
    fun `放假区间 = 一条 SUSPENDED 覆盖`() {
        val result = parse("10月1日至10月7日放假，教学活动暂停。")

        assertTrue(result.changes.isEmpty())
        val override = result.overrides.single()
        assertEquals(OverrideKind.SUSPENDED, override.kind)
        assertEquals("2026-10-01", override.fromDate)
        assertEquals("2026-10-07", override.toDate)
    }

    @Test
    fun `整天停课 = 单日 SUSPENDED`() {
        val result = parse("第8周周一停课一天。")

        val override = result.overrides.single()
        assertEquals(OverrideKind.SUSPENDED, override.kind)
        assertEquals("2026-10-26", override.fromDate)
        assertEquals("2026-10-26", override.toDate)
    }

    // ------------------------------------------------------------------
    // 借课（调休补课）
    // ------------------------------------------------------------------

    @Test
    fun `某日按某周某天课表上课 = FOLLOW`() {
        val result = parse("9月27日（周日）按10月2日（周五）课表上课。")

        val override = result.overrides.single()
        assertEquals(OverrideKind.FOLLOW, override.kind)
        assertEquals("2026-09-27", override.fromDate)
        assertEquals(4, override.sourceWeek)   // 10-02 落在第 4 周
        assertEquals(5, override.sourceWeekday)
    }

    @Test
    fun `整天调课 = 源日停课 + 目标日借课`() {
        val result = parse("第16周周三的课调到第16周周五。")

        assertEquals(2, result.overrides.size)
        assertEquals(OverrideKind.SUSPENDED, result.overrides[0].kind)
        assertEquals("2026-12-23", result.overrides[0].fromDate)
        assertEquals(OverrideKind.FOLLOW, result.overrides[1].kind)
        assertEquals("2026-12-25", result.overrides[1].fromDate)
        assertEquals(16, result.overrides[1].sourceWeek)
        assertEquals(3, result.overrides[1].sourceWeekday)
    }

    // ------------------------------------------------------------------
    // 换教室 / 中文数字
    // ------------------------------------------------------------------

    @Test
    fun `没写周次的换教室 = 整门课改地点`() {
        val result = parse("《线性代数》周五第5-6节改在实验楼B301。")

        val change = result.changes.single()
        assertEquals(ScheduleDiff.ChangeKind.MODIFIED, change.kind)
        assertEquals("实验楼B301", change.new!!.position)
        // 整门课：周次不变
        assertEquals((1..16).toSet(), change.new!!.weeks)
        assertEquals(5, change.new!!.day)
    }

    @Test
    fun `中文数字与顿号节次能解析`() {
        val result = parse("第十周周一第三、四节《大学物理》调到第十周周二第五、六节。")

        assertEquals(2, result.changes.size)
        assertEquals(setOf(10), result.changes[1].new!!.weeks)
        assertEquals(2, result.changes[1].new!!.day)
        assertEquals(5, result.changes[1].new!!.startSection)
        assertEquals(6, result.changes[1].new!!.endSection)
    }

    @Test
    fun `补课 = 目标时间新增一条`() {
        val result = parse("第16周周四第9-10节《大学物理》补课。")

        val change = result.changes.single()
        assertEquals(ScheduleDiff.ChangeKind.ADDED, change.kind)
        assertEquals(setOf(16), change.new!!.weeks)
        assertEquals(4, change.new!!.day)
        assertEquals(9, change.new!!.startSection)
    }

    @Test
    fun `该时段本来就有这门课时不当补课`() {
        // 大学物理第 16 周周一 3-4 节本来就有课
        val result = parse("第16周周一第3-4节《大学物理》补课。")

        assertTrue(result.changes.isEmpty())
        assertTrue(result.rejected.single().reason.contains("已经有"))
    }

    @Test
    fun `换教师 = 整门课改教师`() {
        val result = parse("《线性代数》任课教师改为王五老师。")

        val change = result.changes.single()
        assertEquals(ScheduleDiff.ChangeKind.MODIFIED, change.kind)
        assertEquals("王五", change.new!!.teacher)
        assertEquals((1..16).toSet(), change.new!!.weeks)
    }

    @Test
    fun `短课名不命中场所名`() {
        // 课表里有「体育」，通知说的是「体育馆」——不能把体育课当成被调对象
        val withSport = courses + Course(
            id = 4,
            name = "体育",
            teacher = "李四",
            position = "操场",
            day = 2,
            startSection = 1,
            endSection = 2,
            weeks = (1..16).toSet(),
            kind = CourseKind.Theory,
        )
        val result = NoticeParser.parse(
            "第16周周三第3-4节调到体育馆。",
            NoticeParser.Context(withSport, semester, today),
        )

        assertTrue(result.changes.isEmpty())
        assertTrue(result.rejected.isNotEmpty())
    }

    // ------------------------------------------------------------------
    // 失败与兜底
    // ------------------------------------------------------------------

    @Test
    fun `课表里没有这门课时明说，不退回整天停课`() {
        val result = parse("10月14日第3-4节《大学英语》停课一次。")

        assertTrue(result.changes.isEmpty())
        assertTrue(result.overrides.isEmpty())
        assertTrue(result.rejected.single().reason.contains("大学英语"))
    }

    @Test
    fun `认不出的句子进 rejected，可见不静默`() {
        val result = parse("因故停课。具体补课时间另行通知。")

        assertTrue(result.changes.isEmpty())
        // 第一句有停课动词但没有日期/课程 → 报出来；第二句没有任何可执行信息 → 静默跳过
        assertEquals(1, result.rejected.size)
        assertTrue(result.message.contains("没识别出"))
    }

    @Test
    fun `没有任何课表信息时不报噪音`() {
        val result = parse("请同学们注意查看群消息。")

        assertTrue(result.changes.isEmpty())
        assertTrue(result.overrides.isEmpty())
        assertTrue(result.rejected.isEmpty())
        assertFalse(result.message.contains("未识别"))
    }

    @Test
    fun `已生效的日期安排不重复报`() {
        val existing = listOf(
            ScheduleOverride(
                fromDate = "2026-10-01",
                toDate = "2026-10-07",
                kind = OverrideKind.SUSPENDED,
            ),
        )
        val result = parse("10月1日至10月7日放假，教学活动暂停。", existing)

        assertTrue(result.overrides.isEmpty())
        assertTrue(result.rejected.single().reason.contains("已经生效"))
    }

    // ------------------------------------------------------------------
    // 归一化
    // ------------------------------------------------------------------

    @Test
    fun `归一化处理全角与中文数字`() {
        assertEquals("第10周周1 第3-4节", NoticeParser.normalize("第十周周一 第三、四节"))
        assertEquals("12月17日第3-4节", NoticeParser.normalize("１２月１７日第３－４节"))
    }
}

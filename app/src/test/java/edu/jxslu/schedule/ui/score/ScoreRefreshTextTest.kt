package edu.jxslu.schedule.ui.score

import edu.jxslu.schedule.data.repo.ScoreSync
import edu.jxslu.schedule.domain.ScoreChangeDetector
import edu.jxslu.schedule.ui.common.NoticeTone
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 成绩页下拉刷新结果文案（2026-12-28）。
 *
 * 钉住三件事：首导、有差异、无差异各自的说法；失败必须带 Error 语气；
 * 同步层并发让位不能伪装成刷新成功。
 */
class ScoreRefreshTextTest {

    private fun change(
        kind: ScoreChangeDetector.Kind = ScoreChangeDetector.Kind.PUBLISHED,
        name: String = "高等数学",
    ) = ScoreChangeDetector.Change(
        kind = kind,
        term = "2026-2027-1",
        name = name,
        scoreStr = "92",
    )

    @Test
    fun `首次导入按学期与门数提示`() {
        val feedback = scoreRefreshFeedback(
            ScoreSync.Result.Updated(terms = 2, records = 18, firstImport = true),
        )

        assertEquals("已自动导入 18 门成绩（2 个学期）", feedback.text)
        assertEquals(NoticeTone.Success, feedback.tone)
    }

    @Test
    fun `检测到变动时自动更新并报条数`() {
        val feedback = scoreRefreshFeedback(
            ScoreSync.Result.Updated(
                terms = 1,
                records = 5,
                changes = listOf(
                    change(),
                    change(kind = ScoreChangeDetector.Kind.UPDATED, name = "大学物理"),
                ),
            ),
        )

        assertEquals("已自动更新 2 条成绩变动", feedback.text)
        assertEquals(NoticeTone.Success, feedback.tone)
    }

    @Test
    fun `没有新增或改分时明确说无变动`() {
        val feedback = scoreRefreshFeedback(
            ScoreSync.Result.Updated(terms = 1, records = 5),
        )

        assertEquals("已刷新：成绩没有新增或改分", feedback.text)
        assertEquals(NoticeTone.Info, feedback.tone)
    }

    @Test
    fun `失败原因原样带出并用 Error 语气`() {
        val feedback = scoreRefreshFeedback(ScoreSync.Result.Failed("没取到成绩数据，请重新登录"))

        assertEquals("刷新失败：没取到成绩数据，请重新登录", feedback.text)
        assertEquals(NoticeTone.Error, feedback.tone)
    }

    @Test
    fun `并发让位与跳过都不伪装成成功`() {
        val inProgress = scoreRefreshFeedback(ScoreSync.Result.InProgress)
        val skipped = scoreRefreshFeedback(ScoreSync.Result.Skipped)

        assertEquals("成绩正在同步，请稍候", inProgress.text)
        assertEquals(NoticeTone.Info, inProgress.tone)
        assertEquals("本次没有刷新成绩", skipped.text)
        assertEquals(NoticeTone.Info, skipped.tone)
    }
}

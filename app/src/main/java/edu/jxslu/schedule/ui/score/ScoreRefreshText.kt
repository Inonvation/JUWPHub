package edu.jxslu.schedule.ui.score

import edu.jxslu.schedule.data.repo.ScoreSync
import edu.jxslu.schedule.ui.common.NoticeFeedback
import edu.jxslu.schedule.ui.common.NoticeTone

/**
 * 成绩页下拉刷新的结果提示（2026-12-28）。
 *
 * 刷新走 [ScoreSync.sync] 的 force 路径：抓取、差异检测与按学期替换都在同步层完成，
 * 这里只把结果翻译成一句用户能看懂的话。提示条语气：成功导入 / 有变动用 Success，
 * 无变动 / 并发让位用 Info，失败用 Error。
 */
internal fun scoreRefreshFeedback(result: ScoreSync.Result): NoticeFeedback = when (result) {
    is ScoreSync.Result.Updated -> when {
        result.firstImport -> NoticeFeedback(
            text = "已自动导入 ${result.records} 门成绩（${result.terms} 个学期）",
            tone = NoticeTone.Success,
        )
        result.changes.isNotEmpty() -> NoticeFeedback(
            text = "已自动更新 ${result.changes.size} 条成绩变动",
            tone = NoticeTone.Success,
        )
        else -> NoticeFeedback(
            text = "已刷新：成绩没有新增或改分",
            tone = NoticeTone.Info,
        )
    }
    is ScoreSync.Result.Failed -> NoticeFeedback(
        text = "刷新失败：${result.reason}",
        tone = NoticeTone.Error,
    )
    ScoreSync.Result.InProgress -> NoticeFeedback(
        text = "成绩正在同步，请稍候",
        tone = NoticeTone.Info,
    )
    ScoreSync.Result.Skipped -> NoticeFeedback(
        text = "本次没有刷新成绩",
        tone = NoticeTone.Info,
    )
}

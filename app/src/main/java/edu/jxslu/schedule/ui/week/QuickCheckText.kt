package edu.jxslu.schedule.ui.week

import edu.jxslu.schedule.data.repo.ExamSync
import edu.jxslu.schedule.data.repo.ScheduleSync
import edu.jxslu.schedule.data.repo.ScheduleTermImport
import edu.jxslu.schedule.domain.ScheduleDiff
import edu.jxslu.schedule.domain.TermNaming
import edu.jxslu.schedule.ui.common.NoticeTone

/**
 * 课表页「快速检测」的一次结果（DESIGN §4.17，2026-11-18）。
 *
 * [hasChanges] 单独给出来而不是让 UI 从文案里猜：提示条据此决定要不要挂「查看」
 * （落调课处置页），文案怎么改都不该影响那个动作。
 */
data class QuickCheckFeedback(
    val text: String,
    val tone: NoticeTone,
    val hasChanges: Boolean,
)

/**
 * 快速检测的三条链结果 → 一句提示（纯函数，`QuickCheckTextTest` 钉住）。
 *
 * 三条链各说一句、用「；」连接：一次点击动了四份数据（理论课表 / 实验课表 / 考试 /
 * 下一学期课表），只报其中一份，用户会以为另一份没查。考试那一路尤其不能吞——
 * 「考试变动自动合并」开着时它**当场写课表**，不说就是静默改课。
 *
 * 新学期探测只在真的命中时占一句：没排课是常态，每次都写「下学期还没出」会让这条
 * 提示变成噪音。实验课表与理论课表各自命中时分开说，避免实验先出被说成整张课表已出。
 *
 * 语气：任一路失败 = Error；发现差异 = Warning（要用户处置）；否则 Info。
 */
internal fun quickCheckFeedback(
    schedule: ScheduleSync.CheckResult,
    exam: ExamSync.Result,
    probe: ScheduleTermImport.ProbeResult? = null,
    firstTerm: String? = null,
): QuickCheckFeedback {
    // 计数单位是「一次调课」而不是行级差异（与处置页 / 通知 / hub 入口行同口径）
    val ok = schedule as? ScheduleSync.CheckResult.Ok
    val groups = ok?.let { ScheduleDiff.group(it.changes).size } ?: 0
    val leftover = ok?.leftover ?: 0
    val failed = schedule is ScheduleSync.CheckResult.Failed || exam is ExamSync.Result.Failed
    val examChanged = (exam as? ExamSync.Result.Updated)?.changes?.isNotEmpty() == true
    val newTerm = when (probe) {
        is ScheduleTermImport.ProbeResult.Found -> {
            val label = TermNaming.gradeLabel(probe.term, firstTerm) ?: probe.term
            "新学期理论课表已出：${label}（理论 ${probe.theoryCount} 门、实验 ${probe.labCount} 门，已导入，可在课表管理里切换）"
        }
        is ScheduleTermImport.ProbeResult.LabFound -> {
            val label = TermNaming.gradeLabel(probe.term, firstTerm) ?: probe.term
            "新学期实验课表已出：${label}（${probe.labCount} 门，已导入，理论课表尚未公布）"
        }
        else -> null
    }

    val parts = buildList {
        when (schedule) {
            // 差异已由 check 直接并进课表（2026-12-11），文案必须说「已合并」；
            // 冲突组没并进去，单独报「待确认」，别让人以为全改完了
            is ScheduleSync.CheckResult.Ok -> add(
                when {
                    groups > 0 -> "已自动合并 $groups 处调课差异" +
                        if (leftover > 0) "（另有 $leftover 处待确认）" else ""
                    leftover > 0 -> "$leftover 处调课差异与你改过的课冲突，待确认"
                    else -> "课表无变动"
                },
            )
            is ScheduleSync.CheckResult.Failed -> add("课表检测失败（${schedule.reason}）")
            ScheduleSync.CheckResult.Skipped -> add("课表未比对（没有带学期号的课表，先从教务导入一次）")
        }
        when (exam) {
            is ExamSync.Result.Updated -> add(
                when {
                    exam.changes.isEmpty() -> "考试无变动"
                    else -> "考试 ${exam.changes.size} 条变动" +
                        if (exam.merged > 0) "（已并入课表）" else ""
                },
            )
            is ExamSync.Result.Failed -> add("考试检测失败（${exam.reason}）")
            // force 下不会走到这两个分支，留着是因为 Result 是公开类型
            ExamSync.Result.InProgress -> add("考试检查正在进行")
            ExamSync.Result.Skipped -> add("考试未检查")
        }
        newTerm?.let { add(it) }
    }

    return QuickCheckFeedback(
        // 「已检查」只在两路都真跑完时才说：任一路失败 / 跳过还挂这句，读起来像整轮成功
        text = (if (failed || schedule is ScheduleSync.CheckResult.Skipped) "" else "已检查：") +
            parts.joinToString("；"),
        tone = when {
            failed -> NoticeTone.Error
            groups > 0 || leftover > 0 || examChanged -> NoticeTone.Warning
            else -> NoticeTone.Info
        },
        hasChanges = groups > 0 || leftover > 0,
    )
}

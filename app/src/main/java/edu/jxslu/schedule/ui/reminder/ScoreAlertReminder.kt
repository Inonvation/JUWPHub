package edu.jxslu.schedule.ui.reminder

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.R
import edu.jxslu.schedule.SubpageScreen
import edu.jxslu.schedule.SubpageRequest
import edu.jxslu.schedule.data.repo.ExamSync
import edu.jxslu.schedule.data.repo.PendingLaunch
import edu.jxslu.schedule.data.repo.PendingNotification
import edu.jxslu.schedule.data.repo.ScoreSync
import edu.jxslu.schedule.data.repo.ScheduleTermImport
import edu.jxslu.schedule.domain.ExamChangeDetector
import edu.jxslu.schedule.domain.ExamChangeText
import edu.jxslu.schedule.domain.ScheduleAlertDefaults
import edu.jxslu.schedule.domain.ScoreAlertDefaults
import edu.jxslu.schedule.domain.TermNaming
import edu.jxslu.schedule.domain.WenquRules
import edu.jxslu.schedule.subpageLaunchIntent
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import edu.jxslu.schedule.data.prefs.wenquActivityAlertEnabled
import edu.jxslu.schedule.data.prefs.wenquActivityIntervalHours
import edu.jxslu.schedule.data.prefs.wenquGrabPinnedId

/**
 * 成绩/考试变动提醒（DESIGN §4.33）：新出分、复查改分、考试发布/调整时发一条通知。
 *
 * 编排与 [BalanceAlertReminder] 同一套模式（状态驱动，没有可预排的时刻）：
 * WorkManager 周期核对（间隔 = 设置里的档位）+ 冷启动补查 + 设置变更后立即评估。
 * 与余额提醒的差别是数据来源——这里驱动 `ScoreSync` / `ExamSync` 打教务接口，
 * 闸门（成功才落时刻、失败不写、不重试）在各自的 sync 类里，本类只管「拿到结果后
 * 要不要发通知、点通知去哪」。
 *
 * 三条口径（改之前先读）：
 *
 * 1. **首跑/换学期不通知**：第一次抓到的全量是基线不是「变动」；考试基线为空或学期
 *    切换时 `ExamSync` 返回空变更，这里只按变更列表发，天然满足。
 * 2. **没变更就不发**：检查成功但成绩/考试没动静是常态，静默；有变更也各发一条
 *    （成绩一条、考试一条），同一次检查内不合并——两者的点击落点不同。
 * 3. **考试提醒与自动合并是两件事**（2026-11-03 起）：提醒开关只决定发不发通知；
 *    「考试变动自动合并」（默认开，`exam_auto_merge_enabled`）决定检测到变动后要不要
 *    把最新考试列表并进当前课表（写库在 `ExamSync` → `ScheduleRepository.mergeExamCourses`，
 *    只补/改考试行）。提醒关、合并开时本类仍要叫醒考试那一路，但一条通知都不发；
 *    点通知落**考试页**（`SubpageScreen.EXAMS`，2026-09-30 由教务导入页改过来）。
 *
 * **工作名与 Worker 类名一经发布不要改**：`KEEP` 策略下老任务按类名实例化，
 * 改名会让已排的周期任务实例化失败且不会重排，兜底永久消失（同 `BalanceAlertCheckWorker`）。
 */
object ScoreAlertReminder {

    private const val TAG = "ScoreAlert"

    /** 周期核对（间隔 = 设置档位，默认 6 小时）。 */
    private const val PERIODIC_WORK = "score_alert_periodic"

    /** 即时评估（冷启动 / 开关与间隔变更）。 */
    private const val ONE_SHOT_WORK = "score_alert_check"

    /** [enqueueCheck] 的入参键：非空 = 只跑那一路（目前只有问渠用，见 [enqueueWenquCheck]）。 */
    internal const val KEY_ONLY_CHAIN = "only_chain"

    /** [enqueueCheck] 的入参键：true = 冷启动补查（闸门阈值减半，见 [check]）。 */
    internal const val KEY_EAGER = "eager"

    /** 「只跑问渠那一路」的取值。 */
    private const val CHAIN_WENQU = "wenqu"

    private const val CHANNEL_ID = "score_alert"

    /** 成绩通知：固定 id/tag/requestCode，与考试那条及既有通知互不覆盖。 */
    private const val SCORE_NOTIFICATION_ID = 1008
    private const val SCORE_NOTIFICATION_TAG = "score_alert"

    /** 考试通知：id 必须与成绩不同，否则两条通知会互相顶掉。 */
    private const val EXAM_NOTIFICATION_ID = 1009
    private const val EXAM_NOTIFICATION_TAG = "exam_alert"

    /**
     * 通知点击落点的 requestCode（[3008]/[3009]）。**不能复用通知 id**：PendingIntent
     * 的身份是「requestCode + Intent.filterEquals」，两条落点 intent 一个指向成绩页、
     * 一个指向教务导入页，只差 extra——requestCode 撞了会互相改写落点
     * （同 `BalanceAlertReminder` 3005/3006 的纪律）。
     */
    private const val SCORE_REQUEST_CODE = 3008
    private const val EXAM_REQUEST_CODE = 3009

    /** 成绩通知最多列出的门数，多出的折叠成「等 N 门」。 */
    private const val MAX_LINES = 4

    /**
     * 周期核对：**五个开关都关时撤销**任务而不是留着空跑（同 [BalanceAlertReminder]）。
     * 幂等策略：**间隔没变时 KEEP**，免得每次冷启动都把周期相位推后；间隔变了用
     * REPLACE 换周期（2.7.1 没有 UPDATE 策略；REPLACE 取消旧任务重新排，只在用户
     * 改间隔那一刻发生）。已排周期记在 DataStore（`alert_periodic_interval`），
     * 进程重启后也能比对；0 = 当前没有在排的周期任务。
     *
     * 间隔（2026-10-04 起各链独立设置，2026-10-08 加问渠那路）取**五条链的最小档**：
     * 周期任务只负责「按最勤的那条叫醒」，各路自己的 `shouldAttemptAt` 用各自的间隔与
     * 检查时刻决定真抓还是跳过——把成绩设成 1 小时、调课设成 24 小时，任务每小时醒来一次，
     * 调课那路自己会挡住 23 次。
     *
     * 选课提醒（DESIGN §4.35）搭同一趟车：核对时它自己顺带刷新轮次快照。
     */
    suspend fun ensurePeriodicWork(context: Context) {
        runCatching {
            val prefs = Graph.displayPrefs(context)
            val workManager = WorkManager.getInstance(context)
            // 盯了指定活动（问渠蹲点）也要靠这趟周期任务：没有它，「名额空出」永远看不到
            val pinned = prefs.wenquGrabPinnedId.first() > 0L
            val scoreOn = prefs.scoreAlertEnabled.first()
            // 考试链的「开」= 提醒开或自动合并开：合并靠这趟检查发现变动（2026-11-03）
            val examChainOn = prefs.examAlertEnabled.first() || prefs.examAutoMergeEnabled.first()
            val selectionOn = prefs.selectionAlertEnabled.first()
            val scheduleOn = prefs.scheduleAlertEnabled.first()
            val wenquOn = prefs.wenquActivityAlertEnabled.first()
            // 注意：**不再有「全关撤销」分支**（2026-11-19）。新学期课表探测是恒开的
            // （用户口径：不设开关，跟首启自动导入一样），它必须搭这趟周期任务，所以任务常驻。
            // 间隔取「已开启各链」与探测固定档（24h）的最小值。
            val intervalHours = buildList {
                if (scoreOn) add(ScoreAlertDefaults.coerceIntervalHours(prefs.scoreAlertIntervalHours.first()))
                if (examChainOn) add(ScoreAlertDefaults.coerceIntervalHours(prefs.examAlertIntervalHours.first()))
                if (selectionOn) {
                    add(ScoreAlertDefaults.coerceIntervalHours(prefs.selectionAlertIntervalHours.first()))
                }
                if (scheduleOn) {
                    add(ScheduleAlertDefaults.coerceIntervalHours(prefs.scheduleAlertIntervalHours.first()))
                }
                if (wenquOn) {
                    add(WenquRules.coerceActivityIntervalHours(prefs.wenquActivityIntervalHours.first()))
                }
                // 盯了活动时这一路要 1 小时一轮（其它路的检查时刻各自自判，不会被带快）
                if (pinned) add(WenquRules.GRAB_PIN_CHECK_INTERVAL_HOURS)
                // 新学期探测固定 24 小时档（`ScheduleTermImport.NEW_TERM_PROBE_INTERVAL_MS`）
                add(ScheduleTermImport.NEW_TERM_PROBE_INTERVAL_HOURS)
            }.min()
            val request = PeriodicWorkRequestBuilder<ScoreAlertCheckWorker>(intervalHours.toLong(), TimeUnit.HOURS)
                .setConstraints(connectedConstraint())
                .build()
            if (prefs.alertPeriodicInterval() == intervalHours) {
                workManager.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.KEEP, request)
            } else {
                workManager.enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.REPLACE, request)
                prefs.setAlertPeriodicInterval(intervalHours)
            }
        }.onFailure { Log.w(TAG, "ensurePeriodicWork failed", it) }
    }

    /**
     * 即时评估（REPLACE：连着改两次只跑最后一次）。冷启动与设置变更都走这里。
     *
     * [eager] = 冷启动补查（[edu.jxslu.schedule.JuwApplication] 传 true）：闸门阈值减半，
     * 兜住「距上次成功检查还没满整档」时打开 App 也不查的空窗；设置变更入口不传——
     * 它已清检查时刻，闸门必开。
     */
    fun enqueueCheck(context: Context, onlyChain: String? = null, eager: Boolean = false) {
        runCatching {
            val request = OneTimeWorkRequestBuilder<ScoreAlertCheckWorker>()
                .setConstraints(connectedConstraint())
                .setInputData(
                    Data.Builder().apply {
                        onlyChain?.let { putString(KEY_ONLY_CHAIN, it) }
                        if (eager) putBoolean(KEY_EAGER, true)
                    }.build(),
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(ONE_SHOT_WORK, ExistingWorkPolicy.REPLACE, request)
        }.onFailure { Log.w(TAG, "enqueueCheck failed", it) }
    }

    /**
     * **只跑问渠那一路**的一次性核对（问渠设置页改开关 / 间隔时用）。
     *
     * 为什么不能直接走 [onSettingsChanged]：那个会把五路的检查时刻一起清 0，
     * 于是用户只是动一下「新增志愿活动提醒」，成绩 / 考试 / 选课 / 调课四路就各打一次教务
     * （2026-10-08 复查发现）。问渠是第三方功能，不该顺带骚扰教务。
     */
    fun enqueueWenquCheck(context: Context) = enqueueCheck(context, onlyChain = CHAIN_WENQU)

    /**
     * 设置变更（开关或间隔档位）后的统一入口：清掉三条链路的检查时刻再排即时评估。
     *
     * 清时刻的理由同 `BalanceAlertReminder.onSettingsChanged`：用户刚开的开关/刚改的间隔，
     * 就是想按新规则立刻评估一次；沿用旧时刻的话开关当天不会生效（`shouldAttemptAt`
     * 会直接 Skipped）。选课那条原来靠 SelectionScreen 的开关自己清，考试页一直漏清，
     * 现在统一收口到这里，调用方不用再各管一遍。首次评估抓到的全量会被 `ScoreSync` /
     * `ExamSync` 当基线（firstImport / 空基线），不发通知。
     *
     * **问渠那一路不在这里**——它有自己的 [enqueueWenquCheck]（见上）。
     */
    suspend fun onSettingsChanged(context: Context) {
        runCatching {
            val prefs = Graph.displayPrefs(context)
            prefs.setScoreAlertCheckMillis(0)
            prefs.setExamAlertCheckMillis(0)
            prefs.setSelectionRoundsCheckMillis(0)
            prefs.setScheduleCheckMillis(0)
        }.onFailure { Log.w(TAG, "clear check millis failed", it) }
        ensurePeriodicWork(context)
        enqueueCheck(context)
    }

    /**
     * 核对一次：成绩、考试、选课各查各的（开关各自独立），有变更/到期才发通知。
     * 整体兜异常：后台任务里任何失败都不该让 Worker 报错重试（重试会再打一次教务）。
     *
     * [onlyChain] 非空 = **只跑那一路**（设置页改问渠提醒时用，见 [enqueueWenquCheck]）。
     * [eager] = 冷启动补查：只有成绩/考试两路吃它（闸门阈值减半），选课/调课/问渠
     * 三路各自口径不动。
     *
     * 通知总开关只拦「发通知」，不拦核对本身（2026-10-06 收件箱 §4.38）：成绩/考试的
     * 入箱不依赖通知——通知全关的用户恰好是最依赖收件箱的人。选课/调课两路不在此列：
     * 前者的入箱点在「通知发成功」内（发不出就不落已发键也不入箱，下一轮还有机会），
     * 后者的调度开关在 [ScheduleAlertReminder.check] 内部自判。
     */
    suspend fun check(context: Context, onlyChain: String? = null, eager: Boolean = false) {
        runCatching {
            val prefs = Graph.displayPrefs(context)
            // 盯了指定活动（问渠蹲点）也要叫醒问渠那一路——见 WenquActivityAlertReminder.checkPinnedSlot
            val wenquPinned = prefs.wenquGrabPinnedId.first() > 0L
            if (onlyChain == CHAIN_WENQU) {
                if (prefs.wenquActivityAlertEnabled.first() || wenquPinned) {
                    WenquActivityAlertReminder.check(context)
                }
                return
            }
            val scoreOn = prefs.scoreAlertEnabled.first()
            val examOn = prefs.examAlertEnabled.first()
            // 考试链：提醒与自动合并各自独立，任一开着就要跑检查（合并靠它发现变动）
            val examChainOn = examOn || prefs.examAutoMergeEnabled.first()
            val selectionOn = prefs.selectionAlertEnabled.first()
            val scheduleOn = prefs.scheduleAlertEnabled.first()
            val wenquOn = prefs.wenquActivityAlertEnabled.first()
            val notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
            // 新学期课表探测**恒开**（DESIGN §4.17，2026-11-19 用户口径：不设开关，跟首启
            // 自动导入课表同口径）。它有自己的 24h 闸门、已有课表与「用户删过」两重判定，
            // 所以放在开关判断之前——全关的用户也要探测，否则新学期课表永远不会自动出现。
            checkNewTerm(context, notificationsEnabled, force = false)
            if (!scoreOn && !examChainOn && !selectionOn && !scheduleOn && !wenquOn && !wenquPinned) return
            if (scoreOn) checkScores(context, notificationsEnabled, eager)
            if (examChainOn) checkExams(context, notificationsEnabled, eager, notify = examOn)
            // 选课提醒自带落盘去重与闹钟重排（DESIGN §4.35），这里只负责按周期叫醒它
            if (selectionOn) SelectionAlertReminder.check(context)
            // 变动检测的差异段（DESIGN §4.17 重立）：闸门与静默纪律在 ScheduleSync.check
            if (scheduleOn) ScheduleAlertReminder.check(context)
            // 问渠新活动（DESIGN §4.45）：第五路，自带开关 / 间隔闸门与首跑建基线
            // （盯了指定活动时也走它——那一路自判，不受新活动开关与间隔影响）
            if (wenquOn || wenquPinned) WenquActivityAlertReminder.check(context)
        }.onFailure { Log.w(TAG, "check failed", it) }
    }

    /**
     * 下一学期课表探测（DESIGN §4.17）：实验课表先出时通知「实验课表已出」，理论课表
     * 公布时通知「理论课表已出」；完整后差异才按调课提醒。恒开，不受提醒开关控制；
     * 入箱在 `ScheduleTermImport` 内部完成，通知受系统通知权限与免扰时段约束。
     *
     * [force] = 手动快速检测：不吃 24 小时闸门。
     */
    internal suspend fun checkNewTerm(context: Context, notificationsEnabled: Boolean, force: Boolean) {
        runCatching {
            when (val probe = Graph.scheduleTermImport(context).probeNextTerm(force = force)) {
                is ScheduleTermImport.ProbeResult.Found -> {
                    Log.i(TAG, "new term theory ready: ${probe.term} (${probe.theoryCount}+${probe.labCount})")
                    if (!notificationsEnabled) return@runCatching
                    val label = TermNaming.gradeLabel(
                        probe.term,
                        Graph.displayPrefs(context).scheduleFirstTerm(),
                    )
                    ScheduleAlertReminder.notifyTheoryTerm(
                        context,
                        probe.term,
                        label,
                        probe.theoryCount,
                        probe.labCount,
                    )
                }
                is ScheduleTermImport.ProbeResult.LabFound -> {
                    Log.i(TAG, "new term lab ready: ${probe.term} (${probe.labCount} labs)")
                    if (!notificationsEnabled) return@runCatching
                    val label = TermNaming.gradeLabel(
                        probe.term,
                        Graph.displayPrefs(context).scheduleFirstTerm(),
                    )
                    ScheduleAlertReminder.notifyLabTerm(context, probe.term, label, probe.labCount)
                }
                is ScheduleTermImport.ProbeResult.Failed -> Log.i(TAG, "new term probe failed: ${probe.reason}")
                // NotYet / Skipped 是正常空态（没排课 / 闸门未到 / 已有课表），静默
                else -> Unit
            }
        }.onFailure { Log.w(TAG, "new term probe error", it) }
    }

    // ------------------------------------------------------------------
    // 成绩
    // ------------------------------------------------------------------

    private suspend fun checkScores(context: Context, notificationsEnabled: Boolean, eager: Boolean) {
        when (val result = Graph.scoreSync(context).sync(eager = eager)) {
            is ScoreSync.Result.Updated -> {
                if (result.firstImport) return // 首次导入是基线，不是变动
                if (result.changes.isEmpty()) return
                // 免扰时段（DESIGN §3.7）：出分是事实型通知（eventAt=null），拦下入队
                // 待时段结束后补发，不丢弃。入箱在 ScoreSync 已完成，不受此影响
                val held = notificationsEnabled && QuietHoursGate.intercept(
                    context,
                    PendingNotification(
                        tag = SCORE_NOTIFICATION_TAG,
                        notificationId = SCORE_NOTIFICATION_ID,
                        channelId = CHANNEL_ID,
                        category = NotificationCompat.CATEGORY_REMINDER,
                        title = if (result.changes.size == 1) "新成绩：${result.changes[0].name}"
                        else "有 ${result.changes.size} 门新成绩",
                        text = scoresText(result.changes),
                        enqueuedAt = System.currentTimeMillis(),
                        launch = PendingLaunch(
                            kind = PendingLaunch.Kind.SUBPAGE,
                            requestCode = SCORE_REQUEST_CODE,
                            screen = SubpageScreen.SCORES.name,
                            clearTask = true,
                        ),
                    ),
                )
                if (notificationsEnabled && !held) postScores(context, result.changes)
            }
            else -> Unit // Skipped / InProgress / Failed 一律静默，失败闸门不落时刻
        }
    }

    // ------------------------------------------------------------------
    // 考试
    // ------------------------------------------------------------------

    /**
     * 考试那一路：检查（顺带自动合并课表，见 `ExamSync`）+ 按需发通知。
     * [notify] = 提醒开关开着；关着时只合并、不发通知（开关独立，2026-11-03）。
     */
    private suspend fun checkExams(
        context: Context,
        notificationsEnabled: Boolean,
        eager: Boolean,
        notify: Boolean,
    ) {
        when (val result = Graph.examSync(context).sync(eager = eager)) {
            is ExamSync.Result.Updated -> {
                if (result.changes.isEmpty()) return
                if (!notify) return
                val text = examsText(result.changes, result.merged)
                // 免扰时段（DESIGN §3.7）：考试变动是事实型通知，拦下待补发
                val held = notificationsEnabled && QuietHoursGate.intercept(
                    context,
                    PendingNotification(
                        tag = EXAM_NOTIFICATION_TAG,
                        notificationId = EXAM_NOTIFICATION_ID,
                        channelId = CHANNEL_ID,
                        category = NotificationCompat.CATEGORY_REMINDER,
                        title = if (result.changes.size == 1) "考试安排有变动"
                        else "有 ${result.changes.size} 条考试变动",
                        text = text,
                        enqueuedAt = System.currentTimeMillis(),
                        launch = PendingLaunch(
                            kind = PendingLaunch.Kind.SUBPAGE,
                            requestCode = EXAM_REQUEST_CODE,
                            screen = SubpageScreen.EXAMS.name,
                            clearTask = true,
                        ),
                    ),
                )
                if (notificationsEnabled && !held) postExams(context, result.changes, text)
            }
            else -> Unit
        }
    }

    // ------------------------------------------------------------------
    // 通知
    // ------------------------------------------------------------------

    /** 成绩通知正文（拦截入队与即时发送共用同一份，两处各写迟早漂）。 */
    private fun scoresText(
        changes: List<edu.jxslu.schedule.domain.ScoreChangeDetector.Change>,
    ): String {
        val lines = changes.take(MAX_LINES).map { "${it.name}：${it.scoreStr}" }
        val rest = changes.size - lines.size
        return buildString {
            append(lines.joinToString("\n"))
            if (rest > 0) append("\n等 $rest 门")
        }
    }

    /**
     * 考试通知正文（共用口径同 [scoresText]；单条正文见 [ExamChangeText]，与收件箱同一份）。
     * [merged] > 0 时补一行「已自动合并到课表」：自动写库没有确认弹窗，通知里必须说一声。
     */
    private fun examsText(changes: List<ExamChangeDetector.Change>, merged: Int = 0): String {
        val lines = changes.take(MAX_LINES).map { change ->
            val prefix = if (change.kind == ExamChangeDetector.Kind.NEW) "新增" else "调整"
            "$prefix：${ExamChangeText.describe(change)}"
        }
        val rest = changes.size - lines.size
        return buildString {
            append(lines.joinToString("\n"))
            if (rest > 0) append("\n等 $rest 条")
            if (merged > 0) append("\n已自动合并到课表")
        }
    }

    /** 成绩通知：正文列「课程名：分数」，超出 [MAX_LINES] 折叠。点击落成绩页。 */
    private fun postScores(
        context: Context,
        changes: List<edu.jxslu.schedule.domain.ScoreChangeDetector.Change>,
    ) {
        val text = scoresText(changes)
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bell)
            .setContentTitle(if (changes.size == 1) "新成绩：${changes[0].name}" else "有 ${changes.size} 门新成绩")
            .setContentText(text.lines().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    SCORE_REQUEST_CODE,
                    subpageLaunchIntent(context, SubpageRequest(SubpageScreen.SCORES))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(SCORE_NOTIFICATION_TAG, SCORE_NOTIFICATION_ID, notification)
        }.onFailure { Log.w(TAG, "notify scores failed", it) }
    }

    /** 考试通知：正文列「新增/调整：课程 日期 时刻 地点」。点击落考试页。 */
    private fun postExams(
        context: Context,
        changes: List<ExamChangeDetector.Change>,
        text: String,
    ) {
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_bell)
            .setContentTitle(if (changes.size == 1) "考试安排有变动" else "有 ${changes.size} 条考试变动")
            .setContentText(text.lines().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    EXAM_REQUEST_CODE,
                    subpageLaunchIntent(context, SubpageRequest(SubpageScreen.EXAMS))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(EXAM_NOTIFICATION_TAG, EXAM_NOTIFICATION_ID, notification)
        }.onFailure { Log.w(TAG, "notify exams failed", it) }
    }

    private fun ensureChannel(context: Context) {
        // IMPORTANCE_DEFAULT：出分不是「马上要做的事」，不值得横幅打断
        ensureReminderChannel(
            context,
            CHANNEL_ID,
            "成绩与考试提醒",
            NotificationManager.IMPORTANCE_DEFAULT,
            "新出成绩、复查改分或考试安排变动时提醒",
        )
    }

    private fun connectedConstraint(): Constraints =
        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
}

/**
 * 成绩/考试核对 Worker。**类名不要改**：WorkManager 把类名存进自己的库，老版本排下的
 * 周期任务在应用升级后仍是这个名字；改名会让那些任务实例化失败，而 `KEEP`/`UPDATE`
 * 策略下已排任务不会按新类名重排（同 `BalanceAlertCheckWorker` 的理由）。
 */
class ScoreAlertCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // 入参非空 = 只跑那一路（问渠设置页改开关时用，见 ScoreAlertReminder.enqueueWenquCheck）；
        // eager = 冷启动补查（JuwApplication 传入），成绩/考试两路闸门阈值减半
        ScoreAlertReminder.check(
            applicationContext,
            inputData.getString(ScoreAlertReminder.KEY_ONLY_CHAIN),
            inputData.getBoolean(ScoreAlertReminder.KEY_EAGER, false),
        )
        return Result.success()
    }
}

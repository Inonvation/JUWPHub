package edu.jxslu.schedule.ui.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import edu.jxslu.schedule.ui.widget.LifeWidgetSync
import edu.jxslu.schedule.ui.widget.TodayWidgetRefresh
import edu.jxslu.schedule.ui.widget.WaterWidgetSync
import java.util.concurrent.TimeUnit

/**
 * 15 分钟一次的「周期维护」合并入口（2026-12-12，性能 R5）。
 *
 * 合并前是**两个**独立的 15 分钟周期任务：`today_widget_periodic`（刷桌面小组件）与
 * `class_reminder_periodic`（补发上课提醒）。两者读的是同一份 `semester / timeSlots /
 * courses / overrides`，却在 WorkManager 里各占一条队列——理想情况下系统会把它们
 * 排进同一个维护窗口，但**没有任何保证**：被省电策略打散时就是一天 192 次唤醒
 * （96 + 96）。合并成一条之后上限是 96 次，且两份读库只做一遍。
 *
 * 纪律：
 * - **旧名必须显式撤销**：升级用户的设备上还排着合并前那两个任务，不 cancel 就是
 *   「新旧并行、唤醒翻倍」，正好和这次改动的目的相反。
 * - 每一步独立 `runCatching`：小组件刷新失败不该把上课提醒一起拖掉（两者本来互不相关）。
 * - 周期仍是 15 分钟：`ClassReminder` 的补发窗口按它算（闹钟被 ROM 推迟时的兜底），
 *   拉长会让「课已经上了才响」的风险变大。
 */
object PeriodicMaintenance {

    /** 合并后的唯一任务名。**改它等于让老用户的旧任务失去去重**，别随便动。 */
    private const val WORK = "periodic_maintenance"

    /** 合并前的两个任务名（只用于撤销，不再排）。 */
    private const val LEGACY_WIDGET = "today_widget_periodic"
    private const val LEGACY_REMINDER = "class_reminder_periodic"

    /** 幂等：`KEEP` 策略下重复调用不会重置已有周期。 */
    fun ensureScheduled(context: Context) {
        val workManager = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        runCatching { workManager.cancelUniqueWork(LEGACY_WIDGET) }
        runCatching { workManager.cancelUniqueWork(LEGACY_REMINDER) }
        val request = PeriodicWorkRequestBuilder<MaintenanceWorker>(15, TimeUnit.MINUTES).build()
        runCatching {
            workManager.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

/**
 * 周期维护本体：桌面小组件 + 生活/开水小组件 + 上课提醒补发。
 *
 * 顺序按「用户感知强度」排：小组件先刷（回到桌面就能看到新内容），提醒补发放最后
 * （它有自己的精确闹钟，这里只是兜底）。
 */
class MaintenanceWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        edu.jxslu.schedule.data.diag.DiagLog.event("refresh", "periodic")
        // 小组件：无实例绑定时是廉价空跑（内部先查 getGlanceIds）
        runCatching { TodayWidgetRefresh.refreshNow(applicationContext) }
        // 生活小组件（DESIGN §3.6 二条目改版）：电费副行是本地镜像（零网络）；
        // 校园卡余额只做 2 小时闸门取数。无实例 / 无凭证 / 闸门未到都是空跑
        runCatching { LifeWidgetSync.onPeriodicTick(applicationContext) }
        // 开水两卡（DESIGN §3.6「开水两卡」）：口径同上
        runCatching { WaterWidgetSync.onPeriodicTick(applicationContext) }
        // 上课提醒：窗口内有该发的就发（去重），再重排下一个精确闹钟
        runCatching {
            ReminderNotifications.postDueReminderIfAny(applicationContext)
            ClassReminder.scheduleNext(applicationContext)
        }
        return Result.success()
    }
}

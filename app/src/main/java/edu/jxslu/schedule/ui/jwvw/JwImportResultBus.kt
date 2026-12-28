package edu.jxslu.schedule.ui.jwvw

import android.os.SystemClock
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.ui.common.AppNoticeVisuals
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.showNotice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 教务导入 → 主界面的一次性结果通道（DESIGN §3.3）。
 *
 * 导入窗口（`JwImportActivity`）与主界面是两个 Activity，没有共同的 CompositionLocal，
 * 「导入完成」弹窗只在导入窗口里出现，点「完成」就 `finish()` 回课表页，那一页什么都看不到
 * （2026-09-29 用户指出）。这里按 [edu.jxslu.schedule.ui.campus.PayCodeResultBus] 的形态
 * 开一条进程内通道：主界面根层统一消费（切 Tab 不重建），独立二级窗口各挂一份；
 * 队列用认领 / 完成语义，避免同一条在多个消费点重复弹出。
 *
 * [JwImportOutcome.publishedAtMs] 用 `SystemClock.elapsedRealtime()`，取值方只在新鲜期内展示：
 * 从「我的 → 学校统一认证」进导入的用户回到的是二级页，主界面根层消费点虽然常驻，
 * 但二级页窗口会先消费；没有这道闸门，旧消息仍可能在后续组合里迟到冒出。
 */
data class JwImportOutcome(
    val text: String,
    val publishedAtMs: Long,
    val tone: NoticeTone = NoticeTone.Success,
    /**
     * 这条气泡该挂多久。默认 `Short`（4 秒）够读一句结论；课表导入成功那条带了口径说明
     * （[SCHEDULE_IMPORT_CAVEAT]）明显更长，由调用点传 `Long`（10 秒）。
     * 别把默认值改成长——队列是串行的（[OutcomeQueue] 等当前这条 finish 才换下一条），
     * 每条都占十秒会把「教材未同步」拖到用户离开这一页之后。
     */
    val duration: SnackbarDuration = SnackbarDuration.Short,
) {
    /** 是否还在新鲜期内（[FRESH_WINDOW_MS]）。 */
    fun isFresh(nowMs: Long = SystemClock.elapsedRealtime()): Boolean =
        nowMs - publishedAtMs <= FRESH_WINDOW_MS

    companion object {
        /** 读完完成弹窗再点「完成」通常几秒，给一分钟足够。 */
        const val FRESH_WINDOW_MS = 60_000L
    }
}

object JwImportResultBus {

    /**
     * 「入队 + 发布」要是一个原子动作：`publish` 可能来自后台协程（如教材补抓的失败提示），
     * 而 `consume` 在主线程，分开做会出现「刚消费掉的消息又被写回去」。
     */
    private val lock = Any()
    private val queue = OutcomeQueue<JwImportOutcome>()
    private val _outcome = MutableStateFlow<JwImportOutcome?>(null)
    val outcome: StateFlow<JwImportOutcome?> = _outcome.asStateFlow()

    /**
     * 发一条消息。**前一条还没完成时排队**（见 [OutcomeQueue]），不再把它顶掉——
     * 「导入完成」与「教材未同步」是同一次导入的两条结果，两条都该看得到（2026-10-06）。
     */
    fun publish(
        text: String,
        tone: NoticeTone = NoticeTone.Success,
        duration: SnackbarDuration = SnackbarDuration.Short,
    ) = synchronized(lock) {
        _outcome.value = queue.push(
            JwImportOutcome(
                text = text,
                publishedAtMs = SystemClock.elapsedRealtime(),
                tone = tone,
                duration = duration,
            ),
        )
    }

    /** 认领当前这条：只有第一个消费者能成功，避免同一条在两个窗口各弹一次。 */
    fun claim(shown: JwImportOutcome): Boolean = synchronized(lock) { queue.claim(shown) }

    /** 当前这条展示结束（正常退场或组合被取消都算）：推进到下一条。 */
    fun finish(shown: JwImportOutcome) = synchronized(lock) {
        _outcome.value = queue.finish(shown)
    }
}

/**
 * 「一条在屏 + 后续排队」的一次性消息队列。
 *
 * 为什么需要它：[JwImportResultBus] 原本是单值 StateFlow，后一条 `publish` 直接覆盖前一条
 * 还没消费的消息。2026-10-06 给教材抓取补失败提示时正好踩上——「导入完成」的气泡还在屏上，
 * 教材那条就把它顶掉了，而失败完全可能是即时的（凭证已停用时 `ensureValid` 一个包都不发）。
 *
 * 抽成独立的泛型类是为了能在 JVM 单测里钉住顺序：bus 本身要 `SystemClock`，测不了。
 */
internal class OutcomeQueue<T> {

    private val lock = Any()
    private val pending = ArrayDeque<T>()
    private var current: T? = null
    private var currentClaimed = false

    /** 入队并返回**当前该在屏上**的那条：空闲时就是刚进来的这条，否则还是原来那条。 */
    fun push(value: T): T? = synchronized(lock) {
        if (current == null) {
            current = value
            currentClaimed = false
        } else {
            pending.addLast(value)
        }
        current
    }

    /**
     * 认领当前这条。同一时刻只允许一个消费者展示它：
     * 分屏双窗口 / 转场期间两个落点页同时在组合里时，后到的那位拿到 false 直接退出，
     * 等前者 [finish] 推进队列后再由 `outcome` 变化重新进入。
     */
    fun claim(shown: T): Boolean = synchronized(lock) {
        if (shown === current && !currentClaimed) {
            currentClaimed = true
            true
        } else {
            false
        }
    }

    /**
     * 当前这条展示结束并返回下一条（没有排队的就返回 null）。
     *
     * [shown] 必须确实是当前且由调用方认领过；未认领的旧值 / 旁路调用不推进队列，
     * 防止拿着旧值把还没上屏的下一条一起顶掉。
     */
    fun finish(shown: T): T? = synchronized(lock) {
        if (shown === current && currentClaimed) {
            current = pending.removeFirstOrNull()
            currentClaimed = false
        }
        current
    }
}

/**
 * 在「导入窗口 finish 之后可能落到的页面」里调一次：认领后展示，用页面下方那条气泡显示。
 *
 * 消费点三处：`MainActivity` 根层（覆盖三个 Tab）与 `JwAccountScreen` / `ExamSettingsScreen`
 * 两个独立窗口。各自记一遍「订阅 + 认领 + 判新鲜 + finally 完成」容易写岔，收成一个调用。
 *
 * 清通道的时机要紧：`consume` 若在 `showNotice` 之前把 flow 换掉，`LaunchedEffect(outcome)`
 * 下一帧重启会取消还挂在 `showNotice` 上的协程（M3：caller cancelled → snackbar removed）。
 * 2026-12-28 起改成 [OutcomeQueue.claim] + [OutcomeQueue.finish]：先认领当前这条，
 * 其他落点（切 Tab / 分屏）看到已认领就不再弹；展示结束或被取消都在 finally 里 finish，
 * 推进到下一条。过期消息也认领后立即 finish，不在后续组合里反复触发。
 *
 * **一条一条播的节奏不靠提示宿主**：[OutcomeQueue] 只在 `current` 被 [OutcomeQueue.finish] 后才换值，
 * 所以同一时刻只有一个 `showNotice` 在飞——「导入完成」与「教材未同步」两条都会轮到，
 * 不会被 [edu.jxslu.schedule.ui.common.showNotice] 的「新的顶掉旧的」吃掉（2026-10-08 核对）。
 */
@Composable
fun JwImportOutcomeEffect(snackbar: SnackbarHostState) {
    val outcome by JwImportResultBus.outcome.collectAsStateWithLifecycle()
    LaunchedEffect(outcome) {
        val pending = outcome ?: return@LaunchedEffect
        if (!JwImportResultBus.claim(pending)) return@LaunchedEffect
        try {
            if (pending.isFresh()) {
                snackbar.showNotice(
                    AppNoticeVisuals(pending.text, tone = pending.tone, duration = pending.duration),
                )
            }
        } finally {
            // 切 Tab / 离开页面会取消 showNotice；消息仍要算消费完，回来不能重弹。
            JwImportResultBus.finish(pending)
        }
    }
}

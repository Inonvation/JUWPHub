package edu.jxslu.schedule.ui.common

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 「用户主动下拉刷新」的进程级时刻（2026-12-12，刷新统一 R3）。
 *
 * 解决的是这条体验断链：今日页下拉刷新只刷了**今日页自己**的数据，侧栏那几张卡
 * （一卡通余额 / 寝室电费 / U净空闲 / 胖乖 / 趣智 / 问渠工时）各自挂 60 秒节流，
 * 用户刚下拉过、滑开侧栏看到的仍是节流窗口里的旧数，观感是「下拉没刷到这儿」。
 *
 * 为什么是「时刻」而不是「计数器」：侧栏是常驻组合但下拉发生时它是**收起的**
 * （下拉手势在今日页上，侧栏此时被卡片盖住），那一刻订阅者不该发请求。消费方拿
 * [at] 与自己的「上次取数时刻」比大小即可：
 *
 * ```
 * val manual = manualAt > myRefreshedAt   // 用户那次下拉比我这轮新 → 强制重拉
 * if (!manual && now - myRefreshedAt < TTL) return
 * ```
 *
 * 这样「下拉 → 稍后滑开侧栏」也能拿到下拉那一刻之后的数据，而不会在侧栏收起时
 * 白打一轮第三方接口。
 *
 * 进程内一份、无落盘：它表达的是「这次进程里用户手动要过新数据」，重启即失效。
 */
object ManualRefresh {

    private val _at = MutableStateFlow(0L)

    /** 最近一次下拉刷新的时刻；0 = 本进程还没有过。 */
    val at: StateFlow<Long> = _at.asStateFlow()

    /**
     * 今日页下拉回调里调用一次。同一毫秒内重复调用无副作用（值不变、不额外发射）。
     *
     * 用 [update] 而不是「读 [at] 再比大小后赋值」：后者是读-改-写两步，两个线程同时
     * 进来时，后写入的那个可能拿着更早的时间戳把时刻**往回拨**。实际调用点只有今日页
     * 的下拉回调（主线程），但单调性是这里的唯一契约（见 `ManualRefreshTest`），
     * 用一次 CAS 保住它不花任何代价。
     */
    fun request() {
        val now = System.currentTimeMillis()
        _at.update { current -> if (now > current) now else current }
    }
}

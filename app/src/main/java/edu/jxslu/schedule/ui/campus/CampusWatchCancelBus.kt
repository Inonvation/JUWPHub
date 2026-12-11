package edu.jxslu.schedule.ui.campus

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/**
 * 「停止等待一卡通到账」的进程内信号（2026-12-11）。
 *
 * 为什么要有它：等待态归 `RechargeHost` 里那份 `CampusCardViewModel` 管，而「充值」按钮的
 * 灰色锁在侧栏（`SideDrawer`）与一卡通设置页——那两处拿不到同一个 VM 实例。
 * 走一条单例流，发方只管发，`RechargeHost` 收到就 `cancelArrivalWatch()`。
 *
 * 口径与 `PayCodeResultBus` / `QiekjSignInNoticeBus` 一致：**取值即消费**，不缓存历史。
 */
object CampusWatchCancelBus {

    private val _requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    val requests: SharedFlow<Unit> = _requests

    fun requestStop() {
        _requests.tryEmit(Unit)
    }
}

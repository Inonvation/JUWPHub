package edu.jxslu.schedule.data.jw

import android.content.Context
import edu.jxslu.schedule.data.net.NetworkGuard

/**
 * 当前是否经由 VPN / 代理出网（失败提示用）。
 *
 * 根因（2026-09-18 真机复现）：学校对**直连出口与代理出口区别对待**——
 * 移动端开着第三方 VPN/代理时，统一认证 `eapp2:9443` 超时、SSO 落点返回 500；
 * 关闭后立刻恢复。`DESIGN.md` §7.6 记过脚本侧同一现象（代理导致
 * `LoginToXk` 404），当时的结论「App 端不受影响」已被真机推翻。
 *
 * 2026-12-12 起检测口径统一到 [NetworkGuard]：本对象只是失败提示侧的薄封装，
 * **不再自己读 `ConnectivityManager`**。返回值是「是否被闸门拦截（VPN 或代理）」——
 * `NetworkHint` 的文案本来就是「VPN/代理」，代理开着、VPN 没开时也要点名，
 * 只答 VPN 会把用户往「换一条网络」方向带。
 */
object JwVpnDetector {

    @Suppress("UNUSED_PARAMETER")
    fun isVpnActive(context: Context): Boolean = NetworkGuard.isBlockedThrottled()
}

package edu.jxslu.schedule.data.net

/**
 * 一次网络状态快照：把「怎么读系统状态」与「怎么判定」分开。
 *
 * 读系统状态（`ConnectivityManager` / `Settings.Global`）要 Android 环境，判定本身是纯函数，
 * 放这里才能用 JVM 单测钉住各种组合（VPN + 代理同时、分应用代理不含本应用、PAC、无网络）。
 */
data class NetworkSnapshot(
    /** 当前有没有默认网络；没有网络时既无 VPN 也无代理可谈。 */
    val hasActiveNetwork: Boolean,
    /** 本应用默认网络是否带 `TRANSPORT_VPN`。分应用代理不含本应用时为 false。 */
    val activeNetworkIsVpn: Boolean,
    /** 本应用默认网络是否挂了 HTTP/HTTPS/PAC 代理。 */
    val activeNetworkHasProxy: Boolean,
    /** `Settings.Global.HTTP_PROXY` 的原始值（未设置为 null）。 */
    val globalHttpProxy: String?,
) {
    /**
     * 命中即拦截；null = 放行。
     *
     * **没有默认网络时一律放行**：此时没有任何请求能发出去，拦下来只会让「飞行模式 +
     * 残留的全局代理设置」变成关不掉的弹窗（用户点「已关闭，重启」也恢复不了，
     * 因为 `Settings.Global` 里的代理项还在）。
     *
     * VPN 优先于代理：两者同时开着时日志与文案按 VPN 记，用户要关的是同一个东西。
     */
    val blockedReason: BlockReason?
        get() = when {
            !hasActiveNetwork -> null
            activeNetworkIsVpn -> BlockReason.Vpn
            activeNetworkHasProxy -> BlockReason.Proxy
            hasGlobalProxy -> BlockReason.Proxy
            else -> null
        }

    private val hasGlobalProxy: Boolean
        get() = !globalHttpProxy.isNullOrBlank() && globalHttpProxy != "null"
}

/**
 * 闸门最终状态：用户关闭检测（[enabled] = false）时无条件放行，优先于任何检测结果；
 * 开启时才按 [NetworkSnapshot.blockedReason] 判定。
 */
internal fun resolveGuardState(enabled: Boolean, snapshot: NetworkSnapshot): GuardState = when {
    !enabled -> GuardState.Disabled
    else -> snapshot.blockedReason?.let { GuardState.Blocked(it) } ?: GuardState.Clear
}

/** 允许业务请求通过：检测开启且无 VPN / 代理，或用户关闭了检测。`Unknown` 不算放行。 */
internal val GuardState.allowsTraffic: Boolean
    get() = this is GuardState.Clear || this is GuardState.Disabled

/** 拦截原因；只用于日志与排查，弹窗文案不区分。 */
enum class BlockReason { Vpn, Proxy }

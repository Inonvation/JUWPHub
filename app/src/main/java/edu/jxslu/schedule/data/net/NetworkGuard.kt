package edu.jxslu.schedule.data.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 全局网络闸门：VPN / 代理开启时拦住所有业务请求。
 *
 * 为什么是「闸门」而不是「失败提示」：学校对代理出口会超时或返回 500（DESIGN §7.6），
 * 快趣出行这类第三方接口开着代理直接不可用。此前只在失败路径用
 * [edu.jxslu.schedule.data.jw.JwVpnDetector] 点名，用户仍要等一次失败；现在改成前置拦截，
 * VPN 关掉之前一条业务请求都不发。
 *
 * 三层拦截（缺一不可）：
 * 1. 本类：状态源 + `NetworkCallback` + [awaitClear]；
 * 2. [AppHttp] 的 [VpnGuardInterceptor]：所有 OkHttp 派生 client 自动继承；
 * 3. `JuwRoot` 的 `VpnBlockHost`：blocked 时不组合业务树，WebView / 地图 / ViewModel 的
 *    初始化请求根本不会发生。
 *
 * **检测口径**（判定函数在 [NetworkSnapshot]，可 JVM 单测）：
 * - 只看**本应用的默认网络**是否 `TRANSPORT_VPN`。分应用代理不含本应用时默认网络仍是
 *   底层网络，流量本来就不走 VPN，不误伤；
 * - 默认网络的 `LinkProperties.proxyInfo` 非空（手动 / PAC）即拦；
 * - `Settings.Global.HTTP_PROXY` 非空即拦（`adb shell settings put global http_proxy`
 *   这类全局代理不一定落到 LinkProperties）。
 *
 * **已知漏报**：root 用户用 iptables 透明转发时不产生 VPN 网络、不改系统代理，检测不到。
 *
 * **用户开关**（DESIGN §4.52）：默认开启，可在设置里关闭。关闭后状态固定
 * [GuardState.Disabled]：不读系统网络、拦截器直接放行、[awaitClear] 立即返回、
 * `VpnBlockHost` 不展示弹窗；重新打开立即复检，VPN 若还开着马上回到 [GuardState.Blocked]。
 *
 * 生命周期：`JuwApplication.onCreate` 调 [install] 一次，进程内常驻。
 */
object NetworkGuard {

    private val _state = MutableStateFlow<GuardState>(GuardState.Unknown)
    val state: StateFlow<GuardState> = _state.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var scope: CoroutineScope? = null

    /** 请求前复检的节流时刻（`elapsedRealtime`，不受系统时间调整影响）。 */
    @Volatile
    private var lastCheckAt = 0L

    /** 检测开关，默认开；关闭时 [detect] 直接返回 [GuardState.Disabled]，不读系统网络。 */
    @Volatile
    private var enabled = true

    /**
     * 进程内只装一次。`Application.onCreate` 最前面调用，同步得出首帧要用的状态。
     *
     * @param scope 用来跑 [refreshNow] 的进程级作用域（传 `Graph.appScope`）。
     * @param enabled 用户持久化的检测开关初值；必须在任何网络请求前传入，否则关了开关的
     *   用户冷启动仍会被旧默认值拦一帧。
     */
    fun install(context: Context, scope: CoroutineScope, enabled: Boolean = true) {
        if (appContext != null) return
        val ctx = context.applicationContext
        appContext = ctx
        this.scope = scope
        this.enabled = enabled
        _state.value = detect(ctx)
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
            .onFailure { android.util.Log.w("NetworkGuard", "register callback failed", it) }
    }

    /**
     * 应用用户开关（启动初值由 [install] 带入；之后的偏好变化由 `JuwApplication` 观察并调用）。
     *
     * `@Synchronized` 与 [refreshSync] 同锁：否则关闭开关时并发的旧检测结果可能最后落盘，
     * 把 [GuardState.Disabled] 覆盖回 [GuardState.Blocked]。重新打开立即同步复检。
     */
    @Synchronized
    fun setEnabled(enabled: Boolean) {
        if (this.enabled == enabled) return
        this.enabled = enabled
        lastCheckAt = 0L
        val ctx = appContext
        _state.value = when {
            !enabled -> GuardState.Disabled
            ctx == null -> GuardState.Unknown
            else -> detect(ctx)
        }
    }

    fun isBlocked(): Boolean = enabled && _state.value is GuardState.Blocked

    /** 异步复检（`onResume` / 窗口首次组合用），不阻塞调用线程。 */
    fun refreshNow() {
        if (appContext == null) return
        // 关闭态也统一走 refreshSync：状态写入必须与 setEnabled 串行；否则重新打开开关时
        // 并发的 ON_RESUME 可能在锁外把刚算出的 Blocked 覆盖回 Disabled。
        scope?.launch { refreshSync() }
    }

    /**
     * 同步复检（`NetworkCallback` / 弹窗「已关闭，重启」用）。
     *
     * `@Synchronized`：并发调用时后完成的结果会覆盖先完成的，VPN 快速断开 / 重连时
     * `onLost`（Clear）与拦截器复检（Blocked）交错，旧结果可能最后落盘把状态写回 Clear。
     * 检测本身是 2–5ms 的 binder 查询，串行化的代价可接受。
     */
    @Synchronized
    fun refreshSync(): GuardState {
        val ctx = appContext
        if (!enabled) {
            _state.value = GuardState.Disabled
            return GuardState.Disabled
        }
        if (ctx == null) return _state.value
        val next = detect(ctx)
        _state.value = next
        return next
    }

    /**
     * 请求前复检：已 blocked 直接 true；否则每 [RECHECK_INTERVAL_MS] 最多同步查一次。
     *
     * 存在的理由：`NetworkCallback` 在 VPN 刚建立时可能晚几十到几百毫秒才回调，
     * 这期间发出的请求会漏过。节流是为了不把每次请求都变成一次 binder 查询。
     *
     * **时刻在检测之后才记**：先记的话，检测还在跑（2–5ms）时并发的第二个请求会看到
     * 「刚查过」直接放行，正好漏在 VPN 刚建立的那一下。
     */
    @Synchronized
    fun isBlockedThrottled(): Boolean {
        if (!enabled) return false
        if (isBlocked()) return true
        val now = SystemClock.elapsedRealtime()
        if (now - lastCheckAt < RECHECK_INTERVAL_MS) return false
        val blocked = refreshSync() is GuardState.Blocked
        lastCheckAt = SystemClock.elapsedRealtime()
        return blocked && enabled
    }

    /**
     * 挂起直到可放行（[GuardState.Clear]，或用户关闭检测的 [GuardState.Disabled]）。
     * 给启动链上的网络任务用：VPN 开着时停在这里，关掉后自动继续，不占线程，也不需要
     * 重新触发一次冷启动。
     */
    suspend fun awaitClear() {
        state.first { it.allowsTraffic }
    }

    /**
     * 检测异常按 clear 处理：异常说明「读不到」，不是「有 VPN」；返回 blocked 会让应用
     * 在个别 ROM 上直接不可用。已知漏报见类注释。
     */
    private fun detect(ctx: Context): GuardState {
        if (!enabled) return GuardState.Disabled
        return runCatching {
            resolveGuardState(enabled, snapshot(ctx))
        }.getOrElse {
            android.util.Log.w("NetworkGuard", "detect failed, treated as clear", it)
            GuardState.Clear
        }
    }

    private fun snapshot(ctx: Context): NetworkSnapshot {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
            ?: return NetworkSnapshot(false, false, false, null)
        val network = cm.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        val lp = network?.let { cm.getLinkProperties(it) }
        return NetworkSnapshot(
            hasActiveNetwork = network != null,
            activeNetworkIsVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true,
            activeNetworkHasProxy = lp?.let { hasProxy(it) } == true,
            globalHttpProxy = runCatching {
                Settings.Global.getString(ctx.contentResolver, Settings.Global.HTTP_PROXY)
            }.getOrNull(),
        )
    }

    /**
     * 默认网络是否挂了代理。
     *
     * `LinkProperties.getProxyInfo()` 在 API 30 被 `getHttpProxy()` 取代（compileSdk 36 的
     * android.jar 里已没有前者），所以 30+ 直接读新方法、26–29 反射读旧方法。
     * 反射只用于系统类，R8 不会动它；失败按「没有代理」处理。
     */
    private fun hasProxy(lp: LinkProperties): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            lp.httpProxy != null
        } else {
            runCatching {
                LinkProperties::class.java.getMethod("getProxyInfo").invoke(lp) != null
            }.getOrDefault(false)
        }

    /**
     * 默认网络变化即复检。回调跑在 binder 线程，[refreshSync] 里的查询是轻量 binder 调用，
     * 直接同步做——切到主线程反而会晚一帧，让首帧之后的那次请求漏过。
     */
    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshSync()
        }

        override fun onLost(network: Network) {
            refreshSync()
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            refreshSync()
        }

        override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) {
            refreshSync()
        }
    }

    /** 请求前复检的最小间隔：把 `NetworkCallback` 晚到的窗口压到 500ms 内。 */
    private const val RECHECK_INTERVAL_MS = 500L
}

/** 闸门状态。`Unknown` 只在 [NetworkGuard.install] 之前出现，此时按放行处理。 */
sealed interface GuardState {
    data object Unknown : GuardState
    /** 用户关闭了 VPN / 代理检测：不检测、不拦截，等待闸门的任务立即放行。 */
    data object Disabled : GuardState
    data object Clear : GuardState
    data class Blocked(val reason: BlockReason) : GuardState
}

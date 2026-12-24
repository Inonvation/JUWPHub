package edu.jxslu.schedule.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * VPN / 代理检测开关的纯逻辑回归（DESIGN §4.52）。
 *
 * 关闭开关必须压过任何检测结果；其他模块（启动等待、更新与公告补查、弹窗宿主）
 * 统一用 [allowsTraffic] 判断是否放行。
 */
class NetworkGuardPolicyTest {

    private val vpnSnapshot = NetworkSnapshot(
        hasActiveNetwork = true,
        activeNetworkIsVpn = true,
        activeNetworkHasProxy = false,
        globalHttpProxy = null,
    )

    private val proxySnapshot = NetworkSnapshot(
        hasActiveNetwork = true,
        activeNetworkIsVpn = false,
        activeNetworkHasProxy = true,
        globalHttpProxy = null,
    )

    private val clearSnapshot = NetworkSnapshot(
        hasActiveNetwork = true,
        activeNetworkIsVpn = false,
        activeNetworkHasProxy = false,
        globalHttpProxy = null,
    )

    @Test
    fun disabled_alwaysAllowsEvenWhenVpnOrProxyDetected() {
        assertEquals(GuardState.Disabled, resolveGuardState(enabled = false, snapshot = vpnSnapshot))
        assertEquals(GuardState.Disabled, resolveGuardState(enabled = false, snapshot = proxySnapshot))
        assertEquals(GuardState.Disabled, resolveGuardState(enabled = false, snapshot = clearSnapshot))
    }

    @Test
    fun enabled_keepsExistingDetectionResult() {
        assertEquals(GuardState.Blocked(BlockReason.Vpn), resolveGuardState(enabled = true, snapshot = vpnSnapshot))
        assertEquals(GuardState.Blocked(BlockReason.Proxy), resolveGuardState(enabled = true, snapshot = proxySnapshot))
        assertEquals(GuardState.Clear, resolveGuardState(enabled = true, snapshot = clearSnapshot))
    }

    @Test
    fun allowsTraffic_onlyForClearOrDisabled() {
        assertTrue(GuardState.Clear.allowsTraffic)
        assertTrue(GuardState.Disabled.allowsTraffic)
        assertFalse(GuardState.Unknown.allowsTraffic)
        assertFalse(GuardState.Blocked(BlockReason.Vpn).allowsTraffic)
    }
}

package edu.jxslu.schedule.data.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * VPN / 代理判定（[NetworkSnapshot.blockedReason]）的纯逻辑回归。
 *
 * 这里只钉「快照 → 拦不拦」；读系统状态的那半段在 `NetworkGuard`，真机验证。
 */
class NetworkSnapshotTest {

    @Test
    fun noActiveNetwork_isClear() {
        val snap = NetworkSnapshot(
            hasActiveNetwork = false,
            activeNetworkIsVpn = false,
            activeNetworkHasProxy = false,
            globalHttpProxy = null,
        )
        assertNull(snap.blockedReason)
    }

    @Test
    fun vpnNetwork_isBlockedAsVpn() {
        val snap = NetworkSnapshot(
            hasActiveNetwork = true,
            activeNetworkIsVpn = true,
            activeNetworkHasProxy = false,
            globalHttpProxy = null,
        )
        assertEquals(BlockReason.Vpn, snap.blockedReason)
    }

    @Test
    fun linkPropertiesProxy_isBlockedAsProxy() {
        val snap = NetworkSnapshot(
            hasActiveNetwork = true,
            activeNetworkIsVpn = false,
            activeNetworkHasProxy = true,
            globalHttpProxy = null,
        )
        assertEquals(BlockReason.Proxy, snap.blockedReason)
    }

    @Test
    fun vpnAndProxy_vpnWins() {
        val snap = NetworkSnapshot(
            hasActiveNetwork = true,
            activeNetworkIsVpn = true,
            activeNetworkHasProxy = true,
            globalHttpProxy = "127.0.0.1:7890",
        )
        assertEquals(BlockReason.Vpn, snap.blockedReason)
    }

    @Test
    fun globalHttpProxy_isBlockedAsProxy() {
        val snap = NetworkSnapshot(
            hasActiveNetwork = true,
            activeNetworkIsVpn = false,
            activeNetworkHasProxy = false,
            globalHttpProxy = "127.0.0.1:7890",
        )
        assertEquals(BlockReason.Proxy, snap.blockedReason)
    }

    @Test
    fun blankGlobalProxy_isClear() {
        val snap = NetworkSnapshot(
            hasActiveNetwork = true,
            activeNetworkIsVpn = false,
            activeNetworkHasProxy = false,
            globalHttpProxy = "  ",
        )
        assertNull(snap.blockedReason)
    }

    @Test
    fun literalNullGlobalProxy_isClear() {
        // 个别 ROM 把「未设置」写成字符串 "null"，别当成代理地址
        val snap = NetworkSnapshot(
            hasActiveNetwork = true,
            activeNetworkIsVpn = false,
            activeNetworkHasProxy = false,
            globalHttpProxy = "null",
        )
        assertNull(snap.blockedReason)
    }

    @Test
    fun perAppVpnNotIncludingThisApp_isClear() {
        // 分应用代理不含本应用：默认网络仍是底层网络，流量本来就不走 VPN
        val snap = NetworkSnapshot(
            hasActiveNetwork = true,
            activeNetworkIsVpn = false,
            activeNetworkHasProxy = false,
            globalHttpProxy = null,
        )
        assertNull(snap.blockedReason)
    }

    @Test
    fun noNetworkWithGlobalProxy_isClear() {
        // 飞行模式 + 残留全局代理：没有请求能发出去，拦下来会变成关不掉的弹窗
        val snap = NetworkSnapshot(
            hasActiveNetwork = false,
            activeNetworkIsVpn = false,
            activeNetworkHasProxy = false,
            globalHttpProxy = "127.0.0.1:7890",
        )
        assertNull(snap.blockedReason)
    }

    @Test
    fun noNetworkWithVpnFlag_isClear() {
        // 不一致输入（activeNetwork 为 null 却说它是 VPN）按没有网络处理
        val snap = NetworkSnapshot(
            hasActiveNetwork = false,
            activeNetworkIsVpn = true,
            activeNetworkHasProxy = true,
            globalHttpProxy = null,
        )
        assertNull(snap.blockedReason)
    }

    @Test
    fun zeroAddressGlobalProxy_isBlocked() {
        // 非空即拦：连 0.0.0.0:0 这种明显无效的配置也算「用户设了代理」
        val snap = NetworkSnapshot(
            hasActiveNetwork = true,
            activeNetworkIsVpn = false,
            activeNetworkHasProxy = false,
            globalHttpProxy = "0.0.0.0:0",
        )
        assertEquals(BlockReason.Proxy, snap.blockedReason)
    }
}

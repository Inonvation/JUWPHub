package edu.jxslu.schedule.ui.life

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收银台窗口的「什么时候算付完了」判据（2026-12-14）。
 *
 * 付完款收银台把页面送回商户域（`charge.juwp.edu.cn`），落点**不稳定**——实测一次是
 * `http://charge.juwp.edu.cn/#/payResult`（明文 http，80 端口不通），一次是
 * `https://charge.juwp.edu.cn/` 自己跳 `#/home`。所以判据只认「主机是不是商户域」，
 * 判到就停网页、转 App 自己的结果面板（`PowerPayResultPanel`）。
 *
 * 判宽（把收银台 / 银行页面也当商户域）会把用户从支付页里踢出去；判窄（认不出）会让窗口
 * 卡在一个空白商户页上——两头都钉住。
 */
class PowerCashierUrlTest {

    @Test
    fun merchantPagesCountAsFinished() {
        assertTrue(isMerchantReturn("https://charge.juwp.edu.cn/?#/payResult?orderid=1797000000000000"))
        assertTrue(isMerchantReturn("http://charge.juwp.edu.cn/#/payResult"))
        assertTrue(isMerchantReturn("https://charge.juwp.edu.cn/"))
        assertTrue(isMerchantReturn("https://charge.juwp.edu.cn/?#/home"))
        assertTrue(isMerchantReturn("https://charge.juwp.edu.cn/blade-pay/pay/cquGopayresult"))
        // 带 token 的深链形态（?appsourse=…&token=…）同样在商户域里
        assertTrue(isMerchantReturn("https://charge.juwp.edu.cn/?appsourse=ydfwpt&token=TOKEN#/pays?id=181"))
        // 带端口 / 大写主机名
        assertTrue(isMerchantReturn("https://charge.juwp.edu.cn:443/?#/payResult"))
        assertTrue(isMerchantReturn("HTTPS://CHARGE.JUWP.EDU.CN/?#/payResult"))
    }

    @Test
    fun cashierAndBankPagesAreNotMerchant() {
        assertFalse(isMerchantReturn("https://yktpay.juwp.edu.cn/cashier-mobile/cashier?ticket=x&embed=1"))
        assertFalse(isMerchantReturn("https://mobile.abchina.com/mpaynew/mpay/index?TOKEN=x"))
        assertFalse(isMerchantReturn("https://www.abchina.com/luascript/mobilePayLua/%7B%22return%22%7D"))
    }

    @Test
    fun lookalikeHostsAndGarbageAreRejected() {
        // 后缀伪造：`charge.juwp.edu.cn.evil.cn` 不是商户
        assertFalse(isMerchantReturn("https://charge.juwp.edu.cn.evil.cn/?#/payResult"))
        // 前缀伪造
        assertFalse(isMerchantReturn("https://evil-charge.juwp.edu.cn.attacker.cn/"))
        assertFalse(isMerchantReturn(""))
        assertFalse(isMerchantReturn("javascript:alert(1)"))
        assertFalse(isMerchantReturn("about:blank"))
    }
}

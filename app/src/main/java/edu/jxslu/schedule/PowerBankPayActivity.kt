package edu.jxslu.schedule

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import edu.jxslu.schedule.ui.common.LaunchGate
import edu.jxslu.schedule.ui.life.PowerBankPayScreen

/**
 * 支付收银台独立窗口（DESIGN §4.24「聚合收银台」）。
 *
 * 与 [JwImportActivity] / 学工表单同一个形态：**窗口里有第三方网页表单**，所以
 * 独立窗口 + 锁竖屏 + `adjustResize`（键盘起来时表单要能被顶出来，收银台的
 * 卡号 / 验证码 / 密码字段全靠它）。URL 走 extra——链接是一次性会话，不落盘、
 * 不进日志、也没有全局状态可查（进程被杀就是重下单，见 [LifeViewModel] 那头）。
 *
 * **付完款由本窗口自己给结果**（2026-12-14 用户要求「看完结果再退出」）：一回到商户域就停
 * 网页、画 App 自己的结果面板（金额 / 订单号 / 支付成功，取自平台订单接口），点「完成」才
 * 关窗。**别再让它加载商户那个「支付结果」页**——实测三轮都不成立（明文 http、缺登录态、
 * 登录后又被 H5 跳回首页），口径与原因见 [PowerBankPayScreen] 的 KDoc。
 * 关窗后「查单确认到账」由电费充值弹层的等待步接管（`rememberResumeTick` 回到前台即查一次）。
 */
class PowerBankPayActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        if (url.isBlank()) {
            finish()
            return
        }
        enableEdgeToEdge()
        // 预测性返回（DESIGN §3.1）：34+ 由本窗口声明过渡，系统才会把手势进度交给它
        enablePredictiveBackTransitions()
        setContent {
            JuwRoot {
                PowerBankPayScreen(
                    url = url,
                    orderId = intent.getStringExtra(EXTRA_ORDER_ID),
                    amountYuan = intent.getStringExtra(EXTRA_AMOUNT),
                    onFinished = { finish() },
                    onClose = { finish() },
                )
            }
        }
    }

    override fun finish() {
        super.finish()
        applySubpageCloseTransition(this)
    }

    companion object {
        private const val EXTRA_URL = "url"

        /** 下单成功的订单号与本次金额：结果面板查单 / 展示用。 */
        private const val EXTRA_ORDER_ID = "order_id"
        private const val EXTRA_AMOUNT = "amount_yuan"

        /**
         * 打开收银台。[url] 由 `PowerRepository.bankCashier` 现取（一次性会话）。
         *
         * 防连点（2026-11-06）：**不收 url 做 key**——url 是一次性会话，每次调用都不同，
         * 带进 key 等于永远放行，双击会开出两个收银台窗口、下两笔单。这里按「收银台」
         * 这一个目标分槽：500ms 内只开一个。
         */
        fun start(context: Context, url: String, orderId: String? = null, amountYuan: String? = null) {
            if (!LaunchGate.allow("power_bank_pay")) return
            val intent = Intent(context, PowerBankPayActivity::class.java)
                .putExtra(EXTRA_URL, url)
                .putExtra(EXTRA_ORDER_ID, orderId)
                .putExtra(EXTRA_AMOUNT, amountYuan)
            context.startActivity(intent)
            applySubpageOpenTransition(context)
        }
    }
}

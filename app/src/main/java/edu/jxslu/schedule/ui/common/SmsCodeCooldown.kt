package edu.jxslu.schedule.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import edu.jxslu.schedule.domain.SmsCodeCooldown
import kotlinx.coroutines.delay

/**
 * 「发送验证码」按钮的冷却剩余秒数：`0` = 可点，`>0` = 置灰并显示剩余秒。
 *
 * 只有这一块按秒重组，不带整页；到点即停，不空转。窗口按 [sentAtMillis] 的绝对时刻重算，
 * 循环又只在 RESUMED 期间跑（2026-10-02 收口的页面定时器口径，见 `ResumedTicker.kt`），
 * 所以退后台再回来第一拍就是真值，不会接着旧数字往下数。
 *
 * 调用方拿它同时决定两件事：按钮 `enabled = 剩余 == 0`、文案 `重发 Ns`——两者同源，
 * 不会出现「灰着却写着发送验证码」这种自相矛盾的界面。
 */
@Composable
fun rememberSmsCodeCooldownSeconds(sentAtMillis: Long): Int {
    val owner = LocalLifecycleOwner.current
    return produceState(
        initialValue = SmsCodeCooldown.remainingSeconds(sentAtMillis, System.currentTimeMillis()),
        sentAtMillis,
        owner,
    ) {
        if (value == 0) return@produceState
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = SmsCodeCooldown.remainingSeconds(sentAtMillis, System.currentTimeMillis())
                if (value == 0) break
                delay(1_000L)
            }
        }
    }.value
}

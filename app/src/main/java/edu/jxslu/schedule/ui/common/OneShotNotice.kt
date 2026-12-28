package edu.jxslu.schedule.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch

/**
 * 一次性提示（toast / Snackbar）的安全消费口（2026-12-28）。
 *
 * 典型错误写法是 `LaunchedEffect(message) { showNotice(message); consume() }`：
 * `showNotice` 要挂到提示退场才返回，期间切 Tab / 离开页面会取消 `LaunchedEffect`，
 * 消费那行永远走不到；消息仍留在 StateFlow 里，下次重新组合时再弹一遍。
 *
 * 这里改成**先消费、再在 composition scope 里展示**：
 * - 消费触发的重组/切页取消的是 `LaunchedEffect`，不会取消已经另起协程的提示；
 * - 页面真的离开组合时，提示随 scope 一起消失，但消息已经消费，回来不会重弹；
 * - 带「撤销 / 查看」的提示把动作处理放在 [show] 里，仍能拿到 `SnackbarResult`。
 *
 * 只适用于单条状态消息；带排队语义的 [edu.jxslu.schedule.ui.jwvw.JwImportResultBus]
 * 不能直接套（提前消费会立刻顶掉前一条），那边走认领 / 完成队列。
 */
@Composable
fun <T : Any> OneShotNoticeEffect(
    notice: T?,
    onConsumed: () -> Unit,
    show: suspend (T) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val consume = rememberUpdatedState(onConsumed)
    val display = rememberUpdatedState(show)
    LaunchedEffect(notice) {
        val current = notice ?: return@LaunchedEffect
        consume.value()
        scope.launch { display.value(current) }
    }
}

package edu.jxslu.schedule.ui.common

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioSheetState
import io.github.neoruaa.glasmio.ui.rememberGlasmioSheetState

/**
 * 底部弹层的状态包装：默认主题持 M3 [SheetState]，苹果风持 Glasmio [GlasmioSheetState]。
 *
 * 两套状态没有公共接口——`ModalBottomSheet` 只收 M3 `SheetState`，`GlasmioBottomSheet`
 * 只收 `GlasmioSheetState`——而调用方只用「`skipPartiallyExpanded` + `hide()`」两件事，
 * 所以用一层薄包装把主题分支收在 [rememberAppSheetState] 里，调用点不必按主题分叉。
 * 苹果风一律按内容贴合（忽略调用方的 `skipPartiallyExpanded`，见 [rememberAppSheetState]）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Stable
class AppSheetState internal constructor(
    internal val m3: SheetState?,
    internal val glasmio: GlasmioSheetState?,
    /** M3 的 `SheetState.skipPartiallyExpanded` 是 internal，只能在这里由构造方记一份。 */
    val skipPartiallyExpanded: Boolean,
) {
    /**
     * 苹果风下「关弹层再执行 after」的待办：Glasmio 的退场回调统一走 `onDismissRequest`，
     * 由 [AppModalBottomSheet] 在弹层完全隐藏后取走执行（见 [rememberSheetDismisser]）。
     * 默认主题不走这里。
     */
    internal var afterDismiss: (() -> Unit)? = null

    suspend fun hide() {
        m3?.hide() ?: glasmio?.hide()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberAppSheetState(skipPartiallyExpanded: Boolean = false): AppSheetState {
    return if (LocalAppleStyle.current) {
        // 苹果风（2026-12-29 用户反馈「弹窗过高」）：Glasmio 的 Medium 档是固定半屏高，短内容
        // （校园卡 / 电费详情、账单详情、充值项目选择）下面会空出一大片。统一按内容贴合
        // （skipPartiallyExpanded = true + fitContent）：内容多高就多高，长内容封顶全屏后在内部滚动。
        // 调用方的 skipPartiallyExpanded 只在默认主题（M3）生效。
        val glasmio = rememberGlasmioSheetState(skipPartiallyExpanded = true)
        remember(glasmio) {
            AppSheetState(m3 = null, glasmio = glasmio, skipPartiallyExpanded = true)
        }
    } else {
        val m3 = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded)
        remember(m3, skipPartiallyExpanded) {
            AppSheetState(m3 = m3, glasmio = null, skipPartiallyExpanded = skipPartiallyExpanded)
        }
    }
}

/**
 * 全 App 底部弹层的唯一入口。
 *
 * 默认主题：原样转调 M3 `ModalBottomSheet`，外观与行为逐行不变。
 *
 * 苹果风：换成 Glasmio 的玻璃 sheet（自绘把手，不再传 shape / containerColor / dragHandle）。
 * - `fitContent = skipPartiallyExpanded`：钉死全高锚点的短面板按内容高度贴合才是玻璃
 *   （IosSheets.kt 的 `contentSized`）；不钉死时静止在 Medium 档也是玻璃，上划到 Large 才变
 *   不透明（IosOverlays.kt 的 `opaqueSheet`）。
 * - `title` 只是无障碍 `paneTitle`（IosSheets.kt 的 semantics），不显示在界面上。
 * - Glasmio 在弹层完全隐藏（退场动画跑完）后才回调 `onDismissRequest`，所以调用方的
 *   `onDismiss` 与 [rememberSheetDismisser] 挂的 `after` 都在这里统一落。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: AppSheetState = rememberAppSheetState(),
    title: String = "弹层",
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!LocalAppleStyle.current) {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            sheetState = sheetState.m3!!,
            content = content,
        )
        return
    }
    GlasmioBottomSheet(
        onDismissRequest = {
            onDismissRequest()
            sheetState.afterDismiss?.let { after ->
                sheetState.afterDismiss = null
                after()
            }
        },
        modifier = modifier,
        sheetState = sheetState.glasmio!!,
        backdrop = LocalBlurBackdrop.current,
        fitContent = sheetState.skipPartiallyExpanded,
        title = title,
        content = content,
    )
}

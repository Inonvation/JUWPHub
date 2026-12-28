package edu.jxslu.schedule.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import io.github.neoruaa.glasmio.glass.LocalBlurBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog

/**
 * 全 App 弹窗的外壳入口：默认主题原样转调 M3 AlertDialog。
 *
 * 苹果风改用 Glasmio 的 iOS 弹窗材质（34dp 连续圆角玻璃 + backdrop 模糊 + iOS 标题字重），
 * 标题、正文与按钮仍由调用方决定（直接调用方给的是 composable 槽位，公共
 * [AppConfirmDialog] / [AppInfoDialog] 用 Glasmio 的 iOS 胶囊按钮）。
 * `properties` 原样透传给 Glasmio（返回键 / 点外部 / securePolicy 等行为不变）。
 */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
    properties: DialogProperties = DialogProperties(),
) {
    if (!LocalAppleStyle.current) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            icon = icon,
            title = title,
            text = text,
            shape = shape,
            containerColor = containerColor,
            iconContentColor = iconContentColor,
            titleContentColor = titleContentColor,
            textContentColor = textContentColor,
            tonalElevation = tonalElevation,
            properties = properties,
        )
        return
    }
    AppleSlotAlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = text,
        properties = properties,
    )
}

/**
 * 苹果风 slot 风格弹窗：外壳与 [AppConfirmDialog] 苹果分支同一份 Glasmio iOS 弹窗材质，
 * 标题 / 正文 / 按钮仍是调用方给的 composable。
 *
 * - 标题走 `titleContent`：AlertSurface 会套 `IosTypography.headline` 与玻璃上的自适应字色，
 *   调用方的 `Text(title)` 不写 style 就继承 iOS 标题；图标沿用苹果风的 tint。
 * - 按钮放在内容末尾的等宽两栏里居中（取消左、确认右），与 iOS 弹窗的并排布局一致；
 *   按钮本身（AppTextButton / AppleButton 等）仍是调用方那一枚。
 * - 正文不加滚动兜底：直接调用方各自决定了正文形态（长声明自带 heightIn + verticalScroll，
 *   含输入框的弹窗不能被滚动容器包住）。
 */
@Composable
private fun AppleSlotAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier,
    dismissButton: @Composable (() -> Unit)?,
    icon: @Composable (() -> Unit)?,
    title: @Composable (() -> Unit)?,
    text: @Composable (() -> Unit)?,
    properties: DialogProperties,
) {
    val colors = LocalAppleColors.current
    GlasmioAlertDialog(
        onDismissRequest = onDismissRequest,
        // 标题不用字符串槽：调用方给的是 composable，走 titleContent。
        title = "",
        modifier = modifier,
        // AppleTheme 的 LocalBlurBackdrop 是「画布底 + 本窗口页面内容」的共享捕获：
        // 弹窗玻璃采样到真实页面，背后是被模糊的页面而不是平涂底色。
        backdrop = LocalBlurBackdrop.current,
        properties = properties,
        buttons = emptyList(),
        titleContent = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (icon != null) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CompositionLocalProvider(LocalContentColor provides colors.tint) { icon() }
                    }
                }
                if (title != null) title()
            }
        },
        content = {
            if (text != null) text()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (text != null) 20.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (dismissButton != null) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { dismissButton() }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { confirmButton() }
            }
            // 窗口级淡出兜底：Glasmio 自带的退场动画只在 visible=false 时播，宿主都是
            // if (show) 直接移除组合、等不到它；DialogWindowFade 必须挂在弹窗窗口自己的组合里，
            // 放在内容之后注册才能晚于 Glasmio 的 setWindowAnimations(0) 生效（退出时窗口淡出）。
            DialogWindowFadeEffect()
        },
    )
}

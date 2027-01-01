package edu.jxslu.schedule.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.AppleMotion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle

/**
 * 自建 `clickable` 的涟漪口径：苹果风不给 Material 涟漪（按压反馈由 [appPressable] 的底色或
 * 调用方自己的缩放动画承担），默认主题原样返回 [LocalIndication.current]。
 *
 * 只给必须自己建 `clickable(interactionSource = …)` 的少数位置用（如侧栏按压缩放按钮）。
 */
@Composable
fun appIndication(): Indication? = if (LocalAppleStyle.current) null else LocalIndication.current

/**
 * 卡片 / 设置行 / 自定义按钮的统一点击入口。
 *
 * 默认主题保留原来的 Material clickable/combinedClickable 与涟漪；
 * 苹果风改为“当帧底色覆盖 + 触感”，关闭涟漪（iOS 的列表与按钮没有 Material ripple）。
 * 调用方若只需要打开页面，不应自己在组件外再包 clickable。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.appPressable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    /**
     * 调用方已持有按压交互源（例如按钮还要据此做按压缩放）时传入，组件复用同一个；
     * 不传则内部自建。默认主题分支不使用它。
     */
    interactionSource: MutableInteractionSource? = null,
    onClick: () -> Unit,
): Modifier {
    val haptics = rememberAppHaptics()
    if (!LocalAppleStyle.current) {
        return if (onLongClick == null) {
            this.clickable(
                enabled = enabled,
                onClickLabel = onClickLabel,
                onClick = {
                    haptics.tap()
                    onClick()
                },
            )
        } else {
            this.combinedClickable(
                enabled = enabled,
                onClickLabel = onClickLabel,
                // 长按的触感由下面的 onLongClick 自己发；combinedClickable 默认还会
                // 用系统 LongPress 语义再震一次，同一次长按会震两下
                hapticFeedbackEnabled = false,
                onLongClick = {
                    haptics.tap()
                    onLongClick()
                },
                onClick = {
                    haptics.tap()
                    onClick()
                },
            )
        }
    }

    val source = remember(interactionSource) { interactionSource ?: MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val colors = LocalAppleColors.current
    val overlay by animateColorAsState(
        targetValue = if (pressed && enabled) colors.pressedOverlay else Color.Transparent,
        animationSpec = tween(
            durationMillis = if (pressed) AppleMotion.PressInMillis else AppleMotion.PressOutMillis,
            // 按下当帧跟手（standard），抬手用减速曲线收掉高亮，与 AppleButton 同一口径。
            easing = if (pressed) Motion.standard else Motion.decelerate,
        ),
        label = "applePressOverlay",
    )
    val interaction = if (onLongClick == null) {
        Modifier.clickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            onClickLabel = onClickLabel,
            onClick = {
                haptics.tap()
                onClick()
            },
        )
    } else {
        Modifier.combinedClickable(
            interactionSource = source,
            indication = null,
            enabled = enabled,
            onClickLabel = onClickLabel,
            onLongClickLabel = null,
            hapticFeedbackEnabled = false,
            onLongClick = {
                haptics.tap()
                onLongClick()
            },
            onDoubleClick = null,
            onClick = {
                haptics.tap()
                onClick()
            },
        )
    }
    return this
        .drawBehind { drawRect(overlay) }
        .then(interaction)
}

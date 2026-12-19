package edu.jxslu.schedule.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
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

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val colors = LocalAppleColors.current
    val overlay by animateColorAsState(
        targetValue = if (pressed && enabled) colors.pressedOverlay else Color.Transparent,
        animationSpec = tween(
            durationMillis = if (pressed) AppleMotion.PressInMillis else AppleMotion.PressOutMillis,
            easing = Motion.standard,
        ),
        label = "applePressOverlay",
    )
    val interaction = if (onLongClick == null) {
        Modifier.clickable(
            interactionSource = interactionSource,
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
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClickLabel = onClickLabel,
            onLongClickLabel = null,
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

package edu.jxslu.schedule.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.AppleMotion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors

enum class AppleButtonVariant { Primary, Secondary, Tertiary }

/**
 * 苹果风按钮：胶囊、16sp SemiBold，主操作实心 tint，次操作 12% 淡底，
 * 文本操作只染字。按压用底色覆盖 + 触感，不播 Material 涟漪；不接 backdrop。
 * 每组只放一个 Primary；破坏性动作用 [danger] 红字/红底，不让主按钮误伤数据。
 */
@Composable
internal fun AppleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: AppleButtonVariant = AppleButtonVariant.Primary,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    val colors = LocalAppleColors.current
    val haptics = rememberAppHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val accent = if (danger) colors.destructive else colors.tint
    val container = when (variant) {
        AppleButtonVariant.Primary -> accent
        AppleButtonVariant.Secondary -> accent.copy(alpha = 0.12f)
        AppleButtonVariant.Tertiary -> Color.Transparent
    }
    val contentColor = when (variant) {
        AppleButtonVariant.Primary -> Color.White
        AppleButtonVariant.Secondary, AppleButtonVariant.Tertiary -> accent
    }
    val overlay by animateColorAsState(
        targetValue = if (pressed && enabled) colors.pressedOverlay else Color.Transparent,
        animationSpec = tween(
            durationMillis = if (pressed) AppleMotion.PressInMillis else AppleMotion.PressOutMillis,
            easing = if (pressed) Motion.standard else Motion.decelerate,
        ),
        label = "appleButtonPress",
    )
    // 按压缩放：iOS 26 交互式控件点击时轻微缩放并回弹；缩放层放在最外层，底色与文字一起缩。
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) AppleMotion.PressScaleButton else 1f,
        animationSpec = spring(
            dampingRatio = AppleMotion.PressSpringDampingRatio,
            stiffness = AppleMotion.PressSpringStiffness,
        ),
        label = "appleButtonScale",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (enabled) 1f else 0.45f)
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(container, CircleShape)
            .background(overlay, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    haptics.tap()
                    onClick()
                },
            )
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

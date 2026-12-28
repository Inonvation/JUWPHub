package edu.jxslu.schedule.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SliderState
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.apple.AppleMotion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle

/**
 * 苹果风滑块：4dp 圆角轨道 + 28dp 白拇指，按下轻放大。
 * 交互、步进、无障碍语义仍交给 M3 Slider，只替换 thumb / track 的绘制。
 * 默认主题原样转调 M3，不改变现有页面。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
) {
    if (!LocalAppleStyle.current) {
        Slider(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            enabled = enabled,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
        )
        return
    }
    val colors = LocalAppleColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val thumbScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = AppleMotion.ToggleDampingRatio,
            stiffness = AppleMotion.ToggleStiffness,
        ),
        label = "appleSliderThumbScale",
    )
    val sliderState = rememberSliderState(
        value = value,
        steps = steps,
        trackRange = valueRange,
    )
    LaunchedEffect(value) {
        if (sliderState.value != value) sliderState.value = value
    }
    Slider(
        state = sliderState,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        interactionSource = interactionSource,
        thumb = {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .graphicsLayer {
                        scaleX = thumbScale
                        scaleY = thumbScale
                    }
                    .shadow(elevation = 2.dp, shape = CircleShape, clip = false)
                    .background(Color.White, CircleShape),
            )
        },
        track = { state ->
            val range = state.trackRange
            val fraction = if (range.endInclusive > range.start) {
                ((state.value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
            } else {
                0f
            }
            AppleSliderTrack(
                fraction = fraction,
                activeColor = colors.tint,
                inactiveColor = colors.fillPrimary,
                enabled = enabled,
            )
        },
    )
}

@Composable
private fun AppleSliderTrack(
    fraction: Float,
    activeColor: Color,
    inactiveColor: Color,
    enabled: Boolean,
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp),
    ) {
        val inset = 14.dp.toPx().coerceAtMost(size.width / 2f)
        val start = inset
        val end = size.width - inset
        val trackWidth = (end - start).coerceAtLeast(0f)
        val trackHeight = 4.dp.toPx()
        val top = (size.height - trackHeight) / 2f
        val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
        val alpha = if (enabled) 1f else 0.4f
        drawRoundRect(
            color = inactiveColor.copy(alpha = inactiveColor.alpha * alpha),
            topLeft = Offset(start, top),
            size = Size(trackWidth, trackHeight),
            cornerRadius = radius,
        )
        drawRoundRect(
            color = activeColor.copy(alpha = alpha),
            topLeft = Offset(start, top),
            size = Size(trackWidth * fraction.coerceIn(0f, 1f), trackHeight),
            cornerRadius = radius,
        )
    }
}

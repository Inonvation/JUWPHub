package edu.jxslu.schedule.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.AppleMotion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.appleSwitchDragFraction

/**
 * 全 App 开关统一入口。
 *
 * 默认主题保持 Material3 `Switch` 原样；苹果风下是自绘 iOS 式胶囊开关（2026-12-25 液态玻璃拇指）：
 * 60×30dp 轨道、26dp 拇指（按住延展到 30dp）、开启系统绿/关闭灰填充；
 * - 拇指用 Kyant backdrop `drawBackdrop` 采样轨道捕获层（同上游 `LiquidToggle` 思路）：
 *   静置表面纯白，按下时表面淡出、`lens` 折射轨道色并叠内阴影与高光——即 iOS 26 的玻璃拇指；
 * - 支持按住拇指左右拖动跟手（行程 26dp），松手高速甩动优先、否则行程过半吸附到对侧；
 * - 触控区 60×48dp。**触感由本组件在值真正变化时统一触发**（`haptics.toggle()`），
 *   调用方（`SettingSwitchRow` 等）不要再自己震一次。不接页面 backdrop：一个设置页几十个开关，
 *   不能每个都录整页；这里只录轨道自己（一个 60×30dp 的纯色胶囊）。
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    dimWhenDisabled: Boolean = true,
) {
    val haptics = rememberAppHaptics()
    if (!LocalAppleStyle.current) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange?.let { change ->
                { value ->
                    haptics.toggle()
                    change(value)
                }
            },
            modifier = modifier,
            enabled = enabled,
        )
        return
    }
    AppleSwitch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        dimWhenDisabled = dimWhenDisabled,
    )
}

@Composable
private fun AppleSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    dimWhenDisabled: Boolean = true,
) {
    val colors = LocalAppleColors.current
    val haptics = rememberAppHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val interactive = enabled && onCheckedChange != null
    val latestChecked by rememberUpdatedState(checked)
    val latestOnChange by rememberUpdatedState(onCheckedChange)

    // 拖动中由 dragFraction 直接驱动拇指；静止/点击/程序改写时由 Animatable 弹簧吸附。
    val fraction = remember { Animatable(if (checked) 1f else 0f) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }
    LaunchedEffect(checked) {
        if (!dragging) {
            fraction.animateTo(
                targetValue = if (checked) 1f else 0f,
                animationSpec = spring(
                    dampingRatio = AppleMotion.ToggleDampingRatio,
                    stiffness = AppleMotion.ToggleStiffness,
                ),
            )
        }
    }

    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.switchOn else colors.fillPrimary,
        animationSpec = tween(durationMillis = AppleMotion.PressOutMillis, easing = Motion.standard),
        label = "appleSwitchTrack",
    )
    val active = (pressed || dragging) && interactive
    // 玻璃按压进度：静置 0（表面纯白），按住/拖动 1（表面淡出、透镜折射轨道色）。
    val pressProgress = remember { Animatable(0f) }
    LaunchedEffect(active) {
        pressProgress.animateTo(
            targetValue = if (active) 1f else 0f,
            animationSpec = spring(
                dampingRatio = AppleMotion.ToggleDampingRatio,
                stiffness = AppleMotion.ToggleStiffness,
            ),
        )
    }
    val thumbWidth by animateDpAsState(
        targetValue = if (active) 30.dp else 26.dp,
        animationSpec = spring(
            dampingRatio = AppleMotion.ToggleDampingRatio,
            stiffness = AppleMotion.ToggleStiffness,
        ),
        label = "appleSwitchThumbWidth",
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (active) 1.06f else 1f,
        animationSpec = spring(
            dampingRatio = AppleMotion.ToggleDampingRatio,
            stiffness = AppleMotion.ToggleStiffness,
        ),
        label = "appleSwitchThumbScale",
    )
    val shownFraction = (if (dragging) dragFraction else fraction.value).coerceIn(0f, 1f)
    val thumbX = 2.dp + (60.dp - 4.dp - thumbWidth) * shownFraction
    val capsule = RoundedCornerShape(percent = 50)
    // 轨道自捕获：拇指作为兄弟节点采样它（不能把拇指放进捕获层子树，否则自采样递归）。
    val trackBackdrop = rememberLayerBackdrop()

    val density = LocalDensity.current
    val travelPx = with(density) { AppleMotion.SwitchPressedTravelDp.dp.toPx() }
    val flingVelocityPx = with(density) { AppleMotion.SwitchFlingVelocityDpPerSecond.dp.toPx() }
    val dragState = rememberDraggableState { delta ->
        dragFraction = appleSwitchDragFraction(dragFraction, delta, travelPx)
    }

    Box(
        modifier = modifier
            .size(width = 60.dp, height = 48.dp)
            .alpha(if (interactive || !dimWhenDisabled) 1f else 0.45f)
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = null,
                enabled = interactive,
                role = Role.Switch,
                onValueChange = { value ->
                    haptics.toggle()
                    onCheckedChange?.invoke(value)
                },
            )
            .draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                enabled = interactive,
                onDragStarted = {
                    dragFraction = fraction.value.coerceIn(0f, 1f)
                    dragging = true
                },
                onDragStopped = { velocity ->
                    val target = when {
                        velocity > flingVelocityPx -> true
                        velocity < -flingVelocityPx -> false
                        else -> dragFraction >= AppleMotion.SwitchSnapFraction
                    }
                    val changed = target != latestChecked
                    // 先退出拖动态，弹簧吸附过程才会被绘制（拖动中读的是 dragFraction）。
                    dragging = false
                    fraction.snapTo(dragFraction)
                    fraction.animateTo(
                        targetValue = if (target) 1f else 0f,
                        animationSpec = spring(
                            dampingRatio = AppleMotion.ToggleDampingRatio,
                            stiffness = AppleMotion.ToggleStiffness,
                        ),
                    )
                    if (changed) {
                        haptics.toggle()
                        latestOnChange?.invoke(target)
                    }
                },
            ),
    ) {
        // 捕获层：轨道本体（纯色胶囊，无子节点），供玻璃拇指采样。
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(width = 60.dp, height = 30.dp)
                .layerBackdrop(trackBackdrop)
                .clip(capsule)
                .background(trackColor),
        )
        // 玻璃拇指：与上游 LiquidToggle 同款 drawBackdrop；静置纯白，按压/拖动时折射轨道色。
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = thumbX, y = 11.dp)
                .size(width = thumbWidth, height = 26.dp)
                .graphicsLayer {
                    scaleX = thumbScale
                    scaleY = thumbScale
                }
                .drawBackdrop(
                    backdrop = trackBackdrop,
                    shape = { capsule },
                    effects = {
                        val p = pressProgress.value
                        blur(8f.dp.toPx() * (1f - p))
                        lens(
                            refractionHeight = 5f.dp.toPx() * p,
                            refractionAmount = 10f.dp.toPx() * p,
                            chromaticAberration = p > 0.05f,
                        )
                    },
                    highlight = {
                        Highlight.Default.copy(
                            width = 0.5f.dp,
                            blurRadius = 0.25f.dp,
                            alpha = 0.5f + 0.5f * pressProgress.value,
                        )
                    },
                    shadow = {
                        Shadow(
                            radius = 4.dp,
                            offset = DpOffset(0.dp, 1.5.dp),
                            color = Color.Black.copy(alpha = 0.10f),
                            alpha = 0.9f,
                        )
                    },
                    innerShadow = {
                        val p = pressProgress.value
                        InnerShadow(radius = 4.dp * p, alpha = p)
                    },
                    onDrawSurface = {
                        // 静置：纯白表面盖住轨道采样；按压：表面随进度淡出，露出折射与高光。
                        drawRect(Color.White.copy(alpha = 1f - pressProgress.value))
                    },
                ),
        )
    }
}

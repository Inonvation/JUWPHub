package edu.jxslu.schedule.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.jxslu.schedule.ui.theme.apple.AppleMotion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.appleSegmentedSnapTarget
import kotlin.math.roundToInt

/**
 * 苹果风分段选择：单一灰底轨道 + 白色选中托片（无对勾、无分隔竖线）。
 *
 * 交互（2026-12-25 参考 compose-hig `CupertinoSegmentedControl`）：
 * - 点按：选中托片以 500/0.85 弹簧滑到目标段；
 * - 按住横向拖动：托片跟手滑动，每跨过一段触发一次 `dragTick` 轻刻度；
 *   松手按四舍五入吸附到最近段并回调 [onSelect]（只回调一次）；
 * - 选中触感由调用方在 [onSelect] 里触发（`SettingChoiceRow` / 公告页各自已接），
 *   组件只负责拖动过程中的跨格刻度，避免同一动作震两次。
 */
@Composable
internal fun AppleSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** 公告中心等独立页签可传 48dp 满足最小触控区；默认保留设置行里的 36dp 观感。 */
    height: Dp = 36.dp,
) {
    if (options.isEmpty()) return
    val colors = LocalAppleColors.current
    val haptics = rememberAppHaptics()
    val count = options.size
    val selected = selectedIndex.coerceIn(0, count - 1)
    val latestSelected by rememberUpdatedState(selected)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val shape = RoundedCornerShape(10.dp)
    val indicatorShape = RoundedCornerShape(8.dp)
    val trackPadding = 2.dp
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(colors.fillPrimary),
    ) {
        val segmentWidth = (maxWidth - trackPadding * 2) / count.toFloat()
        val segmentWidthPx = with(LocalDensity.current) { segmentWidth.toPx() }
        val latestSegmentWidthPx by rememberUpdatedState(segmentWidthPx)
        // 指示块位置以「段」为单位（0..count-1）；点按/外部变化用弹簧，拖动中直接跟手。
        val indicator = remember { Animatable(selected.toFloat()) }
        var dragging by remember { mutableStateOf(false) }
        var dragFraction by remember { mutableFloatStateOf(selected.toFloat()) }
        var lastTick by remember { mutableIntStateOf(selected) }
        LaunchedEffect(selected) {
            if (!dragging) {
                indicator.animateTo(
                    targetValue = selected.toFloat(),
                    animationSpec = spring(
                        dampingRatio = AppleMotion.ToggleDampingRatio,
                        stiffness = AppleMotion.ToggleStiffness,
                    ),
                )
            }
        }
        val dragState = rememberDraggableState { delta ->
            val next = (dragFraction + delta / latestSegmentWidthPx).coerceIn(0f, count - 1f)
            dragFraction = next
            val nearest = next.roundToInt()
            if (nearest != lastTick) {
                lastTick = nearest
                haptics.dragTick()
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    onDragStarted = {
                        dragFraction = indicator.value.coerceIn(0f, count - 1f)
                        lastTick = dragFraction.roundToInt()
                        dragging = true
                    },
                    onDragStopped = { _ ->
                        val target = appleSegmentedSnapTarget(dragFraction, count)
                        // 先退出拖动态：吸附弹簧期间绘制层读 indicator，才能看见托片滑回目标段。
                        dragging = false
                        indicator.snapTo(dragFraction)
                        indicator.animateTo(
                            targetValue = target.toFloat(),
                            animationSpec = spring(
                                dampingRatio = AppleMotion.ToggleDampingRatio,
                                stiffness = AppleMotion.ToggleStiffness,
                            ),
                        )
                        if (target != latestSelected) latestOnSelect(target)
                    },
                ),
        ) {
            // 白色托片内缩 2dp 保持原观感；外层轨道不裁掉触摸区，分段点击覆盖完整高度。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(trackPadding),
            ) {
                Box(
                    modifier = Modifier
                        .width(segmentWidth)
                        .fillMaxHeight()
                        // 在绘制期读取动画值：拖动/弹簧期间只重绘，不重组整行。
                        .graphicsLayer {
                            translationX = (if (dragging) dragFraction else indicator.value)
                                .coerceIn(0f, count - 1f) * latestSegmentWidthPx
                        }
                        .shadow(elevation = 1.dp, shape = indicatorShape, clip = false)
                        .background(colors.raisedSurface, indicatorShape),
                )
            }
            Row(Modifier.fillMaxSize()) {
                options.forEachIndexed { index, label ->
                    val active = index == selected
                    val interactionSource = remember(index) { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .selectable(
                                selected = active,
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.RadioButton,
                                onClick = { latestOnSelect(index) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                letterSpacing = 0.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = colors.labelPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

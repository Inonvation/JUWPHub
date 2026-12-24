package edu.jxslu.schedule.ui.common

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import edu.jxslu.schedule.ui.theme.apple.AppleMotion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors

/**
 * 苹果风分段选择：单一灰底轨道 + 白色选中托片（无对勾、无分隔竖线）。
 * 跟手拖动跨段放后续步骤；当前先做弹簧位移动画，供设置行的 [SettingChoiceRow] 使用。
 * 触感由调用方按原有口径触发，本组件不重复震。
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
    val count = options.size
    val selected = selectedIndex.coerceIn(0, count - 1)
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
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selected,
            animationSpec = spring(
                dampingRatio = AppleMotion.ToggleDampingRatio,
                stiffness = AppleMotion.ToggleStiffness,
            ),
            label = "appleSegmentedIndicator",
        )
        // 白色托片内缩 2dp 保持原观感；外层轨道不裁掉触摸区，分段点击覆盖完整高度。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(trackPadding),
        ) {
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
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
                            onClick = { onSelect(index) },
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

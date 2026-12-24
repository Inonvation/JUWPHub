package edu.jxslu.schedule.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.AssistChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle

private val AppleChipShape = RoundedCornerShape(percent = 50)

/**
 * 苹果风筛选胶囊：选中 `tint` 12% 底 + `tint` 字，未选 `fillSecondary` + `labelPrimary`。
 * 高度下限 32dp、随大字号自然增高；点击走 [appPressable]（苹果风无涟漪）。
 * 默认主题原样转调 M3 FilterChip。
 */
@Composable
fun AppFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    if (!LocalAppleStyle.current) {
        FilterChip(
            selected = selected,
            onClick = onClick,
            label = label,
            modifier = modifier,
            enabled = enabled,
            leadingIcon = leadingIcon,
        )
        return
    }
    val colors = LocalAppleColors.current
    // 选中/取消选中不再硬切：底色与文字色走 180ms 状态过渡（与 AppCard 高亮同档）。
    val background by animateColorAsState(
        targetValue = if (selected) colors.tint.copy(alpha = 0.12f) else colors.fillSecondary,
        animationSpec = Motion.state(),
        label = "appleChipBackground",
    )
    val content by animateColorAsState(
        targetValue = if (selected) colors.tint else colors.labelPrimary,
        animationSpec = Motion.state(),
        label = "appleChipContent",
    )
    Box(
        modifier = modifier
            .clip(AppleChipShape)
            .background(background)
            .appPressable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides content.copy(alpha = if (enabled) 1f else 0.45f)) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leadingIcon?.invoke()
                label()
            }
        }
    }
}

/**
 * 苹果风辅助胶囊（排序 / 更多学期等不表达选中态的动作）：
 * `fillSecondary` 底 + `labelPrimary` 字，高度下限 32dp。默认主题走 M3 AssistChip。
 */
@Composable
fun AppAssistChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    if (!LocalAppleStyle.current) {
        AssistChip(
            onClick = onClick,
            label = label,
            modifier = modifier,
            enabled = enabled,
            leadingIcon = leadingIcon,
        )
        return
    }
    val colors = LocalAppleColors.current
    val content = colors.labelPrimary.copy(alpha = if (enabled) 1f else 0.45f)
    Box(
        modifier = modifier
            .clip(AppleChipShape)
            .background(colors.fillSecondary)
            .appPressable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides content) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leadingIcon?.invoke()
                label()
            }
        }
    }
}

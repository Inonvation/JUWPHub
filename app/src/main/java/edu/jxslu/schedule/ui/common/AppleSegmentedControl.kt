package edu.jxslu.schedule.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl

/**
 * 苹果风分段选择：交给 Glasmio 0.1.7 的 [GlasmioSegmentedControl]。
 * 保留原函数签名，调用方不感知；选中触感仍由调用方在 [onSelect] 里触发。
 *
 * 高度与禁用态必须显式透传：Glasmio 默认 32dp，不传会丢掉公告页的 48dp 触控区与设置行的 36dp 口径。
 */
@Composable
internal fun AppleSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** 公告中心等独立页签可传 48dp 满足最小触控区；默认保留设置行里的 36dp 观感。 */
    height: Dp = 36.dp,
    enabled: Boolean = true,
) {
    if (options.isEmpty()) return
    val selected = selectedIndex.coerceIn(0, options.lastIndex)
    GlasmioSegmentedControl(
        items = options.mapIndexed { index, label -> index to label },
        selected = selected,
        onSelected = onSelect,
        modifier = modifier,
        height = height,
        enabled = enabled,
    )
}

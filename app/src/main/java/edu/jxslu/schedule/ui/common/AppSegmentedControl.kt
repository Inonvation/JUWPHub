package edu.jxslu.schedule.ui.common

import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle

/**
 * 单选分段控件的统一入口：苹果风走 [AppleSegmentedControl]（Glasmio），
 * 默认主题仍走 M3 `SingleChoiceSegmentedButtonRow`，形态与各页迁移前一致。
 *
 * [compact] 是原来「36dp 高 + labelMedium + 不显示选中对勾」那批页面（用电 / 缴费 / 订单 / 课表预览）
 * 的口径；其余页面保持 M3 默认（显示选中对勾、默认字号）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    if (LocalAppleStyle.current) {
        AppleSegmentedControl(
            options = options,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            modifier = modifier,
            enabled = enabled,
        )
        return
    }
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            SegmentedButton(
                selected = selected,
                onClick = { onSelect(index) },
                enabled = enabled,
                icon = if (compact) {
                    {}
                } else {
                    { SegmentedButtonDefaults.Icon(active = selected) }
                },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                label = {
                    if (compact) {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                    } else {
                        Text(label, maxLines = 1)
                    }
                },
                modifier = if (compact) Modifier.height(36.dp) else Modifier,
            )
        }
    }
}

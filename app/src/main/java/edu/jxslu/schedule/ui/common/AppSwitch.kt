package edu.jxslu.schedule.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import edu.jxslu.schedule.ui.theme.apple.AppleStyle
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle

/**
 * 全 App 开关统一入口。
 *
 * 默认主题保持 Material3 `Switch` 原样；苹果风下用 iOS 的绿色开启轨、白色拇指和半透明灰关闭轨。
 * 蓝色只留给导航选中态，不再让每个开关都跟着 `primary` 变蓝。
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (!LocalAppleStyle.current) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled,
        )
        return
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val positive = AppleStyle.positive(dark)
    val offTrack = Color(0xFF787880).copy(alpha = if (dark) 0.36f else 0.20f)
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = positive,
            checkedBorderColor = Color.Transparent,
            checkedIconColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = offTrack,
            uncheckedBorderColor = Color.Transparent,
            uncheckedIconColor = Color.Transparent,
            disabledCheckedThumbColor = Color.White.copy(alpha = 0.85f),
            disabledCheckedTrackColor = positive.copy(alpha = 0.45f),
            disabledCheckedBorderColor = Color.Transparent,
            disabledCheckedIconColor = Color.Transparent,
            disabledUncheckedThumbColor = Color.White.copy(alpha = 0.85f),
            disabledUncheckedTrackColor = offTrack.copy(alpha = 0.55f),
            disabledUncheckedBorderColor = Color.Transparent,
            disabledUncheckedIconColor = Color.Transparent,
        ),
    )
}

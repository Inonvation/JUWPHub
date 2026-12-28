package edu.jxslu.schedule.ui.common

import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import io.github.neoruaa.glasmio.glass.render.backdrops.emptyBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioSwitch

/**
 * 全 App 开关统一入口。
 *
 * 默认主题保持 Material3 `Switch` 原样；苹果风走 Glasmio 0.1.7 的 [GlasmioSwitch]
 * （iOS 式胶囊轨道 + 玻璃拇指 + 拖动跟手）。触感由本组件在值真正变化时统一触发
 * （`haptics.toggle()`），调用方不要再自己震一次。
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
    val changeWithHaptics: ((Boolean) -> Unit)? = onCheckedChange?.let { change ->
        { value ->
            haptics.toggle()
            change(value)
        }
    }
    if (!LocalAppleStyle.current) {
        Switch(
            checked = checked,
            onCheckedChange = changeWithHaptics,
            modifier = modifier,
            enabled = enabled,
        )
        return
    }
    val interactive = enabled && onCheckedChange != null
    // 固定开启项（如苹果风悬浮导航栏）沿用 dimWhenDisabled=false：保持全彩但不可交互。
    val keepFullColorDisabled = !interactive && !dimWhenDisabled && checked
    GlasmioSwitch(
        checked = checked,
        onCheckedChange = if (interactive) {
            changeWithHaptics ?: { _: Boolean -> }
        } else {
            { _: Boolean -> }
        },
        modifier = modifier,
        enabled = interactive || keepFullColorDisabled,
        backdrop = emptyBackdrop(),
        onTintColor = LocalAppleColors.current.switchOn,
    )
}

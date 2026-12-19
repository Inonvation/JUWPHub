package edu.jxslu.schedule.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.AppleMotion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle

/**
 * 全 App 开关统一入口。
 *
 * 默认主题保持 Material3 `Switch` 原样；苹果风下是自绘 iOS 式胶囊开关：
 * 60×30dp 轨道、26dp 白色拇指、开启系统绿/关闭灰填充，按下时拇指轻微延展，
 * 松手弹簧归位。触控区 60×48dp，触感仍由调用方（如 SettingSwitchRow）触发，避免重复震。
 * 内容卡里不接 backdrop：一个设置页几十个开关，不能每个都录背景。
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    dimWhenDisabled: Boolean = true,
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
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val interactive = enabled && onCheckedChange != null
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.switchOn else colors.fillPrimary,
        animationSpec = tween(durationMillis = AppleMotion.PressOutMillis, easing = Motion.standard),
        label = "appleSwitchTrack",
    )
    val thumbWidth by animateDpAsState(
        targetValue = if (pressed && interactive) 30.dp else 26.dp,
        animationSpec = spring(
            dampingRatio = AppleMotion.ToggleDampingRatio,
            stiffness = AppleMotion.ToggleStiffness,
        ),
        label = "appleSwitchThumbWidth",
    )
    val thumbX by animateDpAsState(
        targetValue = if (checked) 60.dp - 2.dp - thumbWidth else 2.dp,
        animationSpec = spring(
            dampingRatio = AppleMotion.ToggleDampingRatio,
            stiffness = AppleMotion.ToggleStiffness,
        ),
        label = "appleSwitchThumbX",
    )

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
                onValueChange = { onCheckedChange?.invoke(it) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 60.dp, height = 30.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(trackColor),
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbX, y = 2.dp)
                    .size(width = thumbWidth, height = 26.dp)
                    .graphicsLayer {
                        val scale = if (pressed && interactive) 1.06f else 1f
                        scaleX = scale
                        scaleY = scale
                    }
                    .shadow(elevation = 1.5.dp, shape = CircleShape, clip = false)
                    .background(Color.White, CircleShape),
            )
        }
    }
}

package edu.jxslu.schedule.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CheckboxColors
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.RadioButtonColors
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.apple.AppleMotion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle

/**
 * 苹果风圆形 Checkbox（22dp 圆，选中 tint 填充 + 白色勾；44dp 触控区，无涟漪）。
 * 默认主题原样转调 M3 Checkbox；`onCheckedChange = null` 时只展示、不抢整行点击。
 */
@Composable
fun AppCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: CheckboxColors = CheckboxDefaults.colors(),
    interactionSource: MutableInteractionSource? = null,
) {
    if (!LocalAppleStyle.current) {
        androidx.compose.material3.Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled,
            colors = colors,
            interactionSource = interactionSource,
        )
        return
    }
    val appleColors = LocalAppleColors.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val interactive = enabled && onCheckedChange != null
    val scale by animateFloatAsState(
        targetValue = if (pressed && interactive) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = AppleMotion.ToggleDampingRatio,
            stiffness = AppleMotion.ToggleStiffness,
        ),
        label = "appleCheckboxPress",
    )
    // 勾选标记弹入（不重排）：0→1 缩放 + 淡入，取消时随选中底一起收起。
    val checkProgress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(
            dampingRatio = AppleMotion.PressSpringDampingRatio,
            stiffness = AppleMotion.PressSpringStiffness,
        ),
        label = "appleCheckProgress",
    )
    Box(
        modifier = modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.45f)
            // 只展示时必须完全让出指针：禁用态 toggleable 仍会吞点击，导致多选行只有卡片空白处能点。
            .then(
                if (onCheckedChange != null) {
                    Modifier.toggleable(
                        value = checked,
                        interactionSource = source,
                        indication = null,
                        enabled = enabled,
                        role = Role.Checkbox,
                        onValueChange = onCheckedChange,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(if (checked) appleColors.tint else Color.Transparent)
                .then(
                    if (checked) Modifier else Modifier.border(1.5.dp, appleColors.separator, CircleShape),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Canvas(
                    Modifier
                        .size(12.dp)
                        .graphicsLayer {
                            scaleX = checkProgress
                            scaleY = checkProgress
                            alpha = checkProgress
                        },
                ) {
                    val path = Path().apply {
                        moveTo(size.width * 0.06f, size.height * 0.52f)
                        lineTo(size.width * 0.40f, size.height * 0.84f)
                        lineTo(size.width * 0.95f, size.height * 0.18f)
                    }
                    drawPath(
                        path = path,
                        color = Color.White,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * 苹果风圆形 RadioButton（22dp 圆 + 选中 8dp tint 圆点；44dp 触控区，无涟漪）。
 * 默认主题原样转调 M3 RadioButton；`onClick = null` 时只展示、不抢整行点击。
 */
@Composable
fun AppRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: RadioButtonColors = RadioButtonDefaults.colors(),
    interactionSource: MutableInteractionSource? = null,
) {
    if (!LocalAppleStyle.current) {
        androidx.compose.material3.RadioButton(
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = colors,
            interactionSource = interactionSource,
        )
        return
    }
    val appleColors = LocalAppleColors.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val interactive = enabled && onClick != null
    val scale by animateFloatAsState(
        targetValue = if (pressed && interactive) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = AppleMotion.ToggleDampingRatio,
            stiffness = AppleMotion.ToggleStiffness,
        ),
        label = "appleRadioPress",
    )
    val dotProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(
            dampingRatio = AppleMotion.PressSpringDampingRatio,
            stiffness = AppleMotion.PressSpringStiffness,
        ),
        label = "appleRadioDotProgress",
    )
    Box(
        modifier = modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.45f)
            // 同 Checkbox：onClick = null 是展示件，不能挂禁用 selectable 吞掉整行点击。
            .then(
                if (onClick != null) {
                    Modifier.selectable(
                        selected = selected,
                        interactionSource = source,
                        indication = null,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(if (selected) appleColors.tint else Color.Transparent)
                .then(
                    if (selected) Modifier else Modifier.border(1.5.dp, appleColors.separator, CircleShape),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .graphicsLayer {
                            scaleX = dotProgress
                            scaleY = dotProgress
                            alpha = dotProgress
                        }
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }
    }
}

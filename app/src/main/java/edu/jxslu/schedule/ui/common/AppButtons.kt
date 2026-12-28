package edu.jxslu.schedule.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.jxslu.schedule.ui.theme.apple.AppleMotion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle

private val AppleButtonDefaultPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)

/**
 * M3 `Button` 的苹果风转接。
 *
 * 默认主题原样调用 M3，保留调用方传入的 `colors` / `shape` / `contentPadding`。
 * 苹果风改为胶囊、16sp SemiBold、44dp 最小高；无涟漪，按压缩放由 [appPressable] 覆盖色承担。
 * 若调用方给了自定义 `colors`（如 danger / 渐变），沿用其中的 container/content 颜色，不丢业务语义。
 */
@Composable
fun AppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape? = null,
    colors: ButtonColors? = null,
    contentPadding: PaddingValues? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (!LocalAppleStyle.current) {
        Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape ?: ButtonDefaults.shape,
            colors = colors ?: ButtonDefaults.buttonColors(),
            contentPadding = contentPadding ?: ButtonDefaults.ContentPadding,
            content = content,
        )
        return
    }
    AppleFilledButtonBox(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape ?: CircleShape,
        colors = colors,
        contentPadding = contentPadding,
        defaultContainer = LocalAppleColors.current.tint,
        defaultContent = Color.White,
        content = content,
    )
}

/** M3 `TextButton` 的苹果风转接；默认 tint 文本操作，无底色、无涟漪。 */
@Composable
fun AppTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors? = null,
    contentPadding: PaddingValues? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (!LocalAppleStyle.current) {
        TextButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = colors ?: ButtonDefaults.textButtonColors(),
            contentPadding = contentPadding ?: ButtonDefaults.TextButtonContentPadding,
            content = content,
        )
        return
    }
    AppleFilledButtonBox(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = CircleShape,
        colors = colors,
        contentPadding = contentPadding,
        defaultContainer = Color.Transparent,
        defaultContent = LocalAppleColors.current.tint,
        content = content,
    )
}

/** M3 `OutlinedButton` 的苹果风转接；苹果风默认用 secondary 淡 tint 底，不画描边。 */
@Composable
fun AppOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape? = null,
    colors: ButtonColors? = null,
    contentPadding: PaddingValues? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (!LocalAppleStyle.current) {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape ?: ButtonDefaults.outlinedShape,
            colors = colors ?: ButtonDefaults.outlinedButtonColors(),
            contentPadding = contentPadding ?: ButtonDefaults.ContentPadding,
            content = content,
        )
        return
    }
    val c = LocalAppleColors.current
    AppleFilledButtonBox(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape ?: CircleShape,
        colors = colors,
        contentPadding = contentPadding,
        defaultContainer = c.tint.copy(alpha = 0.12f),
        defaultContent = c.tint,
        content = content,
    )
}

/**
 * M3 `FilledTonalButton` 的苹果风转接；苹果风对应 iOS 的灰色填充按钮（fillSecondary 底 + 主文字色），
 * 与主按钮（tint 底）拉开层级，又不像 AppOutlinedButton 那样带蓝。
 */
@Composable
fun AppFilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape? = null,
    colors: ButtonColors? = null,
    contentPadding: PaddingValues? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (!LocalAppleStyle.current) {
        FilledTonalButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            shape = shape ?: ButtonDefaults.filledTonalShape,
            colors = colors ?: ButtonDefaults.filledTonalButtonColors(),
            contentPadding = contentPadding ?: ButtonDefaults.ContentPadding,
            content = content,
        )
        return
    }
    val c = LocalAppleColors.current
    AppleFilledButtonBox(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape ?: CircleShape,
        colors = colors,
        contentPadding = contentPadding,
        defaultContainer = c.fillSecondary,
        defaultContent = c.labelPrimary,
        content = content,
    )
}

@Composable
private fun AppleFilledButtonBox(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    shape: Shape,
    colors: ButtonColors?,
    contentPadding: PaddingValues?,
    defaultContainer: Color,
    defaultContent: Color,
    content: @Composable RowScope.() -> Unit,
) {
    val container = when {
        colors == null -> defaultContainer
        enabled -> colors.containerColor
        else -> colors.disabledContainerColor
    }
    val contentColor = when {
        colors == null -> defaultContent
        enabled -> colors.contentColor
        else -> colors.disabledContentColor
    }
    val dimmed = colors == null && !enabled
    val padding = contentPadding ?: AppleButtonDefaultPadding
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // 与 AppleButton 同一按压语言：按下轻缩 0.97 并弹簧回弹；缩放层在最外层，底色与文字一起缩。
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) AppleMotion.PressScaleButton else 1f,
        animationSpec = spring(
            dampingRatio = AppleMotion.PressSpringDampingRatio,
            stiffness = AppleMotion.PressSpringStiffness,
        ),
        label = "appleFilledButtonScale",
    )
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .alpha(if (dimmed) 0.45f else 1f)
            .defaultMinSize(minHeight = 44.dp)
            .clip(shape)
            .background(container, shape)
            .appPressable(
                enabled = enabled,
                onClick = onClick,
                interactionSource = interactionSource,
            )
            .padding(padding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.sp,
            ),
        ) {
            content()
        }
    }
}

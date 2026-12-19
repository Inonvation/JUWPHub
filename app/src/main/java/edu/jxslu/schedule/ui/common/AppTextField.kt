package edu.jxslu.schedule.ui.common

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle

/**
 * 苹果风输入框外壳：12dp 圆角、`fillSecondary` 填充底；未聚焦无描边，聚焦时 2dp `tint` 描边，
 * 错误态用 `destructive`。所有输入法、键盘动作、可视变换和语义仍由 M3 OutlinedTextField 承担。
 *
 * 默认主题原样转调 M3 OutlinedTextField（保留调用方传入的 shape / colors）。
 */
@Composable
fun AppOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    shape: Shape = OutlinedTextFieldDefaults.shape,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
) {
    val apple = LocalAppleStyle.current
    val appleColors = if (apple) {
        val c = LocalAppleColors.current
        OutlinedTextFieldDefaults.colors(
            focusedTextColor = c.labelPrimary,
            unfocusedTextColor = c.labelPrimary,
            disabledTextColor = c.labelTertiary,
            errorTextColor = c.labelPrimary,
            focusedContainerColor = c.fillSecondary,
            unfocusedContainerColor = c.fillSecondary,
            disabledContainerColor = c.fillSecondary.copy(alpha = 0.6f),
            errorContainerColor = c.fillSecondary,
            cursorColor = c.tint,
            errorCursorColor = c.destructive,
            focusedBorderColor = c.tint,
            unfocusedBorderColor = Color.Transparent,
            disabledBorderColor = Color.Transparent,
            errorBorderColor = c.destructive,
            focusedLabelColor = c.tint,
            unfocusedLabelColor = c.labelSecondary,
            focusedPlaceholderColor = c.labelTertiary,
            unfocusedPlaceholderColor = c.labelTertiary,
            focusedLeadingIconColor = c.tint,
            unfocusedLeadingIconColor = c.labelSecondary,
            focusedTrailingIconColor = c.tint,
            unfocusedTrailingIconColor = c.labelSecondary,
        )
    } else {
        colors
    }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        supportingText = supportingText,
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        shape = if (apple) RoundedCornerShape(12.dp) else shape,
        colors = appleColors,
    )
}

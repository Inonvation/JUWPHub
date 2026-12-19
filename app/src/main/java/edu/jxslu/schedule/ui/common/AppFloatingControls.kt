package edu.jxslu.schedule.ui.common

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle

/**
 * 苹果风下拉菜单容器：18dp 圆角、raisedSurface、无 tonal 叠加、8dp 轻阴影。
 * 菜单项仍是 M3 DropdownMenuItem（保证键盘、无障碍、点击关闭语义）；默认主题原样转调。
 */
@Composable
fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!LocalAppleStyle.current) {
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            content = content,
        )
        return
    }
    val colors = LocalAppleColors.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        containerColor = colors.raisedSurface,
        tonalElevation = 0.dp,
        shadowElevation = 8.dp,
        content = content,
    )
}

/** 苹果风日期选择弹窗：28dp 圆角、raisedSurface、无 tonal elevation。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDatePickerDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!LocalAppleStyle.current) {
        DatePickerDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
            content = content,
        )
        return
    }
    val colors = LocalAppleColors.current
    DatePickerDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier,
        dismissButton = dismissButton,
        shape = RoundedCornerShape(28.dp),
        tonalElevation = 0.dp,
        colors = DatePickerDefaults.colors(
            containerColor = colors.raisedSurface,
        ),
        content = content,
    )
}

/** 苹果风日期面板：透明面板底，选中/今天用 tint，文字走 label 语义色。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDatePicker(
    state: DatePickerState,
    modifier: Modifier = Modifier,
) {
    if (!LocalAppleStyle.current) {
        DatePicker(state = state, modifier = modifier)
        return
    }
    val c = LocalAppleColors.current
    DatePicker(
        state = state,
        modifier = modifier,
        colors = DatePickerDefaults.colors(
            containerColor = Color.Transparent,
            titleContentColor = c.labelPrimary,
            headlineContentColor = c.labelPrimary,
            weekdayContentColor = c.labelSecondary,
            subheadContentColor = c.labelSecondary,
            navigationContentColor = c.labelSecondary,
            yearContentColor = c.labelSecondary,
            currentYearContentColor = c.tint,
            selectedYearContainerColor = c.tint,
            selectedYearContentColor = Color.White,
            dayContentColor = c.labelPrimary,
            disabledDayContentColor = c.labelTertiary,
            selectedDayContainerColor = c.tint,
            selectedDayContentColor = Color.White,
            todayContentColor = c.tint,
            todayDateBorderColor = c.tint,
            dayInSelectionRangeContainerColor = c.tint.copy(alpha = 0.18f),
            dayInSelectionRangeContentColor = c.labelPrimary,
            dividerColor = c.separator,
        ),
    )
}

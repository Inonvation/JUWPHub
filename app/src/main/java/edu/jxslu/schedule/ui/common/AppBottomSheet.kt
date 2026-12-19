package edu.jxslu.schedule.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle

/**
 * 全 App 底部弹层的唯一入口（默认主题仍原样转调 M3 ModalBottomSheet）。
 *
 * 苹果风：
 * - 顶部 38dp 圆角；不透明 `secondaryGroupedBackground` 底，不叠玻璃；
 * - 36×5dp 小 grabber，所有苹果风弹层统一此把手（默认主题仍用 M3 原把手）；
 * - 触感、拖拽和 IME 时序完全走原 `ImeAwareModalBottomSheet` / `rememberSheetDismisser`，
 *   本组件只换外壳外观，不改变手势和 `sheetState`。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!LocalAppleStyle.current) {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            sheetState = sheetState,
            content = content,
        )
        return
    }
    val colors = LocalAppleColors.current
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 38.dp, topEnd = 38.dp),
        containerColor = colors.secondaryGroupedBackground,
        contentColor = colors.labelPrimary,
        tonalElevation = 0.dp,
        dragHandle = { AppleSheetGrabber() },
        content = content,
    )
}

@Composable
private fun AppleSheetGrabber() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 5.dp)
                .clip(CircleShape)
                .background(LocalAppleColors.current.labelTertiary),
        )
    }
}

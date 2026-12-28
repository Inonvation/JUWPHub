package edu.jxslu.schedule.ui.toolbox
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppTopBar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.common.AppCardRow
import edu.jxslu.schedule.ui.common.AppleEdgePage
import edu.jxslu.schedule.ui.common.SettingsIconBadge
import edu.jxslu.schedule.ui.common.appleEdgeOuterPadding
import edu.jxslu.schedule.ui.common.pinnedStatusBars
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ChevronRight
import me.rerere.hugeicons.stroke.ImageComposition
import me.rerere.hugeicons.stroke.Stamp01

/**
 * 百宝箱首页（DESIGN §4.47）：工具卡片**竖排**（一行一张，整宽）。
 *
 * 入口在今日页顶栏「+」下拉（受「设置 → 功能 → 百宝箱」开关控制，默认开）。
 * 每加一个工具就加一张卡 + 一个 `SubpageScreen` 值，本页不做其它逻辑——
 * 各工具的重活都在自己的页面里（水印 / 拼接 / 菜鸟批量查）。
 *
 * 2026-10-12 用户口径：卡片竖排（最初做成了两列方卡网格，用户要一行一张）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolboxScreen(
    onBack: () -> Unit,
    onOpenWatermark: () -> Unit,
    onOpenStitch: () -> Unit,
) {
    val apple = LocalAppleStyle.current
    val listState = rememberLazyListState()
    val glassEdge = rememberAppleTopBarEdgeProgress(listState)
    AppleEdgePage(
        title = "百宝箱",
        onBack = onBack,
        progress = { glassEdge.value },
        windowInsets = pinnedStatusBars(),
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .appleEdgeOuterPadding(apple, padding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp + if (apple) padding.calculateTopPadding() else 0.dp,
                bottom = 12.dp + if (apple) padding.calculateBottomPadding() else 0.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = "小工具：给图片加水印、把多张图拼成长图。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            item {
                ToolboxTile(
                    icon = HugeIcons.Stamp01,
                    title = "图片水印",
                    subtitle = "文字平铺满图",
                    onClick = onOpenWatermark,
                )
            }
            item {
                ToolboxTile(
                    icon = HugeIcons.ImageComposition,
                    title = "图片拼接",
                    subtitle = "多图竖拼长图",
                    onClick = onOpenStitch,
                )
            }
        }
    }
}

/** 工具卡：整宽一行（图标底座 + 标题与说明 + 右箭头）。加工具就再加一张。 */
@Composable
private fun ToolboxTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    AppCardRow(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
    ) {
        SettingsIconBadge(icon)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
        AppIcon(
            HugeIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

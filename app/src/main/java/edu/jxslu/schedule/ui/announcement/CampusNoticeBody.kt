package edu.jxslu.schedule.ui.announcement

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.jxslu.schedule.domain.CampusNoticeBlock
import edu.jxslu.schedule.domain.CampusNoticeRules

/** 正文字号与行高（长文阅读口径：14sp / 24sp，段间距 10dp）。 */
private val BodyStyle
    @Composable get() = MaterialTheme.typography.bodyMedium.copy(lineHeight = 24.sp)

/**
 * 校园通知正文（纯文本 → 段落 + 表格 + 落款），详情页用。
 *
 * 表格按 `A | B | C` 的行解析（[CampusNoticeRules.bodyBlocks]），这里画成真表格：
 * 每列按该列最长文本给固定宽度、整表可横向滚动，长单元格在列内折行；首行当表头加粗。
 * 网格线用 `outline` 而不是 `onSurface` 低透明度——深色模式下后者几乎看不见（2026-12-29 反馈）。
 * 仓库的 `MarkdownView` 不支持表格，所以这份渲染留在校园通知自己的包里。
 */
@Composable
internal fun CampusNoticeBody(text: String, modifier: Modifier = Modifier) {
    val blocks = remember(text) { CampusNoticeRules.bodyBlocks(text) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { block ->
            when (block) {
                is CampusNoticeBlock.Paragraph -> Text(
                    text = block.text,
                    style = BodyStyle,
                )

                is CampusNoticeBlock.Table -> NoticeTable(block.rows)

                is CampusNoticeBlock.Signature -> Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    block.lines.forEach { line ->
                        Text(text = line, style = BodyStyle)
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticeTable(rows: List<List<String>>) {
    val columnCount = rows.maxOf { it.size }
    // 列宽 = 该列最长文本的显示宽度 × 7dp（中文算 2 个单位），夹在 56..240dp：
    // 窄列（考场数、序号）不会被长列挤到竖排折字，超长列也不会把表撑成一条。
    val widths: List<Dp> = remember(rows) {
        List(columnCount) { col ->
            val units = rows.maxOfOrNull { displayUnits(it.getOrElse(col) { "" }) } ?: 4
            (units * 7).coerceIn(56, 240).dp
        }
    }
    val lineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    val fillColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val headerFill = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
    val shape = RoundedCornerShape(8.dp)
    Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Column(
            modifier = Modifier
                .clip(shape)
                .background(fillColor)
                .border(1.dp, lineColor, shape),
        ) {
            rows.forEachIndexed { rowIndex, row ->
                if (rowIndex > 0) HorizontalDivider(color = lineColor)
                Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                    for (col in 0 until columnCount) {
                        if (col > 0) {
                            VerticalDivider(
                                modifier = Modifier.fillMaxHeight(),
                                color = lineColor,
                            )
                        }
                        Text(
                            text = row.getOrElse(col) { "" },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (rowIndex == 0) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier
                                .width(widths[col])
                                .background(if (rowIndex == 0) headerFill else androidx.compose.ui.graphics.Color.Transparent)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 显示宽度：中日韩字符与全角标点算 2，其余算 1。 */
private fun displayUnits(s: String): Int = s.sumOf { ch -> if (ch.code >= 0x2E80) 2 else 1 }

package edu.jxslu.schedule.ui.theme.apple

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.jxslu.schedule.ui.common.pinnedStatusBars
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowLeft01

/**
 * 苹果风二级页 / 设置页顶栏（2026-12-18 P1）。
 *
 * 对齐 iOS 的 inline 导航：44dp（带副标题 52dp）+ 居中 17sp SemiBold 标题 +
 * tint 返回键；右侧动作使用符号并染 tint，仅在页面右缘保留两组动作的宽度。
 * 静态页仍用分组底色，避免还没接滚动边缘处理就先叠整屏捕获；玻璃滚动顶栏放 P3。
 *
 * 返回键仍走标准左 chevron 语义，不再在按钮里写「返回」字样；contentDescription 留无障碍。
 */
@Composable
internal fun ApplePageTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    /** 长列表滚动后出现 0.5dp 底部细线；静态设置页保持不传（false）。 */
    scrolled: Boolean = false,
    backContentDescription: String = "返回",
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = LocalAppleColors.current
    val height = if (subtitle != null) 52.dp else 44.dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.groupedBackground)
            .drawWithContent {
                drawContent()
                if (scrolled) {
                    val stroke = 0.5.dp.toPx()
                    drawLine(
                        color = colors.separator.copy(alpha = 0.55f),
                        start = Offset(0f, size.height - stroke / 2f),
                        end = Offset(size.width, size.height - stroke / 2f),
                        strokeWidth = stroke,
                    )
                }
            }
            .windowInsetsPadding(pinnedStatusBars())
            .height(height),
    ) {
        // 标题层铺满整宽并对称让出左右动作区，避免左侧返回键把标题向右推。
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    letterSpacing = 0.sp,
                ),
                color = colors.labelPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        lineHeight = 15.sp,
                        letterSpacing = 0.sp,
                    ),
                    color = colors.labelSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 4.dp)
                    .size(44.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.fillSecondary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = HugeIcons.ArrowLeft01,
                        contentDescription = backContentDescription,
                        tint = colors.tint,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
        CompositionLocalProvider(LocalContentColor provides colors.tint) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    }
}

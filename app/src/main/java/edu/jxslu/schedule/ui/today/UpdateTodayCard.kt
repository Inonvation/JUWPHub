package edu.jxslu.schedule.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.theme.apple.AppleStyle
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.semanticColors
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowRight01
import me.rerere.hugeicons.stroke.SystemUpdate01

/**
 * 今日页顶部更新卡（DESIGN §3.3）：只有检测到新版本时占位，始终排在所有内容之前。
 *
 * 单行矮卡，橙色容器底用于和普通描边卡区分；整卡可点，点开详情底部弹层。
 * 日志、校验值、下载按钮与「稍后更新」都留在弹层里，卡片本身不堆动作。
 */
@Composable
fun UpdateTodayCard(
    version: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberAppHaptics()
    val warning = MaterialTheme.semanticColors.warning
    val shape = if (LocalAppleStyle.current) AppleStyle.CardShape else RoundedCornerShape(14.dp)
    val container = warning.copy(alpha = 0.16f)
    val rim = warning.copy(alpha = 0.32f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(container)
            .border(1.dp, rim, shape)
            .clickable(onClickLabel = "查看更新内容") {
                haptics.tap()
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            imageVector = HugeIcons.SystemUpdate01,
            contentDescription = null,
            tint = warning,
            modifier = Modifier.size(20.dp),
            size = 20.dp,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "发现新版本 v$version",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        AppIcon(
            imageVector = HugeIcons.ArrowRight01,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.size(18.dp),
            size = 18.dp,
        )
    }
}

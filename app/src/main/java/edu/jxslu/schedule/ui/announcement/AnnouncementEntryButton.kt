package edu.jxslu.schedule.ui.announcement

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.jxslu.schedule.ui.common.AppIcon
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Notification01

/**
 * 今日页右上角的公告入口：铃铛 + 未读数角标（>99 显示 99+，0 不显示角标）。
 * 苹果风传 [containerColor] 画圆形底，默认顶栏传透明即可；两种顶栏共用这一份。
 */
@Composable
fun AnnouncementEntryButton(
    unreadCount: Int,
    onClick: () -> Unit,
    contentColor: Color,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Transparent,
) {
    // 角标必须画在 IconButton 外面：M3 IconButton 会把自身 48dp 裁成圆形，
    // 放在里面的角标右上角会被圆形 clip 切掉。
    Box(modifier = modifier.size(48.dp)) {
        IconButton(onClick = onClick, modifier = Modifier.align(Alignment.Center)) {
            Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(containerColor),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(
                        imageVector = HugeIcons.Notification01,
                        contentDescription = if (unreadCount > 0) "公告，$unreadCount 条未读" else "公告",
                        tint = contentColor,
                        modifier = Modifier.size(20.dp),
                        size = 20.dp,
                    )
                }
            }
        }
        if (unreadCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-2).dp, y = 2.dp)
                    .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.error)
                    .padding(horizontal = 4.dp, vertical = 1.dp)
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                    color = MaterialTheme.colorScheme.onError,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

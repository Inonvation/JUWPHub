package edu.jxslu.schedule.ui.common

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import edu.jxslu.schedule.ui.theme.apple.ApplePageTopBar
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle

/**
 * 二级页 / 设置页顶栏统一入口：默认主题保持原 Material3 `TopAppBar`，
 * 苹果风切到 [ApplePageTopBar]（Glasmio `GlasmioTopBar`：54dp、左右 16dp、居中标题、
 * `tint` 玻璃圆钮返回键）。
 *
 * `windowInsets` / `titleStyle` / `backIcon` 只在默认主题分支生效，用来保证未启用苹果风时
 * 每个页面与迁移前完全一致；苹果分支统一使用自己的导航栏规格。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
    titleStyle: TextStyle? = null,
    subtitle: String? = null,
    subtitleStyle: TextStyle? = null,
    subtitleColor: Color = Color.Unspecified,
    backIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    backContentDescription: String = "返回",
    /** 仅苹果风生效：长列表滚动后顶栏底边出现细线；静态页保持默认 false。 */
    scrolled: Boolean = false,
    /** 仅苹果风生效：透明顶栏（页面自带滚动边缘模糊时用，见 AppleScrollEdgeHost）。 */
    transparent: Boolean = false,
    /** 仅苹果风生效：返回钮玻璃采样的页面捕获（捕获层要含页面底色，见 AppleScrollEdgeHost）。 */
    backdrop: io.github.neoruaa.glasmio.glass.render.Backdrop? = null,
) {
    if (LocalAppleStyle.current) {
        ApplePageTopBar(
            title = title,
            onBack = onBack,
            modifier = modifier,
            subtitle = subtitle,
            scrolled = scrolled,
            backContentDescription = backContentDescription,
            actions = actions,
            transparent = transparent,
            backdrop = backdrop,
        )
        return
    }
    TopAppBar(
        modifier = modifier,
        windowInsets = windowInsets,
        title = {
            if (subtitle == null) {
                Text(
                    text = title,
                    style = titleStyle ?: MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                Column {
                    Text(
                        text = title,
                        style = titleStyle ?: MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = subtitleStyle ?: MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(backIcon, contentDescription = backContentDescription)
                }
            }
        },
        actions = actions,
    )
}

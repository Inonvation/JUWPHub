package edu.jxslu.schedule.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.ChevronDown
import me.rerere.hugeicons.stroke.Search01

/**
 * 悬浮搜索（2026-12-30）：右下角一枚圆形搜索钮，点开向左展开成整条搜索栏。
 *
 * 形态取自 M3 Expressive 的 contained search（搜索栏聚焦时边距 24dp→12dp、容器常驻）与
 * iOS 26 把搜索放进底栏右侧的交互：入口贴手，展开后是同一块容器。常驻搜索框的坑是
 * 「没有明确的收起入口」——键盘一弹列表只剩半屏，点外面也不收。这里把展开 / 收起做成
 * 同一枚控件的两个状态：
 * - 点按钮展开 → 自动聚焦弹键盘；点「收起」/ 返回键 / 键盘搜索键 → 清焦点、收键盘、缩回按钮；
 * - 收起时保留关键词（结果不丢），按钮右上角小圆点提示「当前有搜索词」；
 * - 根布局吃 [imePadding]，展开的搜索栏始终浮在键盘上缘之上。
 *
 * 调用方只持有 [query] 与 [expanded]；放进页面内容层的 Box（盖在列表上、顶栏下）：
 * [PageScaffold] 用 overlay 槽，`AppleEdgePage` 直接放进内容 Box。
 */
@Composable
fun FloatingSearch(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    onSearch: () -> Unit = {},
) {
    val apple = LocalAppleStyle.current
    val haptics = rememberAppHaptics()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    // 返回键先收搜索栏，不收页面。
    BackHandler(enabled = expanded) { onExpandedChange(false) }

    // 收起 = 清焦点 + 收键盘；只 hide 键盘不清焦点的话，输入框还亮着，点它又弹出来。
    // 只在「从展开变收起」时做：首次组合时不做，别把页面上别的输入焦点一并清掉。
    var wasExpanded by remember { mutableStateOf(expanded) }
    LaunchedEffect(expanded) {
        if (wasExpanded && !expanded) {
            focusManager.clearFocus()
            keyboard?.hide()
        }
        wasExpanded = expanded
    }

    BoxWithConstraints(modifier.fillMaxSize().imePadding()) {
        val barWidth by animateDpAsState(
            targetValue = if (expanded) maxWidth - 32.dp else 56.dp,
            animationSpec = Motion.state(),
            label = "floatingSearchWidth",
        )
        val container by animateColorAsState(
            targetValue = when {
                apple -> if (expanded) LocalAppleColors.current.raisedSurface else LocalAppleColors.current.tint
                expanded -> MaterialTheme.colorScheme.surfaceContainerHigh
                else -> MaterialTheme.colorScheme.primaryContainer
            },
            animationSpec = Motion.state(),
            label = "floatingSearchContainer",
        )
        val content = when {
            apple -> if (expanded) LocalAppleColors.current.labelPrimary else Color.White
            expanded -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onPrimaryContainer
        }
        Surface(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = bottomInset + 16.dp)
                .width(barWidth)
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .then(
                    if (expanded) {
                        Modifier
                    } else {
                        Modifier.clickable(onClickLabel = "展开搜索") {
                            haptics.tap()
                            onExpandedChange(true)
                        }
                    },
                ),
            shape = RoundedCornerShape(28.dp),
            color = container,
            contentColor = content,
            tonalElevation = 0.dp,
            shadowElevation = 6.dp,
        ) {
            Box(contentAlignment = Alignment.CenterStart) {
                AnimatedVisibility(
                    visible = !expanded,
                    enter = fadeIn(Motion.tap()),
                    exit = fadeOut(Motion.exit()),
                ) {
                    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                        AppIcon(
                            imageVector = HugeIcons.Search01,
                            contentDescription = "搜索",
                            modifier = Modifier.size(24.dp),
                            size = 24.dp,
                        )
                        if (query.isNotBlank()) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 14.dp, end = 14.dp)
                                    .size(8.dp)
                                    .background(LocalContentColor.current, CircleShape),
                            )
                        }
                    }
                }
                AnimatedVisibility(
                    visible = expanded,
                    enter = fadeIn(Motion.reveal()),
                    exit = fadeOut(Motion.exit()),
                ) {
                    SearchRow(
                        query = query,
                        onQueryChange = onQueryChange,
                        placeholder = placeholder,
                        onSearch = onSearch,
                        onCollapse = { onExpandedChange(false) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchRow(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    onSearch: () -> Unit,
    onCollapse: () -> Unit,
) {
    val apple = LocalAppleStyle.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val iconTint = if (apple) LocalAppleColors.current.labelSecondary else MaterialTheme.colorScheme.onSurfaceVariant
    val textColor = if (apple) LocalAppleColors.current.labelPrimary else MaterialTheme.colorScheme.onSurface
    val placeholderColor = if (apple) LocalAppleColors.current.labelTertiary else MaterialTheme.colorScheme.onSurfaceVariant
    val cursorColor = if (apple) LocalAppleColors.current.tint else MaterialTheme.colorScheme.primary

    // 展开即聚焦：用户点搜索钮的意思就是要打字，不该再点一次输入框。
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Row(
        modifier = Modifier.fillMaxSize().padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(
            imageVector = HugeIcons.Search01,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
            size = 20.dp,
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyLarge,
                    color = placeholderColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = textColor),
                cursorBrush = SolidColor(cursorColor),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    onSearch()
                    focusManager.clearFocus()
                    keyboard?.hide()
                    onCollapse()
                }),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }) {
                AppIcon(
                    imageVector = HugeIcons.Cancel01,
                    contentDescription = "清空搜索",
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                    size = 20.dp,
                )
            }
        }
        IconButton(onClick = onCollapse) {
            AppIcon(
                imageVector = HugeIcons.ChevronDown,
                contentDescription = "收起搜索",
                tint = iconTint,
                modifier = Modifier.size(20.dp),
                size = 20.dp,
            )
        }
    }
}

package edu.jxslu.schedule.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.apple.AppleStyle
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.ArrowRight01
import kotlin.math.abs

/**
 * 设置行统一网格：开关行 / 跳转行 / 纯展示行**等高**（DESIGN §3.3）。
 *
 * 根因：M3 的 Switch 自带 48dp 最小交互区（minimumInteractiveComponentSize），
 * 开关行的高度 = max(48dp, 文字块) + 上下留白；而跳转 / 展示行的高度只由
 * 「标题 + 说明 + 留白」决定（约 34dp + 留白）。同卡内混排时开关行明显高一截
 * （真机实测：开关行 ≈ 60dp、跳转行 ≈ 54dp），四行就参差成四档。
 * 原先只有 `heightIn(min = 44/52dp)`——**下限低于内容高度等于没写**，压不平两者。
 *
 * 统一口径：所有简单行的内容区下限 = 开关交互区 48dp，行内留白同一份，
 * 于是两者恒等于 max(48dp, 文字块) + 2×4dp，任何字体缩放档位下都相等。
 */
private val SettingsRowContentMinHeight = 48.dp

/** 行内上下留白（上下各一份）；内容在行内垂直居中。 */
private val SettingsRowVerticalPadding = 4.dp

/** 简单行（开关 / 跳转 / 纯展示）的统一高度：48 + 2×4 = 56dp。 */
private val SettingsRowMinHeight = SettingsRowContentMinHeight + SettingsRowVerticalPadding * 2

/** 设置行图标的语义色（调用方标注用；苹果风已改为无底座的纯符号图标，颜色统一取主色）。 */
enum class SettingIconTone { Neutral, Blue, Green, Orange, Red, Purple, Gray }

/** 设置行副标题：苹果风用系统 secondaryLabel 色，默认主题沿用 onSurface 55%。 */
@Composable
private fun secondarySettingColor(): Color {
    val apple = LocalAppleStyle.current
    return if (apple) {
        LocalAppleColors.current.labelSecondary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
    }
}

/**
 * 设置分区卡：标题 + 副标题 + 若干行。
 *
 * 视觉规则（重构后的统一语言）：
 * - 圆角 14dp、无阴影、surfaceVariant 低透明度填充——克制，不做「贴纸感」；
 * - 行首图标统一 34dp 圆角底座，视觉重心一致；
 * - 默认主题行与行之间不画分割线，靠 12dp 垂直留白分组（分割线只出现在分区之间）；
 * - 卡内简单行统一 [SettingsRowMinHeight]（见上：开关的 48dp 交互区不再把行撑高）；
 *   带分段控件的 [SettingChoiceRow] 标题块同高、控件条另起一块（三选一塞不进标题行尾部）。
 *
 * 苹果风（[LocalAppleStyle]）下改为 iOS 式 inset grouped：灰色小标题在卡片外，
 * 白色 22dp 圆角卡只装行，标题用 13sp 半粗 secondaryLabel，行内边距收紧到 16/6dp；
 * 相邻的设置行之间画 0.5dp `separator` 细线（见 [SettingsRows] / [settingsRow]），
 * 说明、注释、表单、预览等非行内容不画线。
 */
@Composable
fun SettingsSection(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    /** 标题右侧的作用域标签（如「当前课表」），与行标题的 [SettingsTag] 同一件。 */
    titleTag: String? = null,
    content: @Composable () -> Unit,
) {
    val apple = LocalAppleStyle.current
    val colors = LocalAppleColors.current
    if (apple) {
        Column(modifier = modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 4.dp, vertical = 0.dp)) {
                TaggedTitle(
                    title = title,
                    tag = titleTag,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.labelSecondary,
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondarySettingColor(),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                shape = AppleStyle.CardShape,
                colors = CardDefaults.cardColors(
                    containerColor = colors.secondaryGroupedBackground,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                // 行间 0.5dp 细分隔线：只画在相邻两个设置行之间，不在卡片上下沿，
                // 也不碰说明、注释、表单等非行内容（见 [settingsRow]）。
                SettingsRows(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    content = content,
                )
            }
        }
        return
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            TaggedTitle(title = title, tag = titleTag)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondarySettingColor(),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Column(Modifier.padding(top = 4.dp)) { content() }
        }
    }
}

/**
 * 一个带 [settingsRow] 标记的行的根坐标（px）；[insetDp] = 行首文字相对内容左缘的缩进
 * （有图标底座时为 42dp，无图标为 0），分割线从文字起始处开始，与 iOS 列表分隔线一致。
 */
private data class SettingsRowBounds(val top: Float, val height: Float, val insetDp: Int)

/**
 * 当前 [SettingsRows] 容器里被标记的行的坐标表。
 *
 * 为什么不用 `ParentDataModifier`：Row / Column 自己会往 parentData 写
 * `DensityWithConverter`，会把调用方挂的父数据覆盖掉（2026-12-19 实测所有行读回
 * 都是 DensityWithConverter）。改用 onGloballyPositioned 上报根坐标，容器在绘制阶段
 * 按「顶边 + 高度」与自己的直接子项对号；嵌套在 Column 里的行（如 AlertParams）对不上
 * 任何直接子项，自然被忽略。表用 snapshot state，坐标变化只触发重绘、不重组内容。
 */
private class SettingsRowRegistry {
    val rows = mutableStateMapOf<Any, SettingsRowBounds>()
    val containerTop = mutableStateOf(0f)
}

private val LocalSettingsRowRegistry = staticCompositionLocalOf<SettingsRowRegistry?> { null }

/**
 * 把当前节点标记为一个「设置行」：只有相邻的两个标记节点之间才会出现行间分割线。
 *
 * 说明、注释、占位 Spacer、表单控件、预览网格都不带标记，因此不会在它们之间画线，
 * 也不会把它们与相邻设置行连成一条线。苹果风下由 [SettingsRows] / [SettingsSection] 识别；
 * 不在 [SettingsRows] 里的调用直接返回原 Modifier，不注册任何回调。
 */
@Composable
internal fun Modifier.settingsRow(leadingInsetDp: Int = 0): Modifier {
    val registry = LocalSettingsRowRegistry.current ?: return this
    val token = remember { Any() }
    DisposableEffect(registry, token) {
        onDispose { registry.rows.remove(token) }
    }
    return this.then(
        Modifier.onGloballyPositioned { coords ->
            val bounds = SettingsRowBounds(
                top = coords.positionInRoot().y,
                height = coords.size.height.toFloat(),
                insetDp = leadingInsetDp,
            )
            if (registry.rows[token] != bounds) registry.rows[token] = bounds
        },
    )
}

/** [settingsDividerLines] 的输出：y 为相对容器顶部的像素，leadingInsetDp 为相对内容左缘的 dp。 */
internal data class SettingsDividerLine(val y: Int, val leadingInsetDp: Int)

/**
 * 计算相邻设置行之间的分割线位置：只有上下两行都带标记才画线；有行距时线落在两行正中。
 * 纯函数，单测钉住「说明 / 注释 / 未标记内容不出线」的口径。
 */
internal fun settingsDividerLines(
    rowHeights: List<Int>,
    rowInsets: List<Int?>,
    gapPx: Int,
): List<SettingsDividerLine> {
    require(rowHeights.size == rowInsets.size) { "rowHeights and rowInsets must have same size" }
    val lines = ArrayList<SettingsDividerLine>(rowHeights.size)
    var total = 0
    rowHeights.forEachIndexed { index, height ->
        total += height
        if (index < rowHeights.lastIndex) {
            val upper = rowInsets[index]
            val lower = rowInsets[index + 1]
            if (upper != null && lower != null) {
                lines.add(SettingsDividerLine(total + gapPx / 2, upper))
            }
            total += gapPx
        }
    }
    return lines
}

/**
 * 设置行容器：默认主题就是普通 [Column]；苹果风在相邻的两个设置行之间画 0.5dp `separator` 细线。
 *
 * 不要求调用方逐个手插分割线（全仓 100+ 个设置分组，漏一行就出现每组风格不一致）。
 * 分割线只认 [settingsRow] 标记：分组里混排的说明、注释、按钮、表单、预览等非行内容
 * 不会获得白线，也不会影响相邻行的判定（不标记 = 断开相邻关系）。行标记由
 * [SettingsRowRegistry] 在布局后按坐标回填，绘制时与直接子项逐一对号。
 * [verticalSpacing] 用于不在 [SettingsSection] 卡片里的独立行组（如弹层里的开关列表），
 * 有行距时线落在两行正中。
 */
@Composable
internal fun SettingsRows(
    modifier: Modifier = Modifier,
    verticalSpacing: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    if (!LocalAppleStyle.current) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(verticalSpacing),
            content = { content() },
        )
        return
    }
    val separator = LocalAppleColors.current.separator
    val registry = remember { SettingsRowRegistry() }
    val childHeights = remember { mutableStateOf(emptyList<Int>()) }
    CompositionLocalProvider(LocalSettingsRowRegistry provides registry) {
        Layout(
            content = content,
            modifier = modifier
                .onGloballyPositioned { registry.containerTop.value = it.positionInRoot().y }
                .drawWithContent {
                    drawContent()
                    val heights = childHeights.value
                    if (heights.isEmpty()) return@drawWithContent
                    val gap = verticalSpacing.roundToPx()
                    val tops = IntArray(heights.size)
                    var top = 0
                    heights.forEachIndexed { index, height ->
                        tops[index] = top
                        top += height + gap
                    }
                    val containerTop = registry.containerTop.value
                    val insets = arrayOfNulls<Int>(heights.size)
                    registry.rows.values.forEach { row ->
                        val relativeTop = row.top - containerTop
                        val index = heights.indices.firstOrNull { i ->
                            abs(tops[i] - relativeTop) <= 1f &&
                                abs(heights[i] - row.height) <= 1f
                        }
                        if (index != null) insets[index] = row.insetDp
                    }
                    val stroke = 0.5.dp.toPx()
                    settingsDividerLines(heights, insets.toList(), gap).forEach { line ->
                        val startX = line.leadingInsetDp.dp.toPx().coerceAtMost(size.width)
                        drawLine(
                            color = separator,
                            start = Offset(startX, line.y.toFloat()),
                            end = Offset(size.width, line.y.toFloat()),
                            strokeWidth = stroke,
                        )
                    }
                },
        ) { measurables, constraints ->
            val placeables = measurables.map {
                it.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
            }
            val heights = placeables.map { it.height }
            if (childHeights.value != heights) childHeights.value = heights
            val gap = verticalSpacing.roundToPx()
            val contentHeight = heights.sum() + gap * (placeables.size - 1).coerceAtLeast(0)
            val height = contentHeight.coerceAtLeast(constraints.minHeight)
            layout(constraints.maxWidth, height) {
                var y = 0
                placeables.forEach { placeable ->
                    placeable.placeRelative(0, y)
                    y += placeable.height + gap
                }
            }
        }
    }
}

/**
 * 分区注记：分区末尾的一行补充说明（前提 / 边界），每区最多一条。
 *
 * 与行副标题同一视觉语言（0.55 透明度），只在这里定义——页面别再手写 `Text(...)`
 * 自己调透明度（旧代码里有 0.5f / onSurfaceVariant 两套）。层级口径见
 * `.agents/rules/ui-common.md`。
 */
@Composable
fun SettingsNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = secondarySettingColor(),
        modifier = modifier.padding(top = 2.dp, bottom = SettingsRowVerticalPadding),
    )
}

/**
 * 设置行标题 + 可选标签的统一排布（2026-09-28 我的改版）：
 * 标签用 [SettingsTag]，与标题同行、基线对齐、可换行兜底（长标题 + 标签在
 * 小屏不会溢出，标签整体折到下一行）。
 */
@Composable
private fun TaggedTitle(
    title: String,
    tag: String?,
    style: TextStyle? = null,
    color: Color = Color.Unspecified,
) {
    val textStyle = style ?: MaterialTheme.typography.bodyLarge
    if (tag == null) {
        Text(title, style = textStyle, color = color)
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = textStyle, color = color)
            Spacer(Modifier.width(6.dp))
            SettingsTag(tag)
        }
    }
}

/**
 * 单条设置行：标题 + 说明 + 尾部（值文本 / 箭头 / 自定义槽位）。
 * 可点时整行响应并附带触感反馈；不可点（纯展示）时忽略点击。
 */
@Composable
fun SettingItem(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    showArrow: Boolean = onClick != null,
    icon: ImageVector? = null,
    iconTone: SettingIconTone = SettingIconTone.Neutral,
    /** 右侧值文本（当前选中值 / 跳转前状态），显示在箭头之前。 */
    value: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** false 时整行置灰且不响应点击（如前置条件未满足 / 动作进行中）。 */
    enabled: Boolean = true,
    /** 标题右侧的作用域 / 生效时机标签（如「当前课表」），见 [SettingsTag]。 */
    titleTag: String? = null,
) {
    val apple = LocalAppleStyle.current
    Row(
        modifier = modifier
            .settingsRow(if (icon != null) 42 else 0)
            .fillMaxWidth()
            .heightIn(min = SettingsRowMinHeight)
            .then(
                if (onClick != null && enabled) {
                    Modifier.appPressable { onClick() }
                } else {
                    Modifier
                }
            )
            .padding(vertical = SettingsRowVerticalPadding)
            .then(if (enabled) Modifier else Modifier.alpha(0.45f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            SettingsIconBadge(icon, iconTone)
        }
        Column(Modifier.weight(1f)) {
            TaggedTitle(title = title, tag = titleTag)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondarySettingColor(),
                    modifier = Modifier.padding(top = 2.dp),
                    // 设置说明一律单行（2026-12-25 用户口径）：超出省略，不允许折成两行撑高行高。
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = if (apple) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                },
            )
        }
        when {
            trailing != null -> trailing()
            showArrow -> AppIcon(
                HugeIcons.ArrowRight01,
                contentDescription = null,
                tint = if (apple) {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                },
                modifier = Modifier.size(18.dp),
                size = 18.dp,
            )
        }
    }
}

/**
 * 行首图标底座：默认 34dp + 主色淡底；苹果风 30dp + 语义色底 / 白符号，
 * 与 iOS 设置页的入口图标一致。未指定 [tone] 时仍走系统灰，避免整页彩虹化。
 */
@Composable
fun SettingsIconBadge(icon: ImageVector, tone: SettingIconTone = SettingIconTone.Neutral) {
    val apple = LocalAppleStyle.current
    val colors = LocalAppleColors.current
    if (apple) {
        // 苹果风（2026-12-28 用户口径）：不要彩色底座方块，按 MeiloX / GlasmioListRow 的做法
        // 画纯符号图标（主色 tint、24dp，无背景）。30dp 槽位保持行首缩进与分割线起点不变。
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            AppIcon(
                icon,
                contentDescription = null,
                tint = colors.tint,
                modifier = Modifier.size(24.dp),
                size = 24.dp,
            )
        }
        return
    }
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 开关行：标题 + Switch（说明文字可选，显示设置等紧凑面板传 null 收成单行）。
 * 切换时附带触感（toggle 语义）。
 * 行高与 [SettingItem] 同口径（[SettingsRowMinHeight]）：M3 开关自带 48dp 交互区，
 * 这里把它算作「内容下限」而不是额外增量，开关行才不会比跳转行高一截。
 * 供「我的 → 通用」与显示设置共用，保证开关行的交互一致。
 */
@Composable
fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTone: SettingIconTone = SettingIconTone.Neutral,
    subtitle: String? = null,
    /** 标题右侧的作用域 / 生效时机标签（如「重启生效」），见 [SettingsTag]。 */
    titleTag: String? = null,
    /** false = 整行置灰且不响应（苹果风下由系统色接管的配色项会用到）。 */
    enabled: Boolean = true,
    /** false 时禁用但仍保持完整对比度（如苹果风固定开启、不可关闭的开关）。 */
    dimWhenDisabled: Boolean = true,
) {
    val haptics = rememberAppHaptics()
    Row(
        modifier = modifier
            .settingsRow(if (icon != null) 42 else 0)
            .fillMaxWidth()
            .heightIn(min = SettingsRowMinHeight)
            // 整行可点（2026-12-29）：此前只有开关本体响应，点标题无反应。
            // 开关本体仍走 AppSwitch 自己的触感；这里只处理点在文字/空白处的情况，两者不会同时触发。
            .then(
                if (enabled) {
                    Modifier.toggleable(
                        value = checked,
                        role = Role.Switch,
                        onValueChange = { value ->
                            haptics.toggle()
                            onCheckedChange(value)
                        },
                    )
                } else {
                    Modifier
                },
            )
            .padding(vertical = SettingsRowVerticalPadding)
            .then(if (enabled || !dimWhenDisabled) Modifier else Modifier.alpha(0.45f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            SettingsIconBadge(icon, iconTone)
        }
        Column(Modifier.weight(1f)) {
            TaggedTitle(title = title, tag = titleTag)
            // 空串等于没有说明（2026-12-29）：只判 != null 会给空串渲染一行空 Text，
            // 标题块被顶高，行内文字不居中。SettingItem 已是 isNotEmpty 口径，这里对齐。
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = secondarySettingColor(),
                    modifier = Modifier.padding(top = 2.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        AppSwitch(
            checked = checked,
            enabled = enabled,
            // 整行禁用态的透明度由外层 Row 的 alpha 统一控制；AppSwitch 自己再 dim 一次会叠成
            // 0.45×0.45≈0.20，比同行标题淡一档。`dimWhenDisabled` 在本行的语义已由上方 `.then(...)` 处理。
            dimWhenDisabled = false,
            // 触感由 AppSwitch 在值真正变化时统一触发（2026-12-25），调用方不再重复震。
            onCheckedChange = onCheckedChange,
        )
    }
}

/**
 * 选择行：标题（+可选说明）在上，分段按钮整行在下。
 * 分段按钮不塞进标题行尾部——三段选项（如「跟随系统」）在窄屏必然溢出，
 * 整行呈现也统一了「外观主题」「开水点击方式」两处选择交互。
 */
@Composable
fun SettingChoiceRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTone: SettingIconTone = SettingIconTone.Neutral,
    subtitle: String? = null,
    /** 标题右侧的作用域 / 生效时机标签（如「重启生效」），见 [SettingsTag]。 */
    titleTag: String? = null,
) {
    val haptics = rememberAppHaptics()
    // 两种主题的选中触感都在这里统一触发一次：默认主题的 M3 分段按钮本身不震，
    // 苹果风由 AppleSegmentedControl 在点按/拖动落定时回调本 lambda（拖动跨格另走 dragTick）。
    val selectWithHaptic: (Int) -> Unit = { index ->
        haptics.toggle()
        onSelect(index)
    }
    Column(modifier = modifier.settingsRow(if (icon != null) 42 else 0).fillMaxWidth()) {
        // 标题块与 [SettingSwitchRow] / [SettingItem] 同行高：图标底座与标题的落点
        // 与卡内其余行一致，不会因为下面多一条分段控件而整体上浮
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SettingsRowMinHeight)
                .padding(vertical = SettingsRowVerticalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) {
                SettingsIconBadge(icon, iconTone)
            }
            Column(Modifier.weight(1f)) {
                TaggedTitle(title = title, tag = titleTag)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondarySettingColor(),
                        modifier = Modifier.padding(top = 2.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        val apple = LocalAppleStyle.current
        if (apple) {
            AppleSegmentedControl(
                options = options,
                selectedIndex = selectedIndex,
                onSelect = selectWithHaptic,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = SettingsRowVerticalPadding),
            )
        } else {
            SingleChoiceSegmentedButtonRow(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = SettingsRowVerticalPadding),
            ) {
                options.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = index == selectedIndex,
                        onClick = { selectWithHaptic(index) },
                        // 不显示选中对勾：选中段自带填充色，图标徒增视觉噪音
                        icon = {},
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                        colors = SegmentedButtonDefaults.colors(),
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        modifier = Modifier.height(36.dp),
                    )
                }
            }
        }
    }
}

/** 分区之间的细分割线（入口列表里的视觉换气）。 */
@Composable
fun SettingsDivider(modifier: Modifier = Modifier) {
    if (LocalAppleStyle.current) {
        HorizontalDivider(
            modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            thickness = 0.5.dp,
            color = LocalAppleColors.current.separator,
        )
    } else {
        HorizontalDivider(
            modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

/**
 * 权限引导行（DESIGN §3.12）：图标 + 标题/说明 + 可选状态徽标 + 动作按钮。
 *
 * 目前两个使用方：桌面小组件设置页（§3.6 的「后台及时性」两行）与
 * 权限设置页（§3.12）。同一条规格只留一处定义，别再复制。
 * `granted = null` 表示无系统 API 可查（如厂商自启动），不显示徽标。
 */
@Composable
internal fun PermissionRow(
    title: String,
    detail: String,
    granted: Boolean?,
    icon: ImageVector,
    actionText: String,
    onClick: () -> Unit,
) {
    val haptics = rememberAppHaptics()
    Row(
        modifier = Modifier
            .settingsRow(42)
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconBadge(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (granted != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (granted) "已开启" else "未开启",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (granted) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        },
                        modifier = Modifier
                            .background(
                                color = if (granted) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
                                },
                                shape = MaterialTheme.shapes.small,
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = secondarySettingColor(),
            )
        }
        Spacer(Modifier.width(8.dp))
        TextButton(
            onClick = {
                haptics.tap()
                onClick()
            },
        ) { Text(actionText) }
    }
}

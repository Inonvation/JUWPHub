package edu.jxslu.schedule.ui.me

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.R
import edu.jxslu.schedule.data.prefs.setSidebarAppVisible
import edu.jxslu.schedule.data.prefs.setSidebarOrder
import edu.jxslu.schedule.data.prefs.sidebarLayout
import edu.jxslu.schedule.domain.SidebarApp
import edu.jxslu.schedule.domain.SidebarLayout
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppSwitch
import edu.jxslu.schedule.ui.common.AppTopBar
import edu.jxslu.schedule.ui.common.SettingIconTone
import edu.jxslu.schedule.ui.common.SettingSwitchRow
import edu.jxslu.schedule.ui.common.SettingsSection
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.AppleStyle
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.GripVertical
import me.rerere.hugeicons.stroke.Toolbox
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * 设置 → 侧栏（DESIGN §3.1）：侧栏「江水生活」段里第三方应用的顺序与显示开关。
 *
 * - 「显示在侧栏」：每张卡片左侧的拖动柄可拖动排序，松手落盘一次（一次拖动一个事务）；
 *   开关关掉 → 卡片落入「隐藏的功能」区；重新打开 → 追加到可见区最底部并滚到新位置。
 * - 可见区是本地状态优先（拖动过程即时跟手），落盘后由 `sidebarLayout` 流回流覆盖；
 *   侧栏本身订阅同一条流，返回时已是新顺序，无需刷新或重启。
 * - 「其他」：百宝箱的显示开关从设置根页挪到这里，侧栏显示开关只留本页一个入口。
 *
 * 视觉：默认主题卡片用设置分区同款底色（surfaceVariant 40%）；苹果风走 iOS inset grouped
 * （secondaryGroupedBackground + 22dp 连续圆角），拖动中卡片抬高并缩放，其余卡片用
 * `animateItem` 让位。每张卡是独立 Card——整块容器里做不了逐张的提升 / 让位动画。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SidebarSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { Graph.displayPrefs(context) }
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    val layout by remember { prefs.sidebarLayout }
        .collectAsStateWithLifecycle(initialValue = SidebarLayout.Default)
    val toolboxEnabled by remember { prefs.toolboxEnabled }
        .collectAsStateWithLifecycle(initialValue = true)
    // 拖动期间的本地顺序：松手才落盘。flow 回流后 `remember(layout)` 的 key 变化，
    // 本地状态自动回到落盘值（开关导致 layout 变化时同样重置）。
    var visible by remember(layout) { mutableStateOf(layout.visible) }
    val listState = rememberLazyListState()

    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromIndex = visible.indexOfFirst { it.id == from.key }
        val toIndex = visible.indexOfFirst { it.id == to.key }
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            visible = visible.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
            haptics.dragTick()
        }
    }

    Scaffold(
        topBar = { AppTopBar(title = "侧栏", onBack = onBack) },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "header-visible") {
                SidebarSectionHeader(
                    title = "显示在侧栏",
                    subtitle = "拖动左侧手柄调整顺序，改动立即生效",
                    modifier = Modifier.animateItem(),
                )
            }
            itemsIndexed(visible, key = { _, app -> app.id }) { _, app ->
                ReorderableItem(
                    state = reorderState,
                    key = app.id,
                    animateItemModifier = Modifier.animateItem(
                        fadeInSpec = Motion.reveal(),
                        placementSpec = Motion.state(),
                        fadeOutSpec = Motion.exit(),
                    ),
                ) { isDragging ->
                    SidebarAppCard(
                        app = app,
                        checked = true,
                        dragging = isDragging,
                        onCheckedChange = { checked ->
                            if (!checked) scope.launch { prefs.setSidebarAppVisible(app, false) }
                        },
                        handleModifier = Modifier.draggableHandle(
                            onDragStarted = { haptics.toggle() },
                            onDragStopped = {
                                haptics.tap()
                                val next = visible
                                scope.launch { prefs.setSidebarOrder(next) }
                            },
                        ),
                        onMoveBy = { delta ->
                            val from = visible.indexOf(app)
                            val to = from + delta
                            if (from >= 0 && to in visible.indices) {
                                val next = visible.toMutableList().apply { add(to, removeAt(from)) }
                                visible = next
                                scope.launch { prefs.setSidebarOrder(next) }
                                true
                            } else {
                                false
                            }
                        },
                    )
                }
            }
            if (visible.isEmpty()) {
                item(key = "empty-visible") {
                    Text(
                        text = "全部已隐藏，可在下方重新开启",
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor(),
                        modifier = Modifier
                            .animateItem()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
            }
            if (layout.hidden.isNotEmpty()) {
                item(key = "header-hidden") {
                    SidebarSectionHeader(
                        title = "隐藏的功能",
                        subtitle = "打开后会排到列表最底部",
                        modifier = Modifier
                            .animateItem()
                            .padding(top = 8.dp),
                    )
                }
                items(layout.hidden, key = { "hidden:${it.id}" }) { app ->
                    SidebarAppCard(
                        app = app,
                        checked = false,
                        modifier = Modifier.animateItem(
                            fadeInSpec = Motion.reveal(),
                            placementSpec = Motion.state(),
                            fadeOutSpec = Motion.exit(),
                        ),
                        onCheckedChange = { checked ->
                            if (checked) {
                                scope.launch {
                                    prefs.setSidebarAppVisible(app, true)
                                    // 等 flow 回流 + 重组把新条目挂进 LazyColumn，再滚过去让用户看到它落在最底部
                                    val updated = prefs.sidebarLayout.first { app in it.visible }
                                    withFrameNanos { }
                                    listState.animateScrollToItem(1 + updated.visible.indexOf(app))
                                }
                            }
                        },
                    )
                }
            }
            item(key = "other") {
                SettingsSection(
                    title = "其他",
                    modifier = Modifier
                        .animateItem()
                        .padding(top = 8.dp),
                ) {
                    SettingSwitchRow(
                        title = "百宝箱",
                        subtitle = "侧栏入口：水印 · 拼接 · 菜鸟查询",
                        checked = toolboxEnabled,
                        onCheckedChange = { value -> scope.launch { prefs.setToolboxEnabled(value) } },
                        icon = HugeIcons.Toolbox,
                        iconTone = SettingIconTone.Purple,
                    )
                }
            }
        }
    }
}

/** 分区标题：默认主题与 [SettingsSection] 的标题同口径；苹果风用小号半粗的 secondaryLabel。 */
@Composable
private fun SidebarSectionHeader(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    val apple = LocalAppleStyle.current
    Column(modifier.padding(horizontal = 4.dp)) {
        Text(
            text = title,
            style = if (apple) {
                MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
            } else {
                MaterialTheme.typography.bodyLarge
            },
            color = if (apple) LocalAppleColors.current.labelSecondary else MaterialTheme.colorScheme.onSurface,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = secondaryTextColor(),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/**
 * 一张第三方应用卡片：拖动柄（仅可见区）+ 品牌位图 + 名称 + 开关。
 *
 * 独立 Card 而不是设置分区里的行：拖动时卡片要单独缩放 / 抬高 / 让位，整块容器做不到。
 * 隐藏区的卡片不传 [handleModifier]，没有拖动柄。
 */
@Composable
private fun SidebarAppCard(
    app: SidebarApp,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    dragging: Boolean = false,
    handleModifier: Modifier? = null,
    onMoveBy: ((Int) -> Boolean)? = null,
) {
    val apple = LocalAppleStyle.current
    val colors = LocalAppleColors.current
    val shape = if (apple) AppleStyle.CardShape else RoundedCornerShape(14.dp)
    val container by animateColorAsState(
        targetValue = when {
            dragging && apple -> colors.raisedSurface
            dragging -> MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
            apple -> colors.secondaryGroupedBackground
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        },
        animationSpec = Motion.state(),
        label = "sidebarCardContainer",
    )
    val scale by animateFloatAsState(
        targetValue = if (dragging) 1.02f else 1f,
        animationSpec = Motion.state(),
        label = "sidebarCardScale",
    )
    val elevation by animateDpAsState(
        targetValue = if (dragging) 8.dp else 0.dp,
        animationSpec = Motion.state(),
        label = "sidebarCardElevation",
    )
    val handleTint = if (apple) {
        colors.labelTertiary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = shape,
        color = container,
        tonalElevation = 0.dp,
        shadowElevation = elevation,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (handleModifier != null) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .then(handleModifier)
                        .semantics {
                            contentDescription = "拖动调整${app.label}顺序"
                            customActions = buildList {
                                if (onMoveBy != null) {
                                    add(CustomAccessibilityAction("上移 ${app.label}") { onMoveBy(-1) })
                                    add(CustomAccessibilityAction("下移 ${app.label}") { onMoveBy(1) })
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(
                        imageVector = HugeIcons.GripVertical,
                        contentDescription = null,
                        tint = handleTint,
                        modifier = Modifier.size(20.dp),
                        size = 20.dp,
                    )
                }
            }
            Spacer(Modifier.width(if (handleModifier != null) 2.dp else 16.dp))
            Image(
                painter = painterResource(brandIconOf(app)),
                contentDescription = null,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = app.label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (apple) colors.labelPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            AppSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.padding(end = 8.dp),
            )
        }
    }
}

/** 品牌位图：与侧栏「江水生活」段同一份资源（位图自带彩色底，不套色块）。 */
private fun brandIconOf(app: SidebarApp): Int = when (app) {
    SidebarApp.KQCX -> R.drawable.ic_brand_kqcx
    SidebarApp.PANG_GUAI -> R.drawable.ic_brand_pangguai
    SidebarApp.QZXY -> R.drawable.ic_brand_qzxy
    SidebarApp.UJING -> R.drawable.ic_brand_ujing
    SidebarApp.WENQU -> R.drawable.ic_brand_wenqu
}

/** 副标题 / 说明文字：苹果风用 secondaryLabel，默认主题沿用 onSurface 55%。 */
@Composable
private fun secondaryTextColor() = if (LocalAppleStyle.current) {
    LocalAppleColors.current.labelSecondary
} else {
    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
}

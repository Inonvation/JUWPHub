package edu.jxslu.schedule.ui.me

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.R
import edu.jxslu.schedule.data.prefs.setSidebarAppVisible
import edu.jxslu.schedule.data.prefs.setSidebarOrder
import edu.jxslu.schedule.data.prefs.sidebarLayout
import edu.jxslu.schedule.domain.ShortcutItem
import edu.jxslu.schedule.domain.Shortcuts
import edu.jxslu.schedule.domain.SidebarApp
import edu.jxslu.schedule.domain.SidebarLayout
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppSwitch
import edu.jxslu.schedule.ui.common.NoticeFeedback
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.SectionHeader
import edu.jxslu.schedule.ui.common.SettingIconTone
import edu.jxslu.schedule.ui.common.SettingItem
import edu.jxslu.schedule.ui.common.SettingSwitchRow
import edu.jxslu.schedule.ui.common.SettingsLazyScaffold
import edu.jxslu.schedule.ui.common.SettingsSection
import edu.jxslu.schedule.ui.common.ShortcutLauncher
import edu.jxslu.schedule.ui.common.rememberAppHaptics
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.AppleStyle
import edu.jxslu.schedule.ui.theme.apple.LocalAppleColors
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.Flash
import me.rerere.hugeicons.stroke.GripVertical
import me.rerere.hugeicons.stroke.RefreshCcw
import me.rerere.hugeicons.stroke.Toolbox
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * 设置 → 外观与功能 → 侧栏（DESIGN §3.1）：侧栏「江水生活」段里第三方应用的顺序与显示开关，
 * 以及快捷方式的全部设置（2026-12-29 由独立设置页并入本页，不再嵌套一层入口）。
 *
 * - 「显示在侧栏」：每张卡片左侧的拖动柄可拖动排序，松手落盘一次（一次拖动一个事务）；
 *   开关关掉 → 卡片滑入「隐藏的功能」区；重新打开 → 追加到可见区最底部并滑到新位置。
 *   两区卡片共用同一个 item key（[SidebarApp.id]），跨区移动由 `animateItem` 播位移动画；
 *   开关不改变视口位置（不自动滚动），由 [pinnedSidebarIndex] + `requestScrollToItem` 钉住。
 * - 可见区是本地状态优先（拖动过程即时跟手），落盘后由 `sidebarLayout` 流回流覆盖；
 *   侧栏本身订阅同一条流，返回时已是新顺序，无需刷新或重启。
 * - 「其他」：百宝箱的显示开关从设置根页挪到这里，侧栏显示开关只留本页一个入口。
 * - 「快捷方式」：今日页开关 + 条目（上移/下移、点行进编辑弹层）+ 添加快捷方式；
 *   「重置」只有一条恢复全部默认。编辑弹层 / 删除 / 重置确认弹窗挂在本页外层。
 *
 * 视觉：默认主题卡片用设置分区同款底色（surfaceVariant 40%）；苹果风走 iOS inset grouped
 * （secondaryGroupedBackground + 22dp 连续圆角），拖动中卡片抬高并缩放，其余卡片用
 * `animateItem` 让位。每张卡是独立 Card——整块容器里做不了逐张的提升 / 让位动画。
 */
@Composable
fun SidebarSettingsScreen(
    onBack: () -> Unit,
    /** Snackbar「去设置」带来的快捷方式条目 id：落库数据到位后自动展开其编辑弹层（一次性） */
    focusShortcutId: String? = null,
    shortcutViewModel: ShortcutSettingsViewModel = viewModel(
        factory = ShortcutSettingsViewModel.Factory(Graph.repository(LocalContext.current)),
    ),
) {
    val context = LocalContext.current
    val prefs = remember { Graph.displayPrefs(context) }
    val scope = rememberCoroutineScope()
    val haptics = rememberAppHaptics()
    // null = 首帧未到：界面先按默认布局渲染（与 visible 初值同一口径），但滚动定位要等真值
    val layoutState by remember { prefs.sidebarLayout }
        .collectAsStateWithLifecycle(initialValue = null)
    val layout = layoutState ?: SidebarLayout.Default
    val toolboxEnabled by remember { prefs.toolboxEnabled }
        .collectAsStateWithLifecycle(initialValue = true)
    // 拖动期间的本地顺序：松手才落盘。flow 回流后 `remember(layout)` 的 key 变化，
    // 本地状态自动回到落盘值（开关导致 layout 变化时同样重置）。
    var visible by remember(layout) { mutableStateOf(layout.visible) }
    val listState = rememberLazyListState()
    // 开关落盘前记下锚点与新结构；新结构一组合出来就把视口钉回原处。
    // SideEffect 在组合应用之后、列表重新测量之前跑，requestScrollToItem 才能拦住 LazyList 的 key 跟随。
    var pendingPin by remember { mutableStateOf<PendingPin?>(null) }
    SideEffect {
        val pin = pendingPin ?: return@SideEffect
        if (layout != pin.target) return@SideEffect
        pendingPin = null
        listState.requestScrollToItem(pin.index, pin.offset)
    }

    // 开关一张卡片：先算好落盘后的视口锚点，再写偏好；不主动滚动列表。
    fun setAppVisible(app: SidebarApp, show: Boolean) {
        val before = layoutState
        if (before != null) {
            val after = if (show) before.showing(app) else before.hiding(app)
            pendingPin = PendingPin(
                target = after,
                index = pinnedSidebarIndex(
                    before = before,
                    after = after,
                    moved = app,
                    anchorIndex = listState.firstVisibleItemIndex,
                ),
                offset = listState.firstVisibleItemScrollOffset,
            )
        }
        scope.launch { prefs.setSidebarAppVisible(app, show) }
    }

    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val fromIndex = visible.indexOfFirst { it.id == from.key }
        val toIndex = visible.indexOfFirst { it.id == to.key }
        if (fromIndex >= 0 && toIndex >= 0 && fromIndex != toIndex) {
            visible = visible.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
            haptics.dragTick()
        }
    }

    // 快捷方式（2026-12-29 并入本页）：条目状态在 VM，弹层 / 确认弹窗状态挂在本页
    val shortcutState by shortcutViewModel.settings.collectAsStateWithLifecycle()
    var editingShortcut by remember { mutableStateOf<ShortcutDraft?>(null) }
    var pendingDeleteShortcut by remember { mutableStateOf<ShortcutItem?>(null) }
    var confirmResetShortcuts by remember { mutableStateOf(false) }
    // 就近修正闭环：从今日页 Snackbar 过来时，数据落库后直接展开目标条目；
    // id 失效（条目已删）就安静落在列表页
    var focusConsumed by remember { mutableStateOf(false) }
    LaunchedEffect(focusShortcutId) {
        if (focusShortcutId == null || focusConsumed) return@LaunchedEffect
        val item = shortcutViewModel.findItem(focusShortcutId) ?: return@LaunchedEffect
        focusConsumed = true
        editingShortcut = item.toDraft()
        // 从取快递弹窗 / 今日页 Snackbar 进来时页面停在顶部，看不到「快捷方式」分区：
        // 等侧栏布局真值回流、列表按它量完（隐藏 / 可见数量决定下标），再滚过去。
        // 先弹编辑弹层再滚动——滚动等不到也不挡弹层。
        val loaded = snapshotFlow { layoutState }.first { it != null } ?: return@LaunchedEffect
        // 条目顺序见 sidebarSettingsKeys（与 LazyColumn 的 item 顺序同一份口径）
        val expectedTotal = sidebarSettingsKeys(loaded).size
        snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it == expectedTotal }
        listState.animateScrollToItem(sidebarSettingsShortcutsIndex(loaded))
    }

    SettingsLazyScaffold(
        title = "侧栏",
        onBack = onBack,
        state = listState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
            item(key = KEY_HEADER_VISIBLE) {
                SectionHeader(
                    title = "显示在侧栏",
                    topPadding = 4.dp,
                    bottomPadding = 0.dp,
                    horizontalPadding = 4.dp,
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
                            if (!checked) setAppVisible(app, false)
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
                item(key = KEY_EMPTY_VISIBLE) {
                    Text(
                        text = "全部已隐藏，可在下方重新开启",
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryTextColor(),
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = Motion.reveal(),
                                placementSpec = Motion.state(),
                                fadeOutSpec = Motion.exit(),
                            )
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
            }
            if (layout.hidden.isNotEmpty()) {
                item(key = KEY_HEADER_HIDDEN) {
                    SectionHeader(
                        title = "隐藏的功能",
                        topPadding = 12.dp,
                        bottomPadding = 0.dp,
                        horizontalPadding = 4.dp,
                        modifier = Modifier.animateItem(
                            fadeInSpec = Motion.reveal(),
                            placementSpec = Motion.state(),
                            fadeOutSpec = Motion.exit(),
                        )
                    )
                }
                // 与可见区共用 app.id 作 key：开关后同一张卡跨区移动，animateItem 才播位移
                items(layout.hidden, key = { it.id }) { app ->
                    SidebarAppCard(
                        app = app,
                        checked = false,
                        modifier = Modifier.animateItem(
                            fadeInSpec = Motion.reveal(),
                            placementSpec = Motion.state(),
                            fadeOutSpec = Motion.exit(),
                        ),
                        onCheckedChange = { checked ->
                            if (checked) setAppVisible(app, true)
                        },
                    )
                }
            }
            item(key = KEY_OTHER) {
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
            item(key = KEY_SHORTCUTS) {
                val presets = shortcutState.items.filter { it.presetIndex >= 0 }
                val customs = shortcutState.items.filter { it.presetIndex < 0 }
                val canAdd = shortcutState.items.size < Shortcuts.MAX_COUNT
                SettingsSection(
                    title = "快捷方式",
                    modifier = Modifier
                        .animateItem()
                        .padding(top = 8.dp),
                ) {
                    // 快捷方式只出现在侧栏「取快递」弹窗里（2026-12-30 用户口径）：
                    // 开关文案叫「在侧栏显示」，关掉后侧栏「生活」段的「取快递」行整行不渲染。
                    SettingSwitchRow(
                        title = "在侧栏显示",
                        checked = shortcutState.enabled,
                        onCheckedChange = shortcutViewModel::setEnabled,
                        icon = HugeIcons.Flash,
                        iconTone = SettingIconTone.Orange,
                    )
                    presets.forEachIndexed { index, item ->
                        ShortcutRow(
                            item = item,
                            canMoveUp = index > 0,
                            canMoveDown = index < presets.lastIndex,
                            onMove = { delta -> shortcutViewModel.move(item.id, delta) },
                            onEdit = { editingShortcut = item.toDraft() },
                        )
                    }
                    customs.forEachIndexed { index, item ->
                        ShortcutRow(
                            item = item,
                            canMoveUp = index > 0,
                            canMoveDown = index < customs.lastIndex,
                            onMove = { delta -> shortcutViewModel.move(item.id, delta) },
                            onEdit = { editingShortcut = item.toDraft() },
                        )
                    }
                    SettingItem(
                        title = "添加快捷方式",
                        subtitle = "打开 App · 直达页面 · 打开链接",
                        icon = HugeIcons.Add01,
                        enabled = canAdd,
                        value = if (canAdd) null else "已达上限",
                        onClick = if (canAdd) {
                            { editingShortcut = ShortcutDraft() }
                        } else {
                            null
                        },
                    )
                }
            }
            item(key = KEY_SHORTCUTS_RESET) {
                SettingsSection(
                    title = "重置",
                    modifier = Modifier
                        .animateItem()
                        .padding(top = 8.dp),
                ) {
                    SettingItem(
                        title = "恢复全部默认",
                        icon = HugeIcons.RefreshCcw,
                        onClick = { confirmResetShortcuts = true },
                    )
                }
            }
    }

    editingShortcut?.let { draft ->
        ShortcutEditSheet(
            draft = draft,
            onDismiss = { editingShortcut = null },
            onSave = { item ->
                shortcutViewModel.upsert(item)
                editingShortcut = null
            },
            onTest = { item ->
                // 测试不落盘：用当前表单值直接拉起，结果与今日页同一执行层。
                // 结果作为行内反馈回给弹层（弹层不关，续测下一个配置时旧结果被覆盖）
                ShortcutLauncher.launch(context, item)?.let {
                    NoticeFeedback(it, NoticeTone.Error)
                } ?: NoticeFeedback("已启动「${item.name}」", NoticeTone.Success)
            },
            onResetConfirmed = if (draft.presetIndex >= 0 && draft.id != null) {
                {
                    shortcutViewModel.resetPreset(draft.presetIndex)
                    editingShortcut = null
                }
            } else {
                null
            },
            onDelete = if (draft.presetIndex < 0 && draft.id != null) {
                { pendingDeleteShortcut = draft.toItem() }
            } else {
                null
            },
        )
    }

    pendingDeleteShortcut?.let { item ->
        AppConfirmDialog(
            title = "删除快捷方式",
            message = "删除「${item.name}」？此操作不可撤销。",
            confirmLabel = "删除",
            danger = true,
            onConfirm = {
                shortcutViewModel.remove(item.id)
                editingShortcut = null
                pendingDeleteShortcut = null
            },
            onDismiss = { pendingDeleteShortcut = null },
        )
    }

    if (confirmResetShortcuts) {
        AppConfirmDialog(
            title = "恢复全部默认",
            message = "所有快捷方式将恢复为 3 条预设，自定义条目会被移除，今日页开关重新打开。",
            confirmLabel = "恢复",
            // 覆盖用户自己排过的整组快捷方式，属「真会丢数据」
            danger = true,
            onConfirm = {
                shortcutViewModel.resetAll()
                confirmResetShortcuts = false
            },
            onDismiss = { confirmResetShortcuts = false },
        )
    }
}

/** 开关卡片后要钉回的视口位置：等 [target] 结构真的组合出来再应用（见上方 SideEffect）。 */
private data class PendingPin(
    val target: SidebarLayout,
    val index: Int,
    val offset: Int,
)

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
            // 默认主题拖动中抬到 surfaceContainerHigh（与 AppCard.highlighted 同一档）：
            // 旧写法叠主色 10% 在白底上是半透明粉卡，字发灰、像坏掉的卡（2026-12-30 用户反馈）
            dragging -> MaterialTheme.colorScheme.surfaceContainerHigh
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
    // 默认主题的投影是深色扩散，8dp 在浅底上像一块脏影子；抬 3dp 够看出「拿起来了」
    val elevation by animateDpAsState(
        targetValue = if (dragging) {
            if (apple) 8.dp else 3.dp
        } else {
            0.dp
        },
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

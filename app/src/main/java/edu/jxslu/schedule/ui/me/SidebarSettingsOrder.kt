package edu.jxslu.schedule.ui.me

import edu.jxslu.schedule.domain.SidebarApp
import edu.jxslu.schedule.domain.SidebarLayout

/**
 * 侧栏设置页（设置 → 外观与功能 → 侧栏）的列表项顺序与「开关后视口停在哪」的计算。
 *
 * 为什么单独拿出来：LazyColumn 默认拿「视口首项的 key」当滚动锚点。可见区与隐藏区的卡片
 * 共用一个 key（[SidebarApp.id]）之后，被开关的卡片跨区移动时若正好是视口首项，
 * 列表会跟着 key 滚到新区域（用户报的「卡片直接跳到隐藏的功能区域」）。
 * 这里把新结构下视口该停在哪一项算成纯函数，开关落盘后由 `requestScrollToItem` 钉回去。
 */

/** 列表项 key 的完整顺序，必须与 SidebarSettingsScreen 里 LazyColumn 的 item 顺序一致。 */
internal fun sidebarSettingsKeys(layout: SidebarLayout): List<Any> = buildList {
    add(KEY_HEADER_VISIBLE)
    layout.visible.forEach { add(it.id) }
    if (layout.visible.isEmpty()) add(KEY_EMPTY_VISIBLE)
    if (layout.hidden.isNotEmpty()) {
        add(KEY_HEADER_HIDDEN)
        layout.hidden.forEach { add(it.id) }
    }
    add(KEY_OTHER)
    add(KEY_SHORTCUTS)
    add(KEY_SHORTCUTS_RESET)
}

/** 「快捷方式」分区在列表里的下标（进页带 focusItemId 时要滚到它）。 */
internal fun sidebarSettingsShortcutsIndex(layout: SidebarLayout): Int =
    sidebarSettingsKeys(layout).indexOf(KEY_SHORTCUTS)

/**
 * 开关 [moved] 后视口要钉住的项下标（像素偏移沿用开关前首项的偏移）。
 *
 * - 锚点不是被移动的卡片、且新结构里还在：跟着锚点 key 走——它的下标可能变了，但屏幕上的内容不动；
 * - 锚点就是被移动的卡片，或锚点所在的标题 / 空态随这次开关消失：原地保留原下标，
 *   让后面顶上来的项接住视口（视口不跟着卡片跨区）。
 */
internal fun pinnedSidebarIndex(
    before: SidebarLayout,
    after: SidebarLayout,
    moved: SidebarApp,
    anchorIndex: Int,
): Int {
    val oldKeys = sidebarSettingsKeys(before)
    val newKeys = sidebarSettingsKeys(after)
    val anchorKey = oldKeys.getOrNull(anchorIndex)
    if (anchorKey != null && anchorKey != moved.id) {
        val index = newKeys.indexOf(anchorKey)
        if (index >= 0) return index
    }
    return anchorIndex.coerceIn(0, (newKeys.size - 1).coerceAtLeast(0))
}

internal const val KEY_HEADER_VISIBLE = "header-visible"
internal const val KEY_EMPTY_VISIBLE = "empty-visible"
internal const val KEY_HEADER_HIDDEN = "header-hidden"
internal const val KEY_OTHER = "other"
internal const val KEY_SHORTCUTS = "shortcuts"
internal const val KEY_SHORTCUTS_RESET = "shortcuts-reset"

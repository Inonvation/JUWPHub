package edu.jxslu.schedule.data.prefs

import androidx.datastore.preferences.core.edit
import edu.jxslu.schedule.domain.SidebarApp
import edu.jxslu.schedule.domain.SidebarLayout
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 侧栏第三方应用的顺序与显示偏好（DESIGN §3.1 侧栏设置）：从 [DisplayPrefsStore] 拆出。
 *
 * 两个键：`sidebar_app_order`（只存可见应用的顺序，逗号分隔 id）+ `sidebar_app_hidden`（隐藏集合）。
 * 键缺省 = 全部显示、默认顺序。写入口一律在 `edit {}` 事务里读-改-写：顺序与隐藏同时落盘，
 * 连点开关不会拿旧快照覆盖新值（拖动松手与开关各写一次，读-改-写在事务内完成）。
 */

/** 侧栏布局：可见区顺序 + 隐藏区。缺省全开、声明顺序。 */
val DisplayPrefsStore.sidebarLayout: Flow<SidebarLayout>
    get() = cachedFlow("sidebarLayout") {
        context.displayDataStore.data.map { p ->
            SidebarLayout.normalize(
                orderIds = decodeSidebarOrder(p[KEY_SIDEBAR_APP_ORDER]),
                hiddenIds = p[KEY_SIDEBAR_APP_HIDDEN].orEmpty(),
            )
        }.distinctUntilChanged()
    }

/** 拖动松手后把可见区的新顺序整体落盘（一次事务；可见集合不变，只是排列变化）。 */
suspend fun DisplayPrefsStore.setSidebarOrder(visible: List<SidebarApp>) {
    updateSidebarLayout { it.copy(visible = visible) }
}

/** 开关某个应用在侧栏的显示：关 → 隐藏区；开 → 追加到可见区最底部。 */
suspend fun DisplayPrefsStore.setSidebarAppVisible(app: SidebarApp, visible: Boolean) {
    updateSidebarLayout { if (visible) it.showing(app) else it.hiding(app) }
}

private suspend fun DisplayPrefsStore.updateSidebarLayout(transform: (SidebarLayout) -> SidebarLayout) {
    context.displayDataStore.edit { p ->
        val current = SidebarLayout.normalize(
            orderIds = decodeSidebarOrder(p[KEY_SIDEBAR_APP_ORDER]),
            hiddenIds = p[KEY_SIDEBAR_APP_HIDDEN].orEmpty(),
        )
        val next = transform(current)
        if (next == current) return@edit
        p[KEY_SIDEBAR_APP_ORDER] = next.orderIds.joinToString(",")
        p[KEY_SIDEBAR_APP_HIDDEN] = next.hiddenIds
    }
}

private fun decodeSidebarOrder(raw: String?): List<String> =
    raw.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

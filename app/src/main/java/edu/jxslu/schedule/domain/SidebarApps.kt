package edu.jxslu.schedule.domain

/**
 * 侧栏「江水生活」段里可排序、可隐藏的第三方应用（设置 → 侧栏）。
 *
 * [id] 是落盘键：改名、调序都不影响已存偏好。新增应用只在末尾追加一项，
 * [SidebarLayout.normalize] 会把它补到可见区末尾（默认开启），老用户升级后不会少一张卡。
 * 一卡通账号不在其中：它是学校服务，固定在段首，不参与排序和隐藏。
 */
enum class SidebarApp(val id: String, val label: String) {
    KQCX("kqcx", "快趣出行"),
    PANG_GUAI("pangguai", "胖乖生活"),
    QZXY("qzxy", "趣智校园"),
    UJING("ujing", "U净"),
    WENQU("wenqu", "问渠 · 志愿服务"),
}

/**
 * 侧栏卡片布局：可见区（可拖动排序）+ 隐藏区。
 *
 * 两个区互斥：一个应用只会在其中一边。隐藏区按声明顺序排，不保留隐藏前的位置——
 * 重新开启时一律追加到可见区最底部（设置 → 侧栏 的既定口径）。
 */
data class SidebarLayout(
    val visible: List<SidebarApp>,
    val hidden: List<SidebarApp>,
) {
    /** 可见区顺序调整；越界或原地不动时原样返回（拖动库在边界会多回调一次）。 */
    fun moved(from: Int, to: Int): SidebarLayout {
        if (from == to || from !in visible.indices || to !in visible.indices) return this
        val next = visible.toMutableList()
        next.add(to, next.removeAt(from))
        return copy(visible = next)
    }

    /** 关闭显示：从可见区移除，落入隐藏区。已经隐藏时原样返回。 */
    fun hiding(app: SidebarApp): SidebarLayout {
        if (app in hidden || app !in visible) return this
        return SidebarLayout(
            visible = visible.filterNot { it == app },
            hidden = SidebarApp.entries.filter { it == app || it in hidden },
        )
    }

    /** 重新开启：从隐藏区移除，追加到可见区最底部。已经可见时原样返回。 */
    fun showing(app: SidebarApp): SidebarLayout {
        if (app !in hidden) return this
        return SidebarLayout(
            visible = visible + app,
            hidden = hidden.filterNot { it == app },
        )
    }

    /** 落盘的可见顺序（只存 id）。 */
    val orderIds: List<String> get() = visible.map { it.id }

    /** 落盘的隐藏集合（只存 id）。 */
    val hiddenIds: Set<String> get() = hidden.map { it.id }.toSet()

    companion object {
        /** 首次安装 / 键缺失：全部开启，按声明顺序。 */
        val Default: SidebarLayout = normalize(emptyList(), emptySet())

        /**
         * 把落盘的 (可见顺序, 隐藏集合) 归一到合法布局：
         * - 未知 id 丢弃（应用被删 / 手改脏数据）；
         * - 重复 id 只留第一次；
         * - 同时出现在两边的以可见为准（写入口一次事务落两键，正常不会出现）；
         * - 两边都没有的 id（新版本新增的应用）追加到可见区末尾，默认开启。
         */
        fun normalize(orderIds: List<String>, hiddenIds: Set<String>): SidebarLayout {
            val byId = SidebarApp.entries.associateBy { it.id }
            val visible = orderIds.mapNotNull { byId[it] }.distinctBy { it.id }
            val visibleIds = visible.map { it.id }.toSet()
            val hidden = SidebarApp.entries.filter { it.id in hiddenIds && it.id !in visibleIds }
            val hiddenIds2 = hidden.map { it.id }.toSet()
            val fresh = SidebarApp.entries.filter { it.id !in visibleIds && it.id !in hiddenIds2 }
            return SidebarLayout(visible = visible + fresh, hidden = hidden)
        }
    }
}

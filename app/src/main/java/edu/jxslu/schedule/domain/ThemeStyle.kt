package edu.jxslu.schedule.domain

/**
 * 主题风格（2026-12-17）。与 [ThemeMode]（深浅色）/ [ThemePalette]（配色）正交：
 * - [Default]：原有 Material3 观感，默认值；
 * - [Apple]：苹果风皮肤，由 `JuwRoot` 包住全部窗口；公共卡片、设置分组、二级页顶栏与
 *   底部导航栏按苹果风渲染，尚未单独改造的业务页面先继承苹果配色与圆角。
 *
 * [id] 是落盘稳定标识，只增不改；颜色与圆角在 `ui/theme/apple/`。
 * 2026-12-25 起切换后**重启生效**（外观页提示「已保存，重启应用后生效」），进程内由
 * `effectiveThemeStyleBlocking()` 冻结。
 */
enum class ThemeStyle(val id: String, val label: String) {
    Default("default", "默认主题"),
    Apple("apple", "苹果风"),
    ;

    companion object {
        /** 未知值一律退回默认主题，不让脏数据改变既有观感。 */
        fun fromId(id: String?): ThemeStyle = entries.firstOrNull { it.id == id } ?: Default
    }
}

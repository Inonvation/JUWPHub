package edu.jxslu.schedule.ui.theme.apple

/**
 * 苹果风组件动效起步值；默认主题仍只用 [edu.jxslu.schedule.ui.theme.Motion]。
 * 参数最终以真机对照调校，不在调用点另写散落常量。
 */
internal object AppleMotion {
    const val PressInMillis = 90
    const val PressOutMillis = 160

    /** 开关/分段选择：小过冲弹簧（response ≈ 0.28s）。 */
    const val ToggleStiffness = 500f
    const val ToggleDampingRatio = 0.85f
}

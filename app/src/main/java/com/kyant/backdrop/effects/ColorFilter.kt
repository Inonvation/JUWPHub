package com.kyant.backdrop.effects

import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.os.Build
import com.kyant.backdrop.BackdropEffectScope

/**
 * 提高饱和度（1.5×）的 vibrancy，让玻璃底下的页面颜色不被 40% 深色 tint 压灰。
 * 原库其它滤镜（opacity / colorControls / exposureAdjustment / gammaAdjustment）未使用，已裁掉。
 */
fun BackdropEffectScope.vibrancy() {
    colorFilter(VibrantColorFilter)
}

private fun BackdropEffectScope.colorFilter(filter: ColorFilter) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val currentEffect = renderEffect
    renderEffect =
        if (currentEffect != null) {
            RenderEffect.createColorFilterEffect(filter, currentEffect)
        } else {
            RenderEffect.createColorFilterEffect(filter)
        }
}

private val VibrantColorFilter: ColorFilter = run {
    val saturation = 1.5f
    val invSat = 1f - saturation
    val r = 0.213f * invSat
    val g = 0.715f * invSat
    val b = 0.072f * invSat
    val colorMatrix = ColorMatrix(
        floatArrayOf(
            r + saturation, g, b, 0f, 0f,
            r, g + saturation, b, 0f, 0f,
            r, g, b + saturation, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    ColorMatrixColorFilter(colorMatrix)
}

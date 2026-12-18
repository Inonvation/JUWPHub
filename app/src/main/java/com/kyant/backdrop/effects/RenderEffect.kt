package com.kyant.backdrop.effects

import android.graphics.RenderEffect
import android.os.Build
import com.kyant.backdrop.BackdropEffectScope

/** 把新的 RenderEffect 串到已有链上（先应用新效果，再应用 currentEffect）。 */
fun BackdropEffectScope.effect(effect: RenderEffect) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val currentEffect = renderEffect
    renderEffect =
        if (currentEffect != null) {
            RenderEffect.createChainEffect(effect, currentEffect)
        } else {
            effect
        }
}

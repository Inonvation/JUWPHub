package edu.jxslu.schedule.ui.theme.apple

import androidx.compose.ui.graphics.Color
import edu.jxslu.schedule.domain.ThemePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 苹果风语义 token 与材质档位的纯逻辑契约。
 * 颜色只验证角色边界，真机观感仍由界面验收；材质档位要钉住旧系统绝不裸出透明底。
 */
class AppleThemeTokensTest {

    @Test
    fun `系统语义色在浅色与深色下各自独立`() {
        val light = appleColors(dark = false)
        val dark = appleColors(dark = true)

        assertEquals(Color(0xFF007AFF), light.tint)
        assertEquals(Color(0xFF0A84FF), dark.tint)
        assertEquals(Color(0xFF34C759), light.switchOn)
        assertEquals(Color(0xFF30D158), dark.switchOn)
        assertEquals(Color(0xFFFF9500), light.warning)
        assertEquals(Color(0xFFFF9F0A), dark.warning)
        assertEquals(Color(0xFFFF3B30), light.destructive)
        assertEquals(Color(0xFFFF453A), dark.destructive)
        assertEquals(Color(0xFFF2F2F7), light.groupedBackground)
        assertEquals(Color(0xFF000000), dark.groupedBackground)
    }

    @Test
    fun `材质档位按 SDK 与省电低内存降级`() {
        assertEquals(AppleMaterialTier.Opaque, appleMaterialTier(30, powerSave = false, lowRam = false))
        assertEquals(AppleMaterialTier.BlurOnly, appleMaterialTier(31, powerSave = false, lowRam = false))
        assertEquals(AppleMaterialTier.BlurOnly, appleMaterialTier(32, powerSave = false, lowRam = false))
        assertEquals(AppleMaterialTier.Full, appleMaterialTier(33, powerSave = false, lowRam = false))

        assertEquals(AppleMaterialTier.Opaque, appleMaterialTier(36, powerSave = true, lowRam = false))
        assertEquals(AppleMaterialTier.Opaque, appleMaterialTier(36, powerSave = false, lowRam = true))
    }

    @Test
    fun `降级材质必须足够不透明且保留原玻璃色`() {
        listOf(false, true).forEach { dark ->
            val colors = appleColors(dark)
            assertEquals(0.40f, colors.glassTint.alpha, 0.0001f)
            assertTrue(colors.glassFallback.alpha >= 0.94f)
            assertEquals(colors.tint, appleAccent(ThemePalette.SkyBlue, dark))
            assertEquals(colors.switchOn, AppleStyle.positive(dark))
        }
    }

    @Test
    fun `小尺寸玻璃控件的表面色浅深各自独立`() {
        val light = appleColors(dark = false)
        val dark = appleColors(dark = true)
        // 返回圆钮玻璃表面：浅色偏白半透、深色只叠很淡的白（2026-12-25 液态玻璃返回钮/开关）。
        // Color 的 alpha 以 8 位存储（0.66 → 168/255 ≈ 0.6588），容差放到 0.01。
        assertEquals(0.66f, light.glassSurface.alpha, 0.01f)
        assertEquals(0.10f, dark.glassSurface.alpha, 0.01f)
        assertTrue(light.glassSurface.alpha > dark.glassSurface.alpha)
    }
}

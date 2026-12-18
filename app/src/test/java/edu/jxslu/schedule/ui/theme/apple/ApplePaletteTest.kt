package edu.jxslu.schedule.ui.theme.apple

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 苹果风配色契约：中性色负责内容与控件，系统蓝只做少量选中强调，开关用系统绿。
 *
 * 这里钉住的是角色边界，不是某个色号的审美：一旦有人把 `primary` 改回蓝 / 紫，
 * 全 App 的正文、图标和 Material 控件会再次被一起染色，测试会直接失败。
 */
class ApplePaletteTest {

    private fun ratio(a: Color, b: Color): Double {
        val l1 = a.luminance().toDouble()
        val l2 = b.luminance().toDouble()
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    private fun isNeutral(color: Color): Boolean {
        val channels = listOf(color.red, color.green, color.blue)
        return channels.max() - channels.min() < 0.03f
    }

    @Test
    fun `苹果主题的 primary secondary tertiary 全是中性灰阶`() {
        listOf(false, true).forEach { dark ->
            val s = appleColorScheme(dark)
            listOf(
                "primary" to s.primary,
                "onPrimary" to s.onPrimary,
                "primaryContainer" to s.primaryContainer,
                "onPrimaryContainer" to s.onPrimaryContainer,
                "secondary" to s.secondary,
                "onSecondary" to s.onSecondary,
                "secondaryContainer" to s.secondaryContainer,
                "onSecondaryContainer" to s.onSecondaryContainer,
                "tertiary" to s.tertiary,
                "onTertiary" to s.onTertiary,
                "tertiaryContainer" to s.tertiaryContainer,
                "onTertiaryContainer" to s.onTertiaryContainer,
                "inversePrimary" to s.inversePrimary,
            ).forEach { (name, color) ->
                assertTrue("dark=$dark 的 $name 不应带色相：$color", isNeutral(color))
            }
        }
    }

    @Test
    fun `强调蓝与开关绿独立于 M3 主色`() {
        assertEquals(Color(0xFF007AFF), AppleStyle.accent(dark = false))
        assertEquals(Color(0xFF0A84FF), AppleStyle.accent(dark = true))
        assertEquals(Color(0xFF34C759), AppleStyle.positive(dark = false))
        assertEquals(Color(0xFF30D158), AppleStyle.positive(dark = true))

        listOf(false, true).forEach { dark ->
            val accent = AppleStyle.accent(dark)
            val positive = AppleStyle.positive(dark)
            assertTrue("dark=$dark 的强调蓝应偏蓝", accent.blue > accent.red)
            assertTrue("dark=$dark 的开关绿应偏绿", positive.green > positive.red && positive.green > positive.blue)
            assertTrue("强调蓝不能回流为 primary", accent != appleColorScheme(dark).primary)
            assertTrue("开关绿不能回流为 primary", positive != appleColorScheme(dark).primary)
        }
    }

    @Test
    fun `中性前景在主要底色上的对比度不低于 4_5`() {
        listOf(false, true).forEach { dark ->
            val s = appleColorScheme(dark)
            listOf(
                "onPrimary/primary" to (s.onPrimary to s.primary),
                "onPrimaryContainer/primaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
                "onSecondary/secondary" to (s.onSecondary to s.secondary),
                "onTertiary/tertiary" to (s.onTertiary to s.tertiary),
                "onSurface/surface" to (s.onSurface to s.surface),
                "onBackground/background" to (s.onBackground to s.background),
                "onSurfaceVariant/surface" to (s.onSurfaceVariant to s.surface),
            ).forEach { (name, pair) ->
                val actual = ratio(pair.first, pair.second)
                assertTrue(
                    "dark=$dark $name 对比度 ${"%.2f".format(actual)} 低于 4.5",
                    actual >= 4.5,
                )
            }
        }
    }
}

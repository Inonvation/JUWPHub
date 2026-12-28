package edu.jxslu.schedule.ui.theme.apple

import org.junit.Assert.assertEquals
import org.junit.Test

class AppleGlassPolicyTest {

    @Test
    fun android13Plus_usesUserSettings() {
        val policy = appleGlassPolicy(
            shaderEffectsSupported = true,
            liquidGlassEnabled = true,
            reduceTransparency = false,
        )
        assertEquals(true, policy.liquidGlassEnabled)
        assertEquals(false, policy.reduceTransparency)
    }

    @Test
    fun android13Plus_respectsReduceTransparency() {
        val policy = appleGlassPolicy(
            shaderEffectsSupported = true,
            liquidGlassEnabled = true,
            reduceTransparency = true,
        )
        assertEquals(true, policy.liquidGlassEnabled)
        assertEquals(true, policy.reduceTransparency)
    }

    @Test
    fun android12_forcesGlassOffAndReduceTransparencyOn() {
        val policy = appleGlassPolicy(
            shaderEffectsSupported = false,
            liquidGlassEnabled = true,
            reduceTransparency = false,
        )
        assertEquals(false, policy.liquidGlassEnabled)
        assertEquals(true, policy.reduceTransparency)
    }

    @Test
    fun android12_evenIfUserDisabledGlass_stillReducesTransparency() {
        val policy = appleGlassPolicy(
            shaderEffectsSupported = false,
            liquidGlassEnabled = false,
            reduceTransparency = false,
        )
        assertEquals(false, policy.liquidGlassEnabled)
        assertEquals(true, policy.reduceTransparency)
    }
}

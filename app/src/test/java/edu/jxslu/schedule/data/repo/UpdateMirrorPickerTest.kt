package edu.jxslu.schedule.data.repo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 镜像测速结果的择优规则（[pickFastestMirror]）。 */
class UpdateMirrorPickerTest {

    @Test
    fun `按字节每秒挑最快而不是清单顺序`() {
        val picked = pickFastestMirror(
            listOf(
                MirrorSpeed("https://slow.example/", bytes = 150_000, elapsedMillis = 3_000),
                MirrorSpeed("https://fast.example/", bytes = 262_144, elapsedMillis = 200),
                MirrorSpeed("https://mid.example/", bytes = 262_144, elapsedMillis = 1_500),
            ),
        )
        assertEquals("https://fast.example/", picked)
    }

    @Test
    fun `速度相同取清单靠前的_没有候选返回null`() {
        assertEquals(
            "https://first.example/",
            pickFastestMirror(
                listOf(
                    MirrorSpeed("https://first.example/", bytes = 100_000, elapsedMillis = 1_000),
                    MirrorSpeed("https://second.example/", bytes = 100_000, elapsedMillis = 1_000),
                ),
            ),
        )
        assertNull(pickFastestMirror(emptyList()))
    }

    @Test
    fun `耗时为0按1毫秒算不除零`() {
        assertEquals(
            "https://zero.example/",
            pickFastestMirror(listOf(MirrorSpeed("https://zero.example/", bytes = 1_000, elapsedMillis = 0))),
        )
    }
}

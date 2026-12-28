package edu.jxslu.schedule.ui.theme.apple

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * 钉住 HugeIcons -> SF Symbols 映射表：数量、名字格式、去重后的符号数，以及打包资产里真的含这些名字。
 *
 * 资产侧（app/src/main/assets/glasmio/sfcompose）由 scripts/trim-sf-symbols.ps1 按 scripts/sf-symbols-map.tsv 裁出；
 * 改映射不重跑脚本时 SfIcon 解析不到会静默回退成 HugeIcons 矢量（不崩，只是苹果风少了 SF 图标），
 * 所以这里直接对打包的 index.sfc / names.sfc 做覆盖校验。
 */
class AppleSymbolNamesTest {
    @Test
    fun coversEveryHugeIconsName() {
        assertEquals(171, AppleSymbolNames.size)
    }

    @Test
    fun valuesAreCanonicalSfNames() {
        val pattern = Regex("[a-z][a-z0-9.]*")
        AppleSymbolNames.forEach { (huge, sf) ->
            assertTrue("HugeIcons 名不像 HugeIcons：$huge", huge.matches(Regex("[A-Z][A-Za-z0-9]*")))
            assertTrue("SF 名格式不对：$huge -> $sf", sf.matches(pattern))
        }
    }

    @Test
    fun distinctSymbolCountMatchesTrimmedAssets() {
        assertEquals(145, AppleSymbolNames.values.toSet().size)
    }

    @Test
    fun everyMappedSymbolExistsInPackagedAssets() {
        val dir = listOf(
            File("src/main/assets/glasmio/sfcompose"),
            File("app/src/main/assets/glasmio/sfcompose"),
        ).firstOrNull { it.isDirectory }
        assertNotNull("找不到 app/src/main/assets/glasmio/sfcompose", dir)
        val index = readGzipLines(File(dir, "index.sfc"))
        assertEquals("index.sfc 头不是 GSFC1", "GSFC1", index.first())
        val payloads = index.drop(1).map { it.substringBefore('\t') }.toSet()
        val names = readGzipLines(File(dir, "names.sfc"))
            .filter { it.isNotBlank() && !it.contains('\t') }
            .toSet()
        val missing = AppleSymbolNames.values.toSet().filter { "symbols/$it.json" !in payloads || it !in names }
        assertTrue("资产里缺这些 SF 符号（改映射后重跑 scripts/trim-sf-symbols.ps1）: $missing", missing.isEmpty())
        val shards = index.drop(1).map { it.split('\t')[1] }.toSet()
        assertEquals("index.sfc 只应引用裁剪出的 73.sfc", setOf("73"), shards)
        assertTrue("缺 73.sfc", File(dir, "73.sfc").isFile)
    }

    private fun readGzipLines(file: File): List<String> =
        GZIPInputStream(file.inputStream()).bufferedReader(Charsets.UTF_8).useLines { it.toList() }
}

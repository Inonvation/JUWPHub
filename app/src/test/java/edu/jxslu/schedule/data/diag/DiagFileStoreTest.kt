package edu.jxslu.schedule.data.diag

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 诊断日志落盘、滚动与清理（DESIGN §4.55）。 */
class DiagFileStoreTest {

    private fun tempDir(): File = Files.createTempDirectory("diag-test").toFile()

    @Test
    fun append_writesOneLinePerEvent() {
        val dir = tempDir()
        val store = DiagFileStore(dir)
        assertTrue(store.append("{\"a\":1}"))
        assertTrue(store.append("{\"a\":2}"))
        val lines = store.files().single().readLines()
        assertEquals(listOf("{\"a\":1}", "{\"a\":2}"), lines)
    }

    @Test
    fun append_rotatesWhenFileTooLarge() {
        val dir = tempDir()
        val store = DiagFileStore(dir, maxFileBytes = 20, maxFiles = 5)
        repeat(5) { store.append("0123456789") }
        assertTrue("应滚动出多个文件", store.files().size > 1)
        assertTrue(store.files().all { it.length() <= 20 })
    }

    @Test
    fun append_prunesOldestFilesBeyondLimit() {
        val dir = tempDir()
        val store = DiagFileStore(dir, maxFileBytes = 10, maxFiles = 3)
        repeat(10) { store.append("0123456789") }
        assertEquals(3, store.files().size)
    }

    @Test
    fun tail_returnsNewestLinesInOrder() {
        val dir = tempDir()
        val store = DiagFileStore(dir, maxFileBytes = 10, maxFiles = 10)
        repeat(6) { store.append("line$it") }
        assertEquals(listOf("line3", "line4", "line5"), store.tail(3))
        assertEquals(6, store.tail(100).size)
    }

    /** 同一毫秒内滚动出的多个文件必须仍按文件名排序为写入顺序（CI 上 6 次追加同毫秒，曾因此错序）。 */
    @Test
    fun tail_sameMillisecondRotationsStayInOrder() {
        val dir = tempDir()
        val store = DiagFileStore(dir, maxFileBytes = 10, maxFiles = 10, now = { 1_700_000_000_000L })
        repeat(6) { store.append("line$it") }
        assertEquals(6, store.files().size)
        assertEquals(listOf("line3", "line4", "line5"), store.tail(3))
    }

    @Test
    fun clear_removesAllLogFiles() {
        val dir = tempDir()
        val store = DiagFileStore(dir)
        repeat(3) { store.append("x") }
        val removed = store.clear()
        assertEquals(1, removed)
        assertTrue(store.files().isEmpty())
    }
}

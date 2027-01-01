package edu.jxslu.schedule.data.diag

import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 诊断日志的落盘与滚动（DESIGN §4.55）。
 *
 * 目录下按时间命名 `diag-yyyyMMdd-HHmmss.SSS~000.jsonl`（同毫秒内多次滚动用 `~` 加三位序号：
 * `~` 排在 `.` 之后，按文件名排序仍是写入顺序，旧命名的 `diag-….jsonl` 也排在前面），
 * 单文件超过 [maxFileBytes] 换新文件，
 * 总数超过 [maxFiles] 删最旧的。纯 JVM，单测直接指到临时目录。
 *
 * 追加失败一律吞掉：诊断日志不能反过来改变业务控制流。
 */
class DiagFileStore(
    private val dir: File,
    private val maxFileBytes: Long = MAX_FILE_BYTES,
    private val maxFiles: Int = MAX_FILES,
    private val now: () -> Long = System::currentTimeMillis,
) {

    /** 追加一行；写盘失败返回 false（调用方不处理）。 */
    @Synchronized
    fun append(line: String): Boolean {
        val payload = (line + "\n").toByteArray(Charsets.UTF_8)
        return runCatching {
            if (!dir.exists()) dir.mkdirs()
            var target = latestFile()
            if (target != null && target.length() + payload.size > maxFileBytes) target = null
            if (target == null) target = newFile()
            FileOutputStream(target, true).use { it.write(payload) }
            prune(keep = target)
            true
        }.getOrDefault(false)
    }

    fun files(): List<File> =
        dir.listFiles()?.filter { it.isFile && it.name.endsWith(SUFFIX) }?.sortedBy { it.name }.orEmpty()

    fun totalBytes(): Long = files().sumOf { it.length() }

    /** 最新的 [limit] 行（按时间从旧到新）；跨文件倒着凑，设置页的「最近日志」看它。 */
    @Synchronized
    fun tail(limit: Int): List<String> {
        if (limit <= 0) return emptyList()
        val out = ArrayDeque<String>()
        for (file in files().asReversed()) {
            val lines = runCatching { file.readLines() }.getOrNull() ?: continue
            for (line in lines.asReversed()) {
                out.addFirst(line)
                if (out.size >= limit) return out.toList()
            }
        }
        return out.toList()
    }

    /** 删除全部日志文件，返回删掉的文件数。 */
    @Synchronized
    fun clear(): Int {
        val all = files()
        all.forEach { runCatching { it.delete() } }
        return all.size
    }

    private fun latestFile(): File? = files().lastOrNull()

    private fun newFile(): File {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss.SSS", Locale.ROOT).format(Date(now()))
        var n = 0
        var file = File(dir, "diag-$stamp~${String.format(Locale.ROOT, "%03d", n)}$SUFFIX")
        while (file.exists()) {
            n++
            file = File(dir, "diag-$stamp~${String.format(Locale.ROOT, "%03d", n)}$SUFFIX")
        }
        return file
    }

    private fun prune(keep: File) {
        val all = files()
        if (all.size <= maxFiles) return
        all.filterNot { it == keep }.dropLast(maxFiles - 1).forEach { runCatching { it.delete() } }
    }

    companion object {
        const val SUFFIX = ".jsonl"
        const val MAX_FILE_BYTES = 2L * 1024 * 1024
        const val MAX_FILES = 5
    }
}

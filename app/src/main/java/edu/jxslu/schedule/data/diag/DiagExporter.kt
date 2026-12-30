package edu.jxslu.schedule.data.diag

import android.content.Context
import android.os.Build
import edu.jxslu.schedule.BuildConfig
import edu.jxslu.schedule.data.repo.CrashReporter
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 诊断日志导出（DESIGN §4.55）：把 `filesDir/diag/` 的日志与 `filesDir/crash/` 的崩溃记录
 * 打成一个 zip 放进 `cacheDir/diag_share/`，由设置页经 FileProvider 分享出去。
 *
 * 只读本机文件、不联网；每次导出先清掉上一次的临时 zip，只留最新一份。
 */
object DiagExporter {

    private const val EXPORT_DIR = "diag_share"

    /** 打包并返回 zip；没有任何可导出内容时返回 null。 */
    fun export(context: Context): File? {
        val app = context.applicationContext
        val logFiles = DiagLog.logDir(app).listFiles()
            ?.filter { it.isFile && it.name.endsWith(DiagFileStore.SUFFIX) }
            ?.sortedBy { it.name }
            .orEmpty()
        val crashFiles = CrashReporter.listFiles(app)
        if (logFiles.isEmpty() && crashFiles.isEmpty()) return null
        val dir = File(app.cacheDir, EXPORT_DIR).apply { mkdirs() }
        dir.listFiles()?.forEach { runCatching { it.delete() } }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        val zip = File(dir, "JUWPHub-diag-$stamp.zip")
        ZipOutputStream(BufferedOutputStream(FileOutputStream(zip))).use { out ->
            fun add(name: String, file: File) {
                out.putNextEntry(ZipEntry(name))
                file.inputStream().use { it.copyTo(out) }
                out.closeEntry()
            }
            val meta = buildString {
                appendLine("JUWPHub 诊断日志导出")
                appendLine("time: ${Date()}")
                appendLine("version: ${BuildConfig.VERSION_NAME}")
                appendLine("package: ${app.packageName}")
                appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}")
                appendLine("android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                appendLine("logFiles: ${logFiles.size}")
                appendLine("crashFiles: ${crashFiles.size}")
            }
            out.putNextEntry(ZipEntry("meta.txt"))
            out.write(meta.toByteArray(Charsets.UTF_8))
            out.closeEntry()
            logFiles.forEach { add("logs/${it.name}", it) }
            crashFiles.forEach { add("crash/${it.name}", it) }
        }
        return zip
    }
}

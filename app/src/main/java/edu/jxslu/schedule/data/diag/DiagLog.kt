package edu.jxslu.schedule.data.diag

import android.content.Context
import edu.jxslu.schedule.BuildConfig
import java.io.File
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * 诊断日志开关与写入口（DESIGN §4.55）。
 *
 * 开关口径：**只在开启的那一次运行内有效**。开启时把 `enabled=true` 落到 SharedPreferences，
 * 下次进程启动 [install] 读到它就把开关自动关掉（并写一条 `diag_auto_disabled` 事件），
 * 日志文件本身保留，等用户导出或清除。这样用户忘记关也不会长期留日志。
 *
 * 写入：调用线程只做一次 volatile 读 + 组装一行 JSON，落盘交给单线程有界队列；
 * 队列满了丢最旧并计数，主线程不写盘。开关关着时 [event] 立刻返回，不产生任何开销。
 *
 * 日志只写本机 `filesDir/diag/`，不联网；导出由用户在设置页主动发起。
 */
object DiagLog {

    private const val PREFS_NAME = "diag_log"
    private const val KEY_ENABLED = "enabled"
    private const val DIR_NAME = "diag"
    private const val QUEUE_CAPACITY = 1024

    @Volatile
    private var enabled = false

    @Volatile
    private var store: DiagFileStore? = null

    private var executor: ThreadPoolExecutor? = null

    /** 是否正在记录。拦截器等热路径读它，只读内存。 */
    val isEnabled: Boolean get() = enabled

    /** 进程启动时调一次（JuwApplication.onCreate）：恢复/关闭上一次的开关，建写线程。 */
    fun install(context: Context) {
        val app = context.applicationContext
        store = DiagFileStore(logDir(app))
        executor = ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            ArrayBlockingQueue(QUEUE_CAPACITY),
            { runnable -> Thread(runnable, "diag-log").apply { isDaemon = true } },
        ) { runnable, pool ->
            // 队列满了：丢最旧的一条给新日志腾位置，不打断业务。
            pool.queue.poll()
            runCatching { pool.execute(runnable) }
        }
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ENABLED, false)) {
            // 上一次运行开着：本次启动自动关闭。先临时打开写一条说明，再关。
            enabled = true
            event("app", "diag_auto_disabled")
            enabled = false
        }
        prefs.edit().putBoolean(KEY_ENABLED, false).apply()
    }

    /** 设置页开关：只影响本次运行，同时把值落到 prefs 供下次启动自动关闭。 */
    fun setEnabled(context: Context, value: Boolean) {
        val app = context.applicationContext
        enabled = value
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, value).apply()
        if (value) {
            event("app", "diag_enabled", mapOf("version" to BuildConfig.VERSION_NAME))
        } else {
            event("app", "diag_disabled")
        }
    }

    /** 记一条事件。字段在 [DiagFormat.line] 里统一脱敏；null 值不写。 */
    fun event(category: String, name: String, fields: Map<String, Any?> = emptyMap()) {
        if (!enabled) return
        // 诊断日志绝不能反过来打断业务：组装或提交失败就丢掉这一条。
        val line = runCatching { DiagFormat.line(System.currentTimeMillis(), category, name, fields) }
            .getOrNull() ?: return
        submit(line)
    }

    private fun submit(line: String) {
        val exec = executor ?: return
        val s = store ?: return
        runCatching { exec.execute { s.append(line) } }
    }

    /** 日志目录（不建目录，首次写入时才建）。 */
    fun logDir(context: Context): File = File(context.applicationContext.filesDir, DIR_NAME)

    /** 当前日志文件数与占用字节（设置页显示用）。 */
    fun summary(context: Context): DiagSummary {
        val files = logDir(context).listFiles()?.filter { it.isFile && it.name.endsWith(DiagFileStore.SUFFIX) }.orEmpty()
        return DiagSummary(files = files.size, bytes = files.sumOf { it.length() })
    }

    /** 删除全部诊断日志，返回删掉的文件数。 */
    fun clear(context: Context): Int = DiagFileStore(logDir(context)).clear()

    /** 最近的 [limit] 行原始日志（时间从旧到新）；设置页「查看最近日志」读它。 */
    fun recentLines(context: Context, limit: Int = 200): List<String> =
        DiagFileStore(logDir(context)).tail(limit)

}

/** 诊断日志当前占用。 */
data class DiagSummary(val files: Int, val bytes: Long)

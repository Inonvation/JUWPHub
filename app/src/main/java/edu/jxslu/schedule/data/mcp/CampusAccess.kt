package edu.jxslu.schedule.data.mcp

import android.content.Context
import android.content.Intent
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import edu.jxslu.schedule.data.local.EncryptedPrefs
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableStateFlow

internal enum class CampusStatus { Stopped, Starting, Running, Failed }

/** 只持久化配对信息、端口和权限。是否对外服务取决于用户本次手动启动的前台服务。 */
internal class CampusAccess(private val app: Context) {
    private val prefs by lazy { EncryptedPrefs.open(app, "secure_mcp", "CampusAccess") }
    val status = MutableStateFlow(CampusStatus.Stopped)
    val preferredPort = MutableStateFlow(CampusServer.PORT)
    val listeningPort = MutableStateFlow<Int?>(null)
    val enabled = MutableStateFlow<Set<CampusTool>>(emptySet())
    @Volatile var token: String? = null
        private set

    @Synchronized
    fun load() {
        if (token != null) return
        // 密钥库不可用时不将令牌写入明文兜底文件。
        check(prefs is EncryptedSharedPreferences)
        preferredPort.value = prefs.getInt("port", CampusServer.PORT)
        val allowed = prefs.getStringSet("tools", null) ?: setOf(CampusTool.Schedule.key, CampusTool.Exams.key)
        enabled.value = CampusTool.entries.filterTo(linkedSetOf()) { it.key in allowed }
        token = prefs.getString("token", null)
        if (token == null) rotate()
    }

    @Synchronized
    fun setPort(port: Int) {
        check(token != null && status.value in setOf(CampusStatus.Stopped, CampusStatus.Failed))
        require(port in CampusServer.ports)
        prefs.edit().putInt("port", port).apply()
        preferredPort.value = port
    }

    @Synchronized
    fun rotate() {
        check(prefs is EncryptedSharedPreferences)
        val value = Base64.encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) },
            Base64.NO_WRAP or Base64.NO_PADDING or Base64.URL_SAFE)
        check(prefs.edit().putString("token", value).commit())
        token = value
    }

    @Synchronized
    fun allow(tool: CampusTool, on: Boolean) {
        if (token == null) return
        val tools = if (on) enabled.value + tool else enabled.value - tool
        prefs.edit().putStringSet("tools", tools.map { it.key }.toSet()).apply()
        enabled.value = tools
    }

    fun start() {
        if (token == null || status.value == CampusStatus.Starting || status.value == CampusStatus.Running) return
        status.value = CampusStatus.Starting
        runCatching { app.startForegroundService(Intent(app, CampusService::class.java)) }
            .onFailure { status.value = CampusStatus.Failed }
    }

    fun stop() {
        status.value = CampusStatus.Stopped
        app.stopService(Intent(app, CampusService::class.java))
    }

    @Synchronized
    fun revoke() {
        token = null
        enabled.value = emptySet()
        runCatching { stop() }
        // 退出登录必须使旧令牌失效，即使密钥库已不可读。
        if (!runCatching { prefs.edit().clear().commit() }.getOrDefault(false)) {
            app.deleteSharedPreferences("secure_mcp")
        }
    }
}

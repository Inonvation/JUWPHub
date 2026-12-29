package edu.jxslu.schedule.data.mcp

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.R
import edu.jxslu.schedule.SubpageRequest
import edu.jxslu.schedule.SubpageScreen
import edu.jxslu.schedule.subpageLaunchIntent
import kotlinx.coroutines.*

class CampusService : Service() {
    private val access get() = Graph.campusMcp
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var server: CampusServer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP || access.token == null || access.status.value == CampusStatus.Stopped) {
            access.status.value = CampusStatus.Stopped
            stopSelf()
            return START_NOT_STICKY
        }
        if (server != null) return START_NOT_STICKY
        try {
            startForeground(NOTICE, notification())
            val rpc = CampusRpc(
                enabled = { access.enabled.value },
                record = access::record,
                query = CampusData(applicationContext)::read,
            )
            val listener = CampusServer(
                token = { access.token.takeIf { access.status.value == CampusStatus.Running } },
                rpc = rpc,
                port = access.preferredPort.value,
                record = access::record,
            )
            server = listener
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        access.listeningPort.value = listener.bind()
                        if (access.status.compareAndSet(CampusStatus.Starting, CampusStatus.Running)) {
                            listener.serve()
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    access.status.value = CampusStatus.Failed
                    stopSelf()
                }
            }
        } catch (_: Exception) {
            access.status.value = CampusStatus.Failed
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun notification(): android.app.Notification {
        val channel = "campus_mcp"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channel, "本机 MCP 服务", NotificationManager.IMPORTANCE_LOW)
        )
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = subpageLaunchIntent(this, SubpageRequest(SubpageScreen.MCP_SETTINGS))
        val stop = Intent(this, CampusService::class.java).setAction(STOP)
        return NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_stat_bell)
            .setContentTitle("本机 MCP 服务已开启")
            .setContentText("仅限本机访问，点按管理查询权限")
            .setContentIntent(PendingIntent.getActivity(this, NOTICE, open, flags))
            .addAction(0, "停止", PendingIntent.getService(this, NOTICE, stop, flags))
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        server?.close()
        access.listeningPort.value = null
        // 通知栏「停止」和系统回收都走这里，不经过 access.stop()，记录同样要清空。
        access.records.value = emptyList()
        access.status.compareAndSet(CampusStatus.Running, CampusStatus.Stopped)
        access.status.compareAndSet(CampusStatus.Starting, CampusStatus.Stopped)
        super.onDestroy()
    }

    private companion object {
        const val NOTICE = 8767
        const val STOP = "edu.jxslu.schedule.STOP_MCP"
    }
}

package edu.jxslu.schedule.data.mcp

import java.io.Closeable
import java.io.IOException
import java.net.BindException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import okio.buffer
import okio.sink
import okio.source

/** 无状态 MCP Streamable HTTP（JSON 响应）。每连接一条 JSON 消息，限并发读取，关停时同时关闭在途连接。 */
internal class CampusServer(
    private val token: () -> String?,
    private val rpc: CampusRpc,
    private val port: Int = PORT,
    /** 设置页「记录」的回调：认证失败也留一条，便于判断是没连上还是被拒。 */
    private val record: (CampusCallRecord) -> Unit = {},
) : Closeable {
    private var listener = ServerSocket()
    private val clients = ConcurrentHashMap.newKeySet<Socket>()

    @Synchronized
    fun bind(): Int {
        try {
            listener.bind(InetSocketAddress("127.0.0.1", port), 64)
        } catch (e: BindException) {
            if (port == 0) throw e
            listener.close()
            listener = ServerSocket()
            listener.bind(InetSocketAddress("127.0.0.1", 0), 64)
        }
        return listener.localPort
    }

    suspend fun serve() = coroutineScope {
        // 先拿许可再 accept，超出的连接留在系统队列，不在进程里无限积压。
        val permits = Semaphore(8)
        while (isActive && !listener.isClosed) {
            permits.acquire()
            val socket = try {
                listener.accept()
            } catch (e: SocketException) {
                if (listener.isClosed) break else throw e
            }
            clients.add(socket)
            launch(Dispatchers.IO) {
                try {
                    if (!listener.isClosed) respond(socket)
                } catch (_: IOException) {
                    // 对端取消、超时或请求被截断，只关闭当前连接。
                }
            }.invokeOnCompletion {
                clients.remove(socket)
                closeClient(socket)
                permits.release()
            }
        }
    }

    private suspend fun respond(socket: Socket) {
        val input = socket.source().buffer()
        input.timeout().deadline(5, TimeUnit.SECONDS)
        fun send(status: String, body: String = "") {
            val output = socket.sink().buffer()
            output.timeout().deadline(5, TimeUnit.SECONDS)
            val payload = when {
                status.startsWith("2") -> body
                else -> """{"error":"$status","message":"$body"}"""
            }.toByteArray()
            output.writeUtf8("HTTP/1.1 $status\r\nConnection: close\r\nCache-Control: no-store\r\n")
            if (status.startsWith("401")) output.writeUtf8("WWW-Authenticate: Bearer\r\n")
            if (status.startsWith("405")) output.writeUtf8("Allow: POST\r\n")
            output.writeUtf8("Content-Type: application/json; charset=utf-8\r\nContent-Length: ${payload.size}\r\n\r\n")
            output.write(payload).flush()
        }
        fun unauthorized() {
            record(CampusCallRecord("认证", ok = false, reason = "令牌无效"))
            send("401 Unauthorized", "Missing or invalid Bearer token")
        }
        fun badHeaders() = send("400 Bad Request", "Invalid headers or unsupported transfer encoding")
        val line = input.readUtf8LineStrict(1024).split(' ')
        if (line.size != 3 || line[1] != "/mcp") return send("404 Not Found", "Use /mcp")
        if (line[0] != "POST") return send("405 Method Not Allowed", "Use POST")
        val headers = mutableMapOf<String, String>()
        var remaining = 16384L
        while (remaining > 0) {
            val header = input.readUtf8LineStrict(remaining)
            if (header.isEmpty()) break
            remaining -= header.toByteArray().size + 2
            val key = header.substringBefore(':').lowercase()
            if (':' !in header || key.isBlank() || key.trim() != key ||
                headers.put(key, header.substringAfter(':').trim()) != null) return badHeaders()
        }
        if (remaining <= 0 || "transfer-encoding" in headers) return badHeaders()
        // Host 只认回环地址的字面量两种写法；仍挡住 DNS rebinding（外部域名的 Host 不放行）。
        val localPort = listener.localPort
        val loopbackHost = headers["host"].let {
            it == "127.0.0.1:$localPort" || it.equals("localhost:$localPort", ignoreCase = true)
        }
        if ("origin" in headers || !loopbackHost)
            return send("403 Forbidden", "Invalid Host or Origin")
        val secret = token()?.takeIf { it.isNotBlank() } ?: return unauthorized()
        if (!MessageDigest.isEqual(headers["authorization"].orEmpty().toByteArray(), "Bearer $secret".toByteArray()))
            return unauthorized()
        if (!headers["content-type"]?.substringBefore(';')?.trim().equals("application/json", true))
            return send("415 Unsupported Media Type", "Use application/json")
        val length = headers["content-length"]?.toLongOrNull() ?: return send("411 Length Required", "Content-Length is required")
        if (length !in 1L..65536L) return send("413 Payload Too Large", "Body must be 1..65536 bytes")
        val body = input.readUtf8(length)
        if (secret != token()) return unauthorized()
        val reply = rpc.handle(body)
        if (secret != token()) return unauthorized()
        if (reply == null) send("202 Accepted") else send("200 OK", reply)
    }

    private fun closeClient(socket: Socket) {
        try {
            socket.close()
        } catch (_: IOException) {
            // 关停和请求结束可能同时关闭连接，继续释放其他连接与许可。
        }
    }

    @Synchronized
    override fun close() {
        listener.close()
        clients.forEach(::closeClient)
    }

    companion object {
        const val PORT = 8767
        val ports = 1024..65535
        fun url(port: Int) = "http://127.0.0.1:$port/mcp"
    }
}

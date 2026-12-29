package edu.jxslu.schedule.ui.me

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.data.mcp.CampusServer
import edu.jxslu.schedule.data.mcp.CampusStatus
import edu.jxslu.schedule.data.mcp.CampusTool
import edu.jxslu.schedule.ui.common.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CLOCK_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)

/** 「记录」行的名称：工具用中文标题，握手与刷新工具用固定文案，其余原样显示。 */
private fun recordTitle(name: String): String = when (name) {
    "initialize" -> "握手"
    "tools/list" -> "刷新工具"
    else -> CampusTool.entries.firstOrNull { it.key == name }?.title ?: name
}

@Composable
internal fun CampusMcpScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val access = Graph.campusMcp
    val status by access.status.collectAsStateWithLifecycle()
    val tools by access.enabled.collectAsStateWithLifecycle()
    val records by access.records.collectAsStateWithLifecycle()
    var ready by remember { mutableStateOf<Boolean?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    val running = status == CampusStatus.Running
    val preferred by access.preferredPort.collectAsStateWithLifecycle()
    val listening by access.listeningPort.collectAsStateWithLifecycle()
    val address = listening?.takeIf { running }?.let { CampusServer.url(it) }
    val canEditPort = !running && status != CampusStatus.Starting
    var editPort by remember { mutableStateOf(false) }

    LaunchedEffect(access) {
        ready = withContext(Dispatchers.IO) { runCatching { access.load() }.isSuccess }
    }

    PageScaffoldColumn(title = "本机 MCP", onBack = onBack, snackbar = snackbar) {
        if (ready != true) {
            SettingsNote(if (ready == false) "加密存储不可用，服务未开启。请稍后重试。" else "正在读取配置…")
            return@PageScaffoldColumn
        }
        SettingsSection(title = "本机连接") {
            SettingSwitchRow(
                title = "允许本机查询",
                subtitle = when (status) {
                    CampusStatus.Stopped -> "已关闭 · 开启后可在后台运行"
                    CampusStatus.Starting -> "正在启动…"
                    CampusStatus.Running -> if (listening != null && listening != preferred)
                        "端口 $preferred 已占用，本次使用 $listening，请更新客户端地址"
                    else "运行中 · 可从通知或此处停止"
                    CampusStatus.Failed -> "启动失败，请检查前台服务权限或更换端口后重试"
                },
                checked = running || status == CampusStatus.Starting,
                enabled = status != CampusStatus.Starting,
                onCheckedChange = { if (it) access.start() else access.stop() },
            )
            SettingItem("首选端口", if (canEditPort) "占用时自动分配可用端口" else "停止服务后可修改",
                value = preferred.toString(), enabled = canEditPort, onClick = { editPort = true })
        }
        SettingsNote("持有令牌的本机应用能读取已授权的明细，可能发给模型服务商。已排除个人资料、登录凭证和备注，课名、教师、地点、座位和分数等仍会按授权返回。")
        SettingsSection(title = "查询权限", subtitle = "关闭即拒绝查询。更改后请在客户端刷新工具。") {
            CampusTool.entries.forEach { tool ->
                SettingSwitchRow(
                    title = tool.title,
                    subtitle = when (tool) {
                        CampusTool.Schedule -> "课名、时间、教室与教师，含实验和调休"
                        CampusTool.Exams -> "科目、时间、授课教师、校区、考场与座位号"
                        CampusTool.Scores -> "各科成绩、课程属性、绩点、学分与学期汇总"
                        CampusTool.Progress -> "课程体系与已修、在修、剩余学分"
                    },
                    checked = tool in tools,
                    onCheckedChange = { access.allow(tool, it) },
                )
            }
        }
        SettingsSection(title = "连接客户端", subtitle = "开启服务后，在客户端添加 Streamable HTTP 服务，选择 Bearer 认证。") {
            SettingItem("复制服务地址", address ?: "启动后显示实际地址", enabled = address != null, showArrow = false, onClick = {
                if (address == null) return@SettingItem
                copyPlainText(context, "MCP 服务地址", address)
                scope.launch { snackbar.showSnackbar("已复制服务地址") }
            })
            SettingItem("复制令牌", "只粘贴到认证栏，请勿发给模型", showArrow = false, onClick = {
                access.token?.let {
                    copyPlainText(context, "MCP 令牌", it, sensitive = true)
                    scope.launch { snackbar.showSnackbar("已复制令牌") }
                }
            })
            SettingItem("重置令牌", "原令牌将立即失效", showArrow = false, onClick = { confirmReset = true })
        }
        SettingsSection(title = "记录", subtitle = "最近 10 次请求，只记时刻、名称与结果，不存参数和返回内容；停服务后清空。") {
            if (records.isEmpty()) {
                SettingItem("暂无记录", "客户端调用后会出现在这里")
            } else {
                records.forEach { r ->
                    val time = Instant.ofEpochMilli(r.atMillis).atZone(ZoneId.systemDefault()).format(CLOCK_FORMAT)
                    SettingItem(
                        title = recordTitle(r.tool),
                        subtitle = if (r.ok) "$time · 成功" else "$time · 失败：${r.reason}",
                    )
                }
            }
        }
    }
    if (editPort && canEditPort) PortSheet(preferred, onDismiss = { editPort = false }, onSave = access::setPort)
    if (confirmReset) AppConfirmDialog(
        title = "重置 MCP 令牌？",
        message = "已连接的应用需要重新填写令牌。",
        confirmLabel = "重置",
        onDismiss = { confirmReset = false },
        onConfirm = {
            confirmReset = false
            scope.launch {
                val ok = withContext(Dispatchers.IO) { runCatching { access.rotate() }.isSuccess }
                snackbar.showSnackbar(if (ok) "已重置，请复制新令牌" else "重置失败，请关闭服务后重试")
            }
        },
    )
}

@Composable
private fun PortSheet(preferred: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    var draft by remember { mutableStateOf(preferred.toString()) }
    val port = draft.toIntOrNull()?.takeIf { it in CampusServer.ports }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    ImeAwareModalBottomSheet(onDismiss = onDismiss, pendingDismiss = pending) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp).navigationBarsPadding()) {
            AppOutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= 5 && it.all(Char::isDigit)) draft = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("首选端口") },
                supportingText = { Text("输入 1024 到 65535 之间的端口号") },
                isError = port == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Row(Modifier.fillMaxWidth()) {
                AppTextButton(onClick = { draft = CampusServer.PORT.toString() }) { Text("恢复默认") }
                Spacer(Modifier.weight(1f))
                AppTextButton(onClick = { pending = {} }) { Text("取消") }
                AppTextButton(enabled = port != null, onClick = {
                    if (port != null) pending = { onSave(port) }
                }) { Text("保存") }
            }
        }
    }
}

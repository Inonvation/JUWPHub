package edu.jxslu.schedule.ui.common

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import edu.jxslu.schedule.ui.common.AppAlertDialog as AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.data.net.GuardState
import edu.jxslu.schedule.data.net.NetworkGuard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.system.exitProcess

/**
 * VPN / 代理拦截的全局展示状态（进程级）。
 *
 * 为什么不是每个窗口各存一份：主界面与导入窗口可能同时在栈里，用户只该点一次
 * 「已关闭，重启」。`dismissed = true` 表示用户已经确认过、业务树可以恢复。
 *
 * 初始值直接取 [NetworkGuard] 的当前状态——冷启动时 `Application.onCreate` 已经同步检测过，
 * 这里不能再靠 `LaunchedEffect` 补一次：那会让首帧先组合一遍业务树（WebView 已经开始加载）
 * 再抽掉。
 */
object VpnBlockUi {
    private val _dismissed = MutableStateFlow(NetworkGuard.state.value !is GuardState.Blocked)
    val dismissed: StateFlow<Boolean> = _dismissed.asStateFlow()

    fun show() {
        _dismissed.value = false
    }

    fun dismiss() {
        _dismissed.value = true
    }
}

/**
 * 挂在 `JuwRoot` 里的 VPN 拦截宿主：blocked 时**不组合 [content]**。
 *
 * 不组合而不是「盖一层」的理由：盖一层只能挡交互，WebView、高德地图、ViewModel 的
 * `init` 请求照发。不组合时这些对象根本不会创建；中途切 blocked 时 Compose 会走
 * `AndroidView` 的 `onRelease`，已存在的 WebView 随之销毁。
 *
 * 正常（无 VPN）时零额外节点、零额外重组。
 */
@Composable
fun VpnBlockHost(content: @Composable () -> Unit) {
    val state by NetworkGuard.state.collectAsStateWithLifecycle()
    val dismissed by VpnBlockUi.dismissed.collectAsStateWithLifecycle()
    // 每个窗口回前台补检一次：NetworkCallback 在后台可能被系统限流，注册本身也可能失败；
    // 放在这里而不是 MainActivity.onResume，导入 / 设置 / 二级页窗口同样覆盖。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        NetworkGuard.refreshNow()
    }
    // 运行中从 clear 变 blocked：把全局 dismissed 翻回 false，让「关掉 VPN 但还没点重启」
    // 的那段时间继续保留弹窗。冷启动那条路径初始值已经是对的，这里重复设一次无害。
    // Disabled = 用户关了检测：同步复位 dismissed，重新打开检测时才能再次弹出。
    LaunchedEffect(state) {
        when (state) {
            is GuardState.Blocked -> VpnBlockUi.show()
            is GuardState.Disabled -> VpnBlockUi.dismiss()
            else -> Unit
        }
    }
    // 判据必须同时看 blocked 与 dismissed：
    // - blocked 时**立刻**不组合业务树，不能等 LaunchedEffect 的第二拍——App 在后台时
    //   collectAsStateWithLifecycle 停止收集，后台开 VPN 再回前台，blocked 与 dismissed
    //   同一次重组里才更新，先判 dismissed 会让业务树先组合一帧（WebView 已开始加载）；
    // - blocked 变 clear 后 dismissed 仍为 false，弹窗保留到用户点「已关闭，重启」。
    // - Disabled 必须立即放行，不能等 LaunchedEffect 把 dismissed 置回 true（同「不闪一帧」）。
    if (state is GuardState.Blocked || (state !is GuardState.Disabled && !dismissed)) {
        VpnBlockScreen()
    } else {
        content()
    }
}

/**
 * 拦截弹窗。**不可取消**（返回键、点外部都不关），只有两个出口。
 *
 * 为什么不套 `AppConfirmDialog`：它的取消键语义是「什么都不做」，而这里两个出口都是动作
 * （退出 / 重启），且必须挡住返回键与点外部——`AppConfirmDialog` 的 `dismissEnabled = false`
 * 会把两个键一起禁用。属于 ui-common 规则里「双出口语义不同」的保留类。
 */
@Composable
private fun VpnBlockScreen() {
    val context = LocalContext.current
    var retryFailed by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AlertDialog(
            // 空实现 = 返回键 / 点遮罩都不关；弹窗是唯一出口
            onDismissRequest = {},
            title = { Text("检测到 VPN 或代理") },
            text = {
                // 弹窗过渡必须落在内容槽第一行（见 .agents/rules/ui-common.md）
                DialogWindowFadeEffect()
                Column {
                    Text(
                        "为避免教务系统识别和部分功能异常，请先关闭 VPN / 代理再使用。" +
                            "关闭前不会加载任何教务、一卡通数据。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (retryFailed) {
                        Text(
                            "仍检测到 VPN 或代理，请确认已完全关闭。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val next = NetworkGuard.refreshSync()
                        if (next is GuardState.Blocked) {
                            retryFailed = true
                        } else {
                            retryFailed = false
                            VpnBlockUi.dismiss()
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("已关闭，重启")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val activity = context.findActivity()
                        if (activity == null) {
                            // ContextThemeWrapper 之外的情况（理论上不该出现）：仍退出进程，
                            // 留一条日志，免得排查「退出后栈里还有窗口」时没有线索
                            android.util.Log.w("VpnBlock", "exit: no Activity in context chain")
                        }
                        activity?.finishAffinity()
                        exitProcess(0)
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("退出软件")
                }
            },
        )
    }
}

/** `LocalContext` 可能被 `ContextThemeWrapper` 包一层，逐层找到 Activity。 */
private fun Context.findActivity(): Activity? {
    var ctx: Context = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

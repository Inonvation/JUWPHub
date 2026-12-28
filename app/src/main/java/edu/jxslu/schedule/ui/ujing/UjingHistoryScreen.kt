package edu.jxslu.schedule.ui.ujing
import edu.jxslu.schedule.ui.common.AppIcon
import edu.jxslu.schedule.ui.common.AppTopBar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.data.ujing.UjingHistoryEntry
import edu.jxslu.schedule.domain.UjingState
import edu.jxslu.schedule.ui.common.AppCard
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.AppleEdgePage
import edu.jxslu.schedule.ui.common.appleEdgeOuterPadding
import edu.jxslu.schedule.ui.theme.Motion
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import edu.jxslu.schedule.ui.theme.semanticColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.WashingMachine

/**
 * U净 历史账单（DESIGN §3.23 / §4.37，2026-10-02）：本 App 发起的每一笔订单
 * （下单即入账、状态随刷新更新、取消也算一笔），按最近落定排序，最多 50 笔
 * （[UjingHistoryStore.CAP]）。数据源是本机账单仓——服务端账单接口没有协议样本，
 * 拿到样本前不猜端点。
 *
 * 列表项走 `animateItem()`：清空 / 新增时平滑进出场，不再整列硬跳。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UjingHistoryScreen(onBack: () -> Unit = {}) {
    val context = LocalContext.current
    val store = remember { Graph.ujingHistory(context) }
    val entries by store.state.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    val apple = LocalAppleStyle.current
    val listState = rememberLazyListState()
    val glassEdge = rememberAppleTopBarEdgeProgress(listState)
    AppleEdgePage(
        title = "历史账单",
        onBack = onBack,
        progress = { glassEdge.value },
        actions = {
            if (entries.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }) { Text("清空") }
            }
        },
    ) { padding ->
        // 空态 ↔ 列表走淡入淡出：清空之后不是「列表瞬间消失」
        AnimatedContent(
            targetState = entries.isEmpty(),
            transitionSpec = {
                fadeIn(Motion.reveal()) togetherWith fadeOut(Motion.state())
            },
            label = "ujingHistory",
        ) { empty ->
            if (empty) {
                EmptyHistory(modifier = Modifier.padding(padding))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .appleEdgeOuterPadding(apple, padding),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp + if (apple) padding.calculateTopPadding() else 0.dp,
                        bottom = 12.dp + if (apple) padding.calculateBottomPadding() else 0.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(entries, key = { it.orderId }) { entry ->
                        HistoryRow(
                            entry = entry,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
    if (confirmClear) {
        AppConfirmDialog(
            title = "清空账单",
            message = "将删除本机保存的全部 ${entries.size} 笔账单记录，不影响订单本身。",
            confirmLabel = "清空",
            onConfirm = {
                confirmClear = false
                store.clear()
            },
            onDismiss = { confirmClear = false },
            // 本机账单删了找不回来（订单还在服务端，但这份留档是唯一的）：确认键染红
            danger = true,
        )
    }
}

@Composable
private fun EmptyHistory(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(
            HugeIcons.WashingMachine,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
            modifier = Modifier.size(44.dp),
            size = 44.dp,
        )
        Spacer(Modifier.height(12.dp))
        Text("还没有账单", style = MaterialTheme.typography.bodyLarge)
        Text(
            "扫码下单后，每一笔都会记在这里。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        )
    }
}

@Composable
private fun HistoryRow(entry: UjingHistoryEntry, modifier: Modifier = Modifier) {
    val timeText = remember(entry.displayAt) {
        SimpleDateFormat("M月d日 HH:mm", Locale.CHINESE).format(Date(entry.displayAt))
    }
    // 结果分三档上色：洗完了（50）= 成功色，启动失败（52）= 错误色，其余（运行中 / 已取消 / 超时）
    // = 中性。副行前置一枚同色状态点，扫列表时不必逐字读状态。
    val done = entry.paid && entry.status == "50"
    val statusColor: Color = when {
        done -> MaterialTheme.semanticColors.success
        entry.status == "52" -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    }
    AppCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    buildString {
                        append(entry.deviceName.ifBlank { "洗衣机" })
                        if (entry.modelName.isNotBlank()) {
                            append(" · ").append(entry.modelName)
                        }
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor),
                    )
                    Text(
                        "$timeText · ${UjingState.statusText(entry.status)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (done) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                        },
                    )
                }
            }
            if (entry.priceFen > 0) {
                Text(
                    "¥${UjingState.fen2yuan(entry.priceFen)}",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

package edu.jxslu.schedule.ui.me

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.ui.common.AppConfirmDialog
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.ImportTargetDialogHost
import edu.jxslu.schedule.ui.common.SettingItem
import edu.jxslu.schedule.ui.common.SettingsScaffold
import edu.jxslu.schedule.ui.common.SettingsSection
import edu.jxslu.schedule.ui.common.SettingsNote
import edu.jxslu.schedule.ui.common.importPreviewNote
import edu.jxslu.schedule.ui.common.showNotice
import edu.jxslu.schedule.ui.common.OneShotNoticeEffect

/**
 * 课表数据子页：导出 / 导入 JSON、剪贴板导入、清空。
 *
 * 从「我的 → 课表数据」进入（DESIGN §3.3），不再摊在设置主页上。
 */
@Composable
fun DataSettingsScreen(
    onBack: () -> Unit,
    viewModel: MeViewModel = viewModel(
        factory = MeViewModel.Factory(Graph.repository(LocalContext.current)),
    ),
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val oneShot by viewModel.oneShot.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showClearConfirm by remember { mutableStateOf(false) }

    OneShotNoticeEffect(
        notice = oneShot as? OneShot.Message,
        onConsumed = viewModel::consumeOneShot,
    ) { s ->
        // 清空等操作带撤销动作：Snackbar 给「撤销」，点了就回滚
        val result = snackbar.showNotice(
            s.text,
            actionLabel = if (s.undo != null) "撤销" else null,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) s.undo?.invoke()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) viewModel.exportJson(context, uri)
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.importFromUri(context, uri)
    }

    SettingsScaffold(
        title = "课表数据",
        onBack = onBack,
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) {
        SettingsSection(
            title = "备份与恢复",
            subtitle = "导出当前课表「${state.timetableName.ifBlank { "—" }}」，含成绩、笔记、作业",
        ) {
            SettingItem(
                title = "导出 JSON",
                onClick = { exportLauncher.launch("juw_courses.json") },
            )
            SettingItem(
                title = "从文件导入",
                onClick = {
                    importLauncher.launch(
                        arrayOf(
                            "application/json",
                            "text/plain",
                            "application/octet-stream",
                            "*/*",
                        ),
                    )
                },
            )
            SettingItem(
                title = "从剪贴板导入",
                onClick = { viewModel.importFromClipboard(context) },
            )
            SettingsNote("笔记图片不随备份")
        }

        SettingsSection(title = "清空") {
            SettingItem(
                title = "清空全部课程",
                subtitle = "可撤销",
                onClick = { showClearConfirm = true },
            )
        }
    }

    (oneShot as? OneShot.ConfirmImport)?.let { confirm ->
        ImportTargetDialogHost(
            courses = confirm.preview.courses,
            title = "导入 JSON 课表",
            term = confirm.preview.term,
            // 文件带成绩段/学期作息段时必须让用户知情（DESIGN §4.3）。
            // 文案收口在 `ui/common/BackupImportText.kt`：两个导入入口共用一份，且必须按
            // 「覆盖 / 合并」两种模式分别说清后果（合并导入**不动**笔记与作业）——
            // 原先这里手拼的文案说合并模式也「整体替换笔记」，与行为相反（2026-11-06 复核）。
            note = importPreviewNote(confirm.preview),
            defaultMerge = false,
            repo = Graph.repository(context),
            onConfirm = { target, merge -> viewModel.confirmImport(target, merge) },
            onDismiss = { viewModel.cancelPendingImport() },
        )
    }

    if (showClearConfirm) {
        AppConfirmDialog(
            title = "确认清空全部课程？",
            message = "将删除当前课表「${state.timetableName.ifBlank { "—" }}」中的全部课程，可撤销。",
            confirmLabel = "清空",
            danger = true,
            onConfirm = {
                showClearConfirm = false
                viewModel.clearCourses()
            },
            onDismiss = { showClearConfirm = false },
        )
    }
}

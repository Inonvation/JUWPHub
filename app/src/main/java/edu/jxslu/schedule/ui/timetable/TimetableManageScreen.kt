package edu.jxslu.schedule.ui.timetable

import android.app.Application
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.data.repo.ScheduleRepository
import edu.jxslu.schedule.data.repo.ScheduleTermImport
import edu.jxslu.schedule.domain.TermNaming
import edu.jxslu.schedule.domain.Timetable
import edu.jxslu.schedule.ui.common.AppAlertDialog as AlertDialog
import edu.jxslu.schedule.ui.common.AppOutlinedTextField as OutlinedTextField
import edu.jxslu.schedule.ui.common.AppTextButton as TextButton
import edu.jxslu.schedule.ui.common.DialogWindowFadeEffect
import edu.jxslu.schedule.ui.jwvw.SCHEDULE_IMPORT_CAVEAT
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 课表列表的显示顺序（2026-11-19 用户要求「按学期排序」）。
 *
 * 按学期从新到旧——当前学期就在最上面，不用滚到底去找；**没有学期号的手建表排最后**
 * （它们不属于任何学期，插在中间只会打断时间线）。同 term 的复制表按 `sortOrder` 排。
 *
 * 只影响显示，不改 `sortOrder`：那个值是「新建课表时的相对顺序」，别处也在读。
 */
internal fun sortTimetablesForDisplay(list: List<Timetable>): List<Timetable> =
    list.sortedWith(
        compareByDescending<Timetable> { TermNaming.sortKey(it.term) ?: Int.MIN_VALUE }
            .thenBy { it.sortOrder }
            .thenBy { it.id },
    )

data class ManageUiState(
    val timetables: List<Timetable> = emptyList(),
    val currentId: Long = 0L,
    val defaultSourceId: Long? = null,
    val counts: Map<Long, Int> = emptyMap(),
    val message: String? = null,
    /** 归档进度：null = 没在导入；非 null 时按钮禁用并显示「正在导入 3/6 大二上」。 */
    val archive: ArchiveProgress? = null,
)

/** 学期归档的进度（DESIGN §4.17）：[total] 为 0 表示还在取学期清单。 */
data class ArchiveProgress(val done: Int, val total: Int, val term: String)

class TimetableViewModel(
    private val repo: ScheduleRepository,
    private val app: Application,
) : ViewModel() {

    private val message = MutableStateFlow<String?>(null)
    private val archive = MutableStateFlow<ArchiveProgress?>(null)

    val uiState: StateFlow<ManageUiState> = combine(
        repo.timetables,
        repo.currentTimetableId,
        message,
        archive,
    ) { list, currentId, msg, progress ->
        ManageUiState(
            timetables = sortTimetablesForDisplay(list),
            currentId = currentId,
            defaultSourceId = repo.defaultConfigSourceId(),
            counts = list.associate { it.id to repo.timetableCourseCount(it.id) },
            message = msg,
            archive = progress,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ManageUiState())

    fun consumeMessage() {
        message.value = null
    }

    fun select(id: Long) {
        viewModelScope.launch {
            repo.setCurrentTimetable(id)
        }
    }

    fun create(name: String) {
        viewModelScope.launch {
            repo.createTimetable(name)
            message.value = "已新建课表「${name.trim()}」"
        }
    }

    fun rename(id: Long, name: String) {
        viewModelScope.launch {
            repo.renameTimetable(id, name)
        }
    }

    fun duplicate(id: Long) {
        viewModelScope.launch {
            repo.duplicateTimetable(id)
            message.value = "已复制课表"
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            val ok = repo.deleteTimetable(id)
            message.value = if (ok) "已删除课表" else "至少要保留一张课表"
        }
    }

    /** 设为/取消默认配置源。引用型默认：之后新建的课表拷贝该课表当时的设置。 */
    fun setDefaultSource(id: Long?) {
        viewModelScope.launch {
            repo.setDefaultConfigSource(id)
            message.value = if (id == null) "已取消默认配置" else "已设为新建课表的默认配置"
        }
    }

    /**
     * 从教务导入全部学期（DESIGN §4.17，2026-11-19）。
     *
     * [manual] = true：清掉「用户删除过的学期」标记并重建——这是「删了想找回来」的唯一入口。
     * 已有同学期课表仍跳过（历史学期不做覆盖重导）。离开本页会取消本轮（已导入的学期保留）。
     */
    fun archiveAllTerms() {
        if (archive.value != null) return
        archive.value = ArchiveProgress(0, 0, "")
        viewModelScope.launch {
            val result = runCatching {
                Graph.scheduleTermImport(app).archive(manual = true) { done, total, term ->
                    archive.value = ArchiveProgress(done, total, term)
                }
            }.getOrNull()
            archive.value = null
            message.value = when (result) {
                is ScheduleTermImport.Result.Archived -> when {
                    result.createdTerms.isNotEmpty() ->
                        "已导入 ${result.createdTerms.size} 个学期课表（共 ${result.courseCount} 门）。" +
                            SCHEDULE_IMPORT_CAVEAT
                    result.failed.isNotEmpty() -> "没有导入成功：${result.failed.first().second}"
                    else -> "没有需要补的学期，课表已是最新"
                }
                is ScheduleTermImport.Result.Failed -> "导入失败：${result.reason}"
                is ScheduleTermImport.Result.InProgress -> "正在导入中，请稍后再试"
                null -> "导入失败，请检查网络与教务登录状态"
            }
        }
    }

    class Factory(private val repo: ScheduleRepository, private val app: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            TimetableViewModel(repo, app) as T
    }
}

/**
 * 新建 / 重命名课表的输入弹窗。
 *
 * **不迁到 `ui/common/ConfirmDialog.kt`**：那个公共件只提供「纯文案」与「自定义正文」两种
 * 确认框，正文槽里的内容会被套进 `verticalScroll`——输入框放进滚动容器后，聚焦时键盘
 * 弹出、光标定位都不可靠（同 `ImeAwareModalBottomSheet` 那套问题的缩小版）。含输入框的
 * 弹窗要自己的键盘/焦点口径，故保留自建 `AlertDialog`。
 */
@Composable
internal fun NameDialog(
    title: String,
    label: String,
    initial: String,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    /** 非 null 时禁止确认并显示错误（如同名课表已存在）。 */
    error: String? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            // 窗口淡入必须放在弹窗自己的内容槽里（见 ui/common/DialogWindowFade.kt）：
            // 本弹窗含输入框、不走 AppConfirmDialog，但进出场动画与滚动容器无关，仍然要挂。
            DialogWindowFadeEffect()
            OutlinedTextField(
                value = initial,
                onValueChange = onValueChange,
                label = { Text(label) },
                isError = error != null,
                supportingText = { error?.let { Text(it) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = initial.isNotBlank() && error == null, onClick = onConfirm) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

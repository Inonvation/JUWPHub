package edu.jxslu.schedule.ui.announcement

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.data.prefs.campusNoticeSources
import edu.jxslu.schedule.data.prefs.campusNoticeTodayReminder
import edu.jxslu.schedule.data.prefs.campusNoticeVisible
import edu.jxslu.schedule.data.prefs.setCampusNoticeSources
import edu.jxslu.schedule.data.prefs.setCampusNoticeTodayReminder
import edu.jxslu.schedule.data.prefs.setCampusNoticeVisible
import edu.jxslu.schedule.domain.CampusNoticeRules
import edu.jxslu.schedule.domain.SizeText
import edu.jxslu.schedule.ui.common.FooterDisclaimer
import edu.jxslu.schedule.ui.common.AppNoticeVisuals
import edu.jxslu.schedule.ui.common.AppSnackbarHost
import edu.jxslu.schedule.ui.common.NoticeTone
import edu.jxslu.schedule.ui.common.SettingItem
import edu.jxslu.schedule.ui.common.SettingSwitchRow
import edu.jxslu.schedule.ui.common.SettingsNote
import edu.jxslu.schedule.ui.common.SettingsScaffold
import edu.jxslu.schedule.ui.common.SettingsSection
import edu.jxslu.schedule.ui.common.showNotice
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Clean
import me.rerere.hugeicons.stroke.Global
import me.rerere.hugeicons.stroke.Notification01

/**
 * 通知设置（公告页顶栏齿轮进入，DESIGN §3.34 / §4.53）。
 *
 * - 「显示校园通知」关掉后：公告页不出现校园通知页签、不抓取、不计未读、不提醒。
 * - 来源勾选：至少保留一个；取消勾选后该来源不再抓取、也不计入未读（库里数据保留）。
 * - 「今日页提醒」默认关：开启后新通知在收件箱下方显示最新一条，24 小时后自动隐藏。
 */
@Composable
fun AnnouncementSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { Graph.displayPrefs(context) }
    val repo = remember(context) { Graph.campusNoticeRepository(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val visible by prefs.campusNoticeVisible.collectAsStateWithLifecycle(initialValue = true)
    val sources by prefs.campusNoticeSources.collectAsStateWithLifecycle(
        initialValue = CampusNoticeRules.DEFAULT_SOURCE_IDS,
    )
    val reminder by prefs.campusNoticeTodayReminder.collectAsStateWithLifecycle(initialValue = false)
    // 已缓存的正文 / 附件占用字节数（null = 还没算出来）；清除后重算。
    var cacheBytes by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { cacheBytes = repo.bodyCacheBytes() }

    SettingsScaffold(
        title = "通知设置",
        onBack = onBack,
        snackbarHost = { AppSnackbarHost(snackbar) },
    ) {
        SettingsSection(title = "校园通知") {
            SettingSwitchRow(
                title = "显示校园通知",
                subtitle = "关闭后不抓取、不计未读",
                checked = visible,
                onCheckedChange = { value ->
                    scope.launch { prefs.setCampusNoticeVisible(value) }
                },
                icon = HugeIcons.Global,
            )
        }

        if (visible) {
            SettingsSection(title = "来源") {
                // 只认还在册的来源：设置里存过已下线来源的 id 时，不能让它把「只剩一个」判错。
                val active = sources.filter { id -> CampusNoticeRules.source(id) != null }
                CampusNoticeRules.SOURCES.forEach { source ->
                    val isLastOne = source.id in active && active.size <= 1
                    if (isLastOne) {
                        // 最后一个已勾选的来源**不放开关**：置灰的开关在苹果风下仍会翻动（看起来像关掉了），
                        // 直接换成不可操作的说明行，不存在「关掉最后一个」的入口。
                        SettingItem(
                            title = source.label,
                            subtitle = source.listUrl.removePrefix("https://"),
                            value = "已锁定",
                        )
                    } else {
                        SettingSwitchRow(
                            title = source.label,
                            subtitle = source.listUrl.removePrefix("https://"),
                            checked = source.id in sources,
                            onCheckedChange = { checked ->
                                scope.launch {
                                    // 读当前落盘值再算下一份，不用组合时的 sources 闭包——
                                    // 否则上一次切换还没重组完就再点一次，会拿旧集合算出错误结果。
                                    val current = prefs.campusNoticeSources.first()
                                        .filterTo(HashSet()) { id -> CampusNoticeRules.source(id) != null }
                                    val next = if (checked) current + source.id else current - source.id
                                    // 至少保留一个来源：最后一个已勾选的来源不允许取消。
                                    if (next.isNotEmpty()) prefs.setCampusNoticeSources(next)
                                }
                            },
                        )
                    }
                }
                SettingsNote("取消勾选后不再抓取该来源，至少保留一个")
            }

            SettingsSection(title = "今日页提醒") {
                SettingSwitchRow(
                    title = "官网有新通知时在今日页提醒",
                    subtitle = "收件箱下方显示最新一条",
                    checked = reminder,
                    onCheckedChange = { value ->
                        scope.launch { prefs.setCampusNoticeTodayReminder(value) }
                    },
                    icon = HugeIcons.Notification01,
                )
            }

            SettingsSection(title = "缓存") {
                SettingItem(
                    title = "清除校园通知缓存",
                    subtitle = "清掉已缓存的正文与附件，下次打开详情重新抓取",
                    value = cacheBytes?.let { if (it > 0) SizeText.format(it) else "无缓存" },
                    icon = HugeIcons.Clean,
                    onClick = {
                        scope.launch {
                            val freed = repo.clearBodyCache()
                            cacheBytes = repo.bodyCacheBytes()
                            snackbar.showNotice(
                                AppNoticeVisuals(
                                    message = if (freed > 0) {
                                        "已清除校园通知缓存，释放 ${SizeText.format(freed)}"
                                    } else {
                                        "当前没有可清除的缓存"
                                    },
                                    tone = NoticeTone.Success,
                                ),
                            )
                        }
                    },
                )
            }
        }

        FooterDisclaimer(
            "校园通知由各官网公开页面抓取，内容与链接以原页面为准；正文为纯文本，" +
                "图片与表格请在浏览器中查看。",
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

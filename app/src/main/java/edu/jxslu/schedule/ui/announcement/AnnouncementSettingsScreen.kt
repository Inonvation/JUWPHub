package edu.jxslu.schedule.ui.announcement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import edu.jxslu.schedule.ui.common.AppleEdgePage
import edu.jxslu.schedule.ui.common.FooterDisclaimer
import edu.jxslu.schedule.ui.common.SettingItem
import edu.jxslu.schedule.ui.common.SettingSwitchRow
import edu.jxslu.schedule.ui.common.SettingsNote
import edu.jxslu.schedule.ui.common.SettingsSection
import edu.jxslu.schedule.ui.common.appleEdgeInnerPadding
import edu.jxslu.schedule.ui.common.appleEdgeOuterPadding
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import edu.jxslu.schedule.ui.theme.apple.rememberAppleTopBarEdgeProgress
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import me.rerere.hugeicons.HugeIcons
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
    val scope = rememberCoroutineScope()
    val visible by prefs.campusNoticeVisible.collectAsStateWithLifecycle(initialValue = true)
    val sources by prefs.campusNoticeSources.collectAsStateWithLifecycle(
        initialValue = CampusNoticeRules.DEFAULT_SOURCE_IDS,
    )
    val reminder by prefs.campusNoticeTodayReminder.collectAsStateWithLifecycle(initialValue = false)
    val apple = LocalAppleStyle.current
    val scrollState = rememberScrollState()
    val glassEdge = rememberAppleTopBarEdgeProgress(scrollState)

    AppleEdgePage(
        title = "通知设置",
        onBack = onBack,
        progress = { glassEdge.value },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .appleEdgeOuterPadding(apple, padding)
                .verticalScroll(scrollState)
                .appleEdgeInnerPadding(apple, padding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SettingsSection(title = "校园通知") {
                SettingSwitchRow(
                    title = "显示校园通知",
                    subtitle = "在公告页显示「校园通知」页签；关闭后不抓取、不计未读",
                    checked = visible,
                    onCheckedChange = { value ->
                        scope.launch { prefs.setCampusNoticeVisible(value) }
                    },
                    icon = HugeIcons.Global,
                )
                SettingsNote("通知来自学校各官网公开栏目，非本应用发布。")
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
                    SettingsNote("取消勾选后不再抓取该来源，也不计入未读；至少保留一个。")
                }

                SettingsSection(title = "今日页提醒") {
                    SettingSwitchRow(
                        title = "官网有新通知时在今日页提醒",
                        subtitle = "在收件箱下方显示最新一条，24 小时后自动隐藏",
                        checked = reminder,
                        onCheckedChange = { value ->
                            scope.launch { prefs.setCampusNoticeTodayReminder(value) }
                        },
                        icon = HugeIcons.Notification01,
                    )
                    SettingsNote("只在打开应用时检查，不做后台轮询；点开或 24 小时后消失。")
                }
            }

            FooterDisclaimer(
                "校园通知由各官网公开页面抓取，内容与链接以原页面为准；正文为纯文本，" +
                    "图片与表格请在浏览器中查看。",
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

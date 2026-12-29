package edu.jxslu.schedule.ui.inbox

import android.content.Context
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.SubpageScreen
import edu.jxslu.schedule.data.local.InboxMessageEntity
import edu.jxslu.schedule.data.repo.AiApplyRecord
import edu.jxslu.schedule.domain.InboxKeys
import edu.jxslu.schedule.domain.InboxKind
import edu.jxslu.schedule.domain.ScheduleDiff

/**
 * 收件箱一条消息的二级页落点（2026-12-30）：返回（页面, focusItemId），认不出路由返回 null。
 * 收件箱页与今日页收件箱卡共用这一份（两处各写迟早漂）。
 *
 * 2026-12-30 之前入箱的 `SCHEDULE_CHANGE` 消息 route 写的还是 `SCHEDULE_CHANGES`（处置页）、
 * 也没带 focusItemId——自动合并后待处置缓存是空的，点开只有空态。这里按消息去重键里的
 * 差异指纹（`schedule|<fingerprintOf(changes)>`）回查「调课记录」：匹配到那次自动合并的
 * 记录就直达 `AI_HISTORY` 并展开它的明细弹窗。纯冲突（没合并、没落记录）的消息匹配不到，
 * 仍落处置页；混合轮（部分合并 + 部分待确认）的指纹含未合并项，同样匹配不到，落处置页
 * 正好对得上待确认的缓存。
 */
internal fun inboxLanding(context: Context, msg: InboxMessageEntity): Pair<SubpageScreen, String?>? {
    val target = SubpageScreen.entries.firstOrNull { it.name == msg.route }
    if (msg.kind == InboxKind.SCHEDULE_CHANGE.name && msg.route == SubpageScreen.SCHEDULE_CHANGES.name) {
        val recordId = scheduleChangeRecordId(Graph.aiApplyHistoryStore(context).state.value, msg.dedupeKey)
        if (recordId != null) return SubpageScreen.AI_HISTORY to recordId.toString()
    }
    return target?.let { it to msg.focusItemId }
}

/**
 * 按消息去重键的指纹找那次自动合并写下的调课记录 id（纯函数，`InboxLandingTest` 钉住）。
 * 去重键 = [InboxKeys.SCHEDULE_PREFIX] + `ScheduleDiff.fingerprintOf(changes)`；记录里存的
 * 是本次**落库**的差异，两者同源。找不到（冲突轮 / 混合轮 / 记录已轮换掉）返回 null。
 */
internal fun scheduleChangeRecordId(records: List<AiApplyRecord>, dedupeKey: String): Long? {
    val prefix = InboxKeys.SCHEDULE_PREFIX
    if (!dedupeKey.startsWith(prefix)) return null
    val fp = dedupeKey.removePrefix(prefix)
    return records.firstOrNull { record ->
        record.source == AiApplyRecord.SOURCE_DETECT &&
            ScheduleDiff.fingerprintOf(record.changes.mapNotNull { it.toChange() }) == fp
    }?.id
}

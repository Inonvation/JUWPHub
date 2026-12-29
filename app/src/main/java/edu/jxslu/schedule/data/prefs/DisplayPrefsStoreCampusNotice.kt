package edu.jxslu.schedule.data.prefs

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import edu.jxslu.schedule.domain.CampusNoticeRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * 校园通知相关偏好（DESIGN §4.53）：从 [DisplayPrefsStore] 拆出，按功能聚在一处。
 *
 * - 显示开关：关掉后公告页不出现「校园通知」页签、不抓取、不计未读、不提醒。
 * - 来源勾选：只抓/只显示勾选的来源；未勾选的来源仍留在库里，重新勾选即恢复。
 * - 今日页提醒：默认关（通知是打扰型能力，同问渠活动提醒口径）。
 */

private val KEY_CAMPUS_NOTICE_VISIBLE = booleanPreferencesKey("campus_notice_visible")
private val KEY_CAMPUS_NOTICE_SOURCES = stringSetPreferencesKey("campus_notice_sources")
private val KEY_CAMPUS_NOTICE_TODAY_REMINDER = booleanPreferencesKey("campus_notice_today_reminder")
private val KEY_CAMPUS_NOTICE_BASELINE_DONE = booleanPreferencesKey("campus_notice_baseline_done")
private val KEY_CAMPUS_NOTICE_SOURCES_MIGRATED = booleanPreferencesKey("campus_notice_sources_migrated")
private val KEY_CAMPUS_NOTICE_BASELINED_SOURCES = stringSetPreferencesKey("campus_notice_baselined_sources")
private val KEY_CAMPUS_NOTICE_BODY_VERSION = intPreferencesKey("campus_notice_body_version")

/**
 * 第一批只有教务处 + 创新创业学院两个来源，当时「默认全选」落盘的集合就是这两个 id。
 * 后来加了来源，需要把这份「没动过的默认值」一次性扩成新的默认集合；用户手动改过的集合不动。
 */
private val LEGACY_DEFAULT_SOURCE_IDS = setOf("jw_tzgg", "cxcy_tzgg")

/** 是否显示校园通知。默认开。 */
val DisplayPrefsStore.campusNoticeVisible: Flow<Boolean>
    get() = cachedFlow("campusNoticeVisible") {
        context.displayDataStore.data.map { p -> p[KEY_CAMPUS_NOTICE_VISIBLE] ?: true }
    }

suspend fun DisplayPrefsStore.setCampusNoticeVisible(value: Boolean) {
    context.displayDataStore.edit { it[KEY_CAMPUS_NOTICE_VISIBLE] = value }
}

/** 勾选的来源 id 集合。默认全部来源；读到的 id 若已下线（不在 [CampusNoticeRules.SOURCES]）由仓库层过滤。 */
val DisplayPrefsStore.campusNoticeSources: Flow<Set<String>>
    get() = cachedFlow("campusNoticeSources") {
        context.displayDataStore.data.map { p ->
            val stored = p[KEY_CAMPUS_NOTICE_SOURCES]
            val untouchedLegacy = stored == LEGACY_DEFAULT_SOURCE_IDS &&
                p[KEY_CAMPUS_NOTICE_SOURCES_MIGRATED] != true
            // 空集合按默认处理：来源不允许全关，落盘成空只可能是异常写入，别让页面变成「一个都没有」。
            if (stored.isNullOrEmpty() || untouchedLegacy) CampusNoticeRules.DEFAULT_SOURCE_IDS else stored
        }
    }

suspend fun DisplayPrefsStore.setCampusNoticeSources(ids: Set<String>) {
    context.displayDataStore.edit { it[KEY_CAMPUS_NOTICE_SOURCES] = ids }
}

/**
 * 来源扩充的一次性迁移：落盘的集合还是旧的两来源默认值时，换成新默认集合并打迁移标记。
 * 用户自己勾过的集合（哪怕恰好等于旧默认）在标记之后不会再被覆盖。
 */
suspend fun DisplayPrefsStore.migrateCampusNoticeSources() {
    val p = context.displayDataStore.data.first()
    if (p[KEY_CAMPUS_NOTICE_SOURCES_MIGRATED] == true) return
    val stored = p[KEY_CAMPUS_NOTICE_SOURCES]
    context.displayDataStore.edit {
        if (stored == null || stored == LEGACY_DEFAULT_SOURCE_IDS) {
            it[KEY_CAMPUS_NOTICE_SOURCES] = CampusNoticeRules.DEFAULT_SOURCE_IDS
        }
        it[KEY_CAMPUS_NOTICE_SOURCES_MIGRATED] = true
    }
}

/** 今日页提醒开关（在收件箱下方显示最新一条新通知，24 小时后自动隐藏）。默认关。 */
val DisplayPrefsStore.campusNoticeTodayReminder: Flow<Boolean>
    get() = cachedFlow("campusNoticeTodayReminder") {
        context.displayDataStore.data.map { p -> p[KEY_CAMPUS_NOTICE_TODAY_REMINDER] ?: false }
    }

suspend fun DisplayPrefsStore.setCampusNoticeTodayReminder(value: Boolean) {
    context.displayDataStore.edit { it[KEY_CAMPUS_NOTICE_TODAY_REMINDER] = value }
}

/**
 * 首次抓取基线是否已建立。**没有建立时抓到的条目全部按已读写入**——否则第一次打开
 * 就一次冒出上百条未读，角标直接 99+。用独立标记而不是「表里有没有数据」判断，
 * 理由同公告的 `notices_baseline_done`：首次抓取恰好一条都没抓到的话，不能把下一次
 * 真正的首批通知误当成基线全部标已读。
 */
suspend fun DisplayPrefsStore.campusNoticeBaselineDone(): Boolean =
    context.displayDataStore.data.first()[KEY_CAMPUS_NOTICE_BASELINE_DONE] ?: false

suspend fun DisplayPrefsStore.setCampusNoticeBaselineDone() {
    context.displayDataStore.edit { it[KEY_CAMPUS_NOTICE_BASELINE_DONE] = true }
}

/**
 * 已经建过基线的来源 id 集合；**null = 这套按来源记账的基线还没初始化**（旧版只有全局开关）。
 *
 * 一个来源第一次抓到时，抓到的那批是「历史存量」、全部按已读写入，之后新出现的才是未读；
 * 新加的来源（如第二批扩进来的学工处 / 研究生院 / 财务处）第一次抓取同样算基线，
 * 不会把旧通知一次性变成未读角标。
 */
suspend fun DisplayPrefsStore.campusNoticeBaselinedSources(): Set<String>? =
    context.displayDataStore.data.first()[KEY_CAMPUS_NOTICE_BASELINED_SOURCES]?.toSet()

suspend fun DisplayPrefsStore.setCampusNoticeBaselinedSources(ids: Set<String>) {
    context.displayDataStore.edit { it[KEY_CAMPUS_NOTICE_BASELINED_SOURCES] = ids }
}

/** 本地已缓存正文的解析版本（0 = 从没写过）。与 [CampusNoticeRules.BODY_PARSER_VERSION] 不一致就清缓存。 */
suspend fun DisplayPrefsStore.campusNoticeBodyVersion(): Int =
    context.displayDataStore.data.first()[KEY_CAMPUS_NOTICE_BODY_VERSION] ?: 0

suspend fun DisplayPrefsStore.setCampusNoticeBodyVersion(version: Int) {
    context.displayDataStore.edit { it[KEY_CAMPUS_NOTICE_BODY_VERSION] = version }
}

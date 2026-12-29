package edu.jxslu.schedule.data.prefs

import kotlinx.coroutines.flow.Flow

/**
 * 校园通知仓库需要的偏好能力。抽成接口是为了让 [edu.jxslu.schedule.data.repo.CampusNoticeRepository]
 * 能在 JVM 单测里用假实现跑基线 / 提醒 / 清理这些分支——生产实现见 [DisplayCampusNoticePrefs]。
 */
interface CampusNoticePrefs {
    val visible: Flow<Boolean>
    val sources: Flow<Set<String>>
    val reminder: Flow<Boolean>
    suspend fun migrateSources()
    suspend fun baselineDone(): Boolean
    suspend fun setBaselineDone()
    suspend fun baselinedSources(): Set<String>?
    suspend fun setBaselinedSources(ids: Set<String>)
    suspend fun bodyVersion(): Int
    suspend fun setBodyVersion(version: Int)
}

/** 生产实现：把能力接到 [DisplayPrefsStore] 的扩展属性 / 函数上。 */
class DisplayCampusNoticePrefs(private val store: DisplayPrefsStore) : CampusNoticePrefs {
    override val visible: Flow<Boolean> get() = store.campusNoticeVisible
    override val sources: Flow<Set<String>> get() = store.campusNoticeSources
    override val reminder: Flow<Boolean> get() = store.campusNoticeTodayReminder
    override suspend fun migrateSources() = store.migrateCampusNoticeSources()
    override suspend fun baselineDone(): Boolean = store.campusNoticeBaselineDone()
    override suspend fun setBaselineDone() = store.setCampusNoticeBaselineDone()
    override suspend fun baselinedSources(): Set<String>? = store.campusNoticeBaselinedSources()
    override suspend fun setBaselinedSources(ids: Set<String>) = store.setCampusNoticeBaselinedSources(ids)
    override suspend fun bodyVersion(): Int = store.campusNoticeBodyVersion()
    override suspend fun setBodyVersion(version: Int) = store.setCampusNoticeBodyVersion(version)
}

package edu.jxslu.schedule.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import edu.jxslu.schedule.domain.Announcement
import edu.jxslu.schedule.domain.AnnouncementNotice
import edu.jxslu.schedule.domain.AnnouncementRelease
import edu.jxslu.schedule.domain.NoticeLevel
import kotlinx.coroutines.flow.Flow
import java.util.Locale

/**
 * 应用公告（DESIGN §4.53，表 `announcement_notices`，DB v22）。
 *
 * 公告只增不删：表上没有 delete 方法、没有过期列，仓库层也不提供清理。
 * 远端 feed 里去掉某条，只会停止给新安装用户投递，已落库的行原样保留。
 * 实体列不写 Kotlin 默认值（避免 Room 预期 schema 多出 DEFAULT；迁移建表逐字对齐）。
 */
@Entity(tableName = "announcement_notices")
data class AnnouncementNoticeEntity(
    @PrimaryKey val id: String,
    val title: String,
    /** Markdown 原文。 */
    val body: String,
    val publishedAt: Long,
    /** [NoticeLevel] 的小写名：normal / important。 */
    val level: String,
    val linkLabel: String?,
    val linkUrl: String?,
    /** null = 未读。 */
    val readAt: Long?,
) {
    fun toDomain(): AnnouncementNotice = AnnouncementNotice(
        id = id,
        title = title,
        body = body,
        publishedAt = publishedAt,
        level = if (level.lowercase(Locale.ROOT) == "important") NoticeLevel.Important else NoticeLevel.Normal,
        linkLabel = linkLabel,
        linkUrl = linkUrl,
        readAt = readAt,
    )

    companion object {
        fun of(notice: AnnouncementNotice): AnnouncementNoticeEntity = AnnouncementNoticeEntity(
            id = notice.id,
            title = notice.title,
            body = notice.body,
            publishedAt = notice.publishedAt,
            level = notice.level.name.lowercase(Locale.ROOT),
            linkLabel = notice.linkLabel,
            linkUrl = notice.linkUrl,
            readAt = notice.readAt,
        )
    }
}

/**
 * 版本更新日志（DESIGN §4.53，表 `announcement_releases`，DB v22）。
 * 版本号是主键；同样只增不删、不清理。
 */
@Entity(tableName = "announcement_releases")
data class AnnouncementReleaseEntity(
    @PrimaryKey val version: String,
    /** yyyy-MM-dd（Asia/Shanghai）。 */
    val releasedAt: String,
    /** Markdown 原文。 */
    val notes: String,
    /** null = 未读。 */
    val readAt: Long?,
) {
    fun toDomain(): AnnouncementRelease = AnnouncementRelease(
        version = version,
        releasedAt = releasedAt,
        notes = Announcement.stripReleaseDisclaimer(notes),
        readAt = readAt,
    )

    companion object {
        fun of(release: AnnouncementRelease): AnnouncementReleaseEntity = AnnouncementReleaseEntity(
            version = release.version,
            releasedAt = release.releasedAt,
            notes = release.notes,
            readAt = release.readAt,
        )
    }
}

/**
 * 公告模块的极小元数据表（目前只存 `notices_baseline_done`）：
 * 首次成功拉到 feed 时把当时已有的公告标为已读基线，之后新发布的公告才未读。
 * 用独立表而不是 `noticeCount == 0` 判断，否则 feed 一开始没有公告时，
 * 第一条真正的新公告会被误当成历史基线直接标已读、永远不弹窗。
 */
@Entity(tableName = "announcement_meta")
data class AnnouncementMetaEntity(
    @PrimaryKey val key: String,
    val value: String,
)

/**
 * 公告与版本日志的本地表。**故意没有任何 DELETE**：不可删除是功能约束，不是 UI 约定。
 * 冲突插入用 IGNORE：同一 id / version 重复拉到不覆盖正文，也不改变已读状态。
 */
@Dao
interface AnnouncementDao {
    @Query("SELECT * FROM announcement_notices ORDER BY publishedAt DESC, id DESC")
    fun observeNotices(): Flow<List<AnnouncementNoticeEntity>>

    @Query("SELECT * FROM announcement_releases")
    fun observeReleases(): Flow<List<AnnouncementReleaseEntity>>

    @Query("SELECT * FROM announcement_notices WHERE readAt IS NULL ORDER BY publishedAt ASC, id ASC")
    suspend fun unreadNotices(): List<AnnouncementNoticeEntity>

    @Query("SELECT * FROM announcement_releases WHERE readAt IS NULL AND version = :version LIMIT 1")
    suspend fun unreadRelease(version: String): AnnouncementReleaseEntity?

    @Query("SELECT version FROM announcement_releases")
    suspend fun releaseVersions(): List<String>

    @Query("SELECT COUNT(*) FROM announcement_releases")
    suspend fun releaseCount(): Int

    @Query("SELECT COUNT(*) FROM announcement_notices")
    suspend fun noticeCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNotices(rows: List<AnnouncementNoticeEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReleases(rows: List<AnnouncementReleaseEntity>)

    @Query("SELECT value FROM announcement_meta WHERE key = :key")
    suspend fun meta(key: String): String?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMeta(row: AnnouncementMetaEntity)

    @Query("UPDATE announcement_notices SET readAt = :readAt WHERE id = :id AND readAt IS NULL")
    suspend fun markNoticeRead(id: String, readAt: Long)

    @Query("UPDATE announcement_releases SET readAt = :readAt WHERE version = :version AND readAt IS NULL")
    suspend fun markReleaseRead(version: String, readAt: Long)

    @Query("UPDATE announcement_notices SET readAt = :readAt WHERE readAt IS NULL")
    suspend fun markAllNoticesRead(readAt: Long)

    @Query("UPDATE announcement_releases SET readAt = :readAt WHERE readAt IS NULL")
    suspend fun markAllReleasesRead(readAt: Long)
}

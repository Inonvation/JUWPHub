package edu.jxslu.schedule.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import edu.jxslu.schedule.domain.CampusNotice
import edu.jxslu.schedule.domain.CampusNoticeRules
import kotlinx.coroutines.flow.Flow

/**
 * 学校官网通知（表 `campus_notices`，DB v23）。
 *
 * 主键是业务键 `<来源 id>|<文章 id>`：同一条重复抓到走 IGNORE，不覆盖已抓到的正文、
 * 不改已读状态与提醒时刻。与公告表不同，这里允许清理（第三方内容会改版/下线），
 * 但目前只做「保留最近条目」的轻量清理，见 [CampusNoticeRepository]。
 *
 * 实体列不写 Kotlin 默认值（避免 Room 预期 schema 多出 DEFAULT；迁移建表逐字对齐）。
 */
@Entity(
    tableName = "campus_notices",
    indices = [Index(value = ["publishedAt"])],
)
data class CampusNoticeEntity(
    @PrimaryKey val key: String,
    val sourceId: String,
    val articleId: String,
    val title: String,
    val url: String,
    val publishedAt: Long,
    val fetchedAt: Long,
    /** null = 未读。 */
    val readAt: Long?,
    /** 详情正文纯文本；null = 还没打开过。 */
    val bodyText: String?,
    val bodyFetchedAt: Long?,
    /** 附件列表（每行 `名称\t地址`，见 [CampusNoticeRules.encodeAttachments]）；null = 还没抓过详情。 */
    val attachments: String?,
    /** 正文图片数量；null = 还没抓过详情。 */
    val imageCount: Int?,
    /** 今日页提醒的展示时刻；null = 没提醒过。 */
    val promotedAt: Long?,
) {
    fun toDomain(): CampusNotice = CampusNotice(
        key = key,
        sourceId = sourceId,
        sourceLabel = CampusNoticeRules.source(sourceId)?.label ?: sourceId,
        title = title,
        url = url,
        publishedAt = publishedAt,
        readAt = readAt,
        bodyText = bodyText,
        attachments = CampusNoticeRules.decodeAttachments(attachments),
        imageCount = imageCount ?: 0,
        promotedAt = promotedAt,
    )
}

@Dao
interface CampusNoticeDao {

    /** 全部来源的条目，按发布日期倒序（同日按 key 倒序，保证刷新后顺序稳定）。 */
    @Query("SELECT * FROM campus_notices ORDER BY publishedAt DESC, key DESC")
    fun observeAll(): Flow<List<CampusNoticeEntity>>

    @Query("SELECT * FROM campus_notices WHERE key = :key LIMIT 1")
    suspend fun find(key: String): CampusNoticeEntity?

    /** 返回每行 rowId，冲突被 IGNORE 的那行返回 -1（调用方据此判断哪些是新条目）。 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(rows: List<CampusNoticeEntity>): List<Long>

    @Query("UPDATE campus_notices SET readAt = :readAt WHERE key = :key AND readAt IS NULL")
    suspend fun markRead(key: String, readAt: Long)

    @Query("UPDATE campus_notices SET readAt = :readAt WHERE readAt IS NULL AND sourceId IN (:sourceIds)")
    suspend fun markAllRead(sourceIds: List<String>, readAt: Long)

    @Query(
        "UPDATE campus_notices SET title = :title, bodyText = :bodyText, bodyFetchedAt = :now, " +
            "attachments = :attachments, imageCount = :imageCount WHERE key = :key",
    )
    suspend fun saveBody(
        key: String,
        title: String,
        bodyText: String,
        attachments: String,
        imageCount: Int,
        now: Long,
    )

    @Query("UPDATE campus_notices SET promotedAt = NULL WHERE promotedAt IS NOT NULL AND key != :key")
    suspend fun clearOtherPromoted(key: String)

    @Query("UPDATE campus_notices SET promotedAt = :now WHERE key = :key")
    suspend fun promote(key: String, now: Long)

    @Query("UPDATE campus_notices SET promotedAt = NULL WHERE key = :key")
    suspend fun clearPromoted(key: String)

    @Query("SELECT DISTINCT sourceId FROM campus_notices")
    suspend fun distinctSourceIds(): List<String>

    @Query("UPDATE campus_notices SET readAt = :now WHERE readAt IS NULL")
    suspend fun markAllExistingRead(now: Long)

    @Query(
        "UPDATE campus_notices SET bodyText = NULL, bodyFetchedAt = NULL, " +
            "attachments = NULL, imageCount = NULL WHERE bodyText IS NOT NULL",
    )
    suspend fun clearBodies()

    /** 每来源只留最近 [keep] 条（按发布日期倒序），超出的直接删（第三方缓存，可重抓）。 */
    @Query(
        "DELETE FROM campus_notices WHERE sourceId = :sourceId AND key NOT IN (" +
            "SELECT key FROM campus_notices WHERE sourceId = :sourceId " +
            "ORDER BY publishedAt DESC, key DESC LIMIT :keep)",
    )
    suspend fun pruneSource(sourceId: String, keep: Int)

    /** 删掉发布日期早于 [cutoff] 的条目（保留期 90 天）。 */
    @Query("DELETE FROM campus_notices WHERE publishedAt < :cutoff")
    suspend fun pruneBefore(cutoff: Long)

    /** 带正文缓存的条目（算「清除缓存」要清掉多少字节用）。 */
    @Query("SELECT * FROM campus_notices WHERE bodyText IS NOT NULL")
    suspend fun rowsWithBody(): List<CampusNoticeEntity>
}

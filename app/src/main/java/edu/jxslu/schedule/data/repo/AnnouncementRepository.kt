package edu.jxslu.schedule.data.repo

import edu.jxslu.schedule.data.local.AnnouncementDao
import edu.jxslu.schedule.data.local.AnnouncementMetaEntity
import edu.jxslu.schedule.data.local.AnnouncementNoticeEntity
import edu.jxslu.schedule.data.local.AnnouncementReleaseEntity
import edu.jxslu.schedule.domain.Announcement
import edu.jxslu.schedule.domain.AnnouncementFeed
import edu.jxslu.schedule.domain.AnnouncementNotice
import edu.jxslu.schedule.domain.AnnouncementPopup
import edu.jxslu.schedule.domain.AnnouncementRelease
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** 公告中心组装的只读快照；[unreadCount] 同时驱动今日页角标和「全部已读」可用态。 */
data class AnnouncementSnapshot(
    val notices: List<AnnouncementNotice>,
    val releases: List<AnnouncementRelease>,
) {
    val unreadCount: Int = notices.count { it.readAt == null } + releases.count { it.readAt == null }
}

/**
 * 公告与版本日志的本地仓库（DESIGN §4.53）。
 *
 * 合并纪律：只插入不存在的 `id` / `version`（DAO 使用 IGNORE），已有行不覆盖正文、
 * 不改变已读状态；没有删除与清理入口，远端 feed 删条目不影响本机历史。
 * 首次成功拉 feed 时把当时已有的公告标为已读基线（只做一次，记在 announcement_meta），
 * 之后新公告一律未读；版本日志的基线由构建时打进 APK 的离线 feed 在
 * [seedBundled] 中建立；asset 缺失或损坏时，[applyFeed] 在本地无任何日志的情况下
 * 把首次远端 feed 当作已读基线，避免历史版本全部变成未读。
 */
class AnnouncementRepository(
    private val dao: AnnouncementDao,
    private val bundledFeed: () -> String?,
) {
    val snapshot: Flow<AnnouncementSnapshot> = combine(
        dao.observeNotices(),
        dao.observeReleases(),
    ) { notices, releases ->
        AnnouncementSnapshot(
            notices = notices.map { it.toDomain() },
            releases = Announcement.releasesNewestFirst(releases.map { it.toDomain() }),
        )
    }

    /**
     * 把构建时打包的版本日志作为离线基线写入。
     *
     * 第一次执行（releaseCount == 0）时全部视为已读：新安装、以及首次升级到带公告功能的
     * 版本，不会因历史日志弹一屏窗。之后升级到更高版本时，新的版本日志以未读插入，
     * 冷启动弹窗因此能展示「本次更新内容」。
     */
    suspend fun seedBundled(now: Long) {
        val feed = bundledFeed()?.let(Announcement::parseBundled) ?: return
        if (feed.releases.isEmpty()) return
        val hasHistory = dao.releaseCount() > 0
        val rows = feed.releases.map { release ->
            AnnouncementReleaseEntity.of(release.copy(readAt = if (hasHistory) null else now))
        }
        dao.insertReleases(rows)
    }

    /**
     * 合并一次成功的远端 feed。
     *
     * 公告基线只在第一次成功同步时建立：当时 feed 里已有的公告全部已读；之后新增的才未读。
     * 版本日志：已有版本由 IGNORE 原样保留；本地没有任何日志时，本次 feed 全部按已读基线
     * 写入（离线 asset 缺失 / 损坏的兜底）；之后 feed 里新出现的版本（含更高版本）未读。
     */
    suspend fun applyFeed(feed: AnnouncementFeed, now: Long) {
        val baselineDone = dao.meta(KEY_NOTICE_BASELINE) != null
        val hasReleaseHistory = dao.releaseCount() > 0
        if (feed.notices.isNotEmpty()) {
            val rows = feed.notices.map { notice ->
                AnnouncementNoticeEntity.of(notice.copy(readAt = if (baselineDone) null else now))
            }
            dao.insertNotices(rows)
        }
        if (!baselineDone) dao.insertMeta(AnnouncementMetaEntity(KEY_NOTICE_BASELINE, "1"))
        if (feed.releases.isNotEmpty()) {
            dao.insertReleases(
                feed.releases.map {
                    AnnouncementReleaseEntity.of(it.copy(readAt = if (hasReleaseHistory) null else now))
                },
            )
        }
    }

    /** 标记单条已读（弹窗「我知道了」）。key 来自 [AnnouncementNotice.key] / [AnnouncementRelease.key]。 */
    suspend fun markRead(key: String, now: Long) {
        if (key.startsWith("notice:")) {
            dao.markNoticeRead(key.removePrefix("notice:"), now)
        } else if (key.startsWith("release:")) {
            dao.markReleaseRead(key.removePrefix("release:"), now)
        }
    }

    /** 一键全部已读：公告与版本日志一起清，不删除任何行。 */
    suspend fun markAllRead(now: Long) {
        dao.markAllNoticesRead(now)
        dao.markAllReleasesRead(now)
    }

    /** 只清软件公告页签的未读（顶栏「全部已读」按当前页签分发）。 */
    suspend fun markNoticesRead(now: Long) {
        dao.markAllNoticesRead(now)
    }

    /** 只清更新公告页签的未读。 */
    suspend fun markReleasesRead(now: Long) {
        dao.markAllReleasesRead(now)
    }

    /**
     * 本次冷启动要逐条确认的队列：当前安装版本的未读日志（升级后看「本次更新内容」）
     * 排最前，随后是全部未读公告（旧→新）。更高版本、历史版本日志不弹窗。
     */
    suspend fun pendingPopups(currentVersionName: String): List<AnnouncementPopup> {
        val current = Announcement.normalizeVersion(currentVersionName)
        return Announcement.buildPopupQueue(
            unreadNotices = dao.unreadNotices().map { it.toDomain() },
            currentRelease = dao.unreadRelease(current)?.toDomain(),
        )
    }

    private companion object {
        const val KEY_NOTICE_BASELINE = "notices_baseline_done"
    }
}

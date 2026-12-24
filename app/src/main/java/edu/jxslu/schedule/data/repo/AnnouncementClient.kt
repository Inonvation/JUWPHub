package edu.jxslu.schedule.data.repo

import edu.jxslu.schedule.data.net.AppHttp
import edu.jxslu.schedule.domain.Announcement
import edu.jxslu.schedule.domain.AnnouncementFeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * 公告 feed 的网络执行：并发对冲取首个通过的仓库镜像源。
 * 调度、首次基线、已读与弹窗队列在 [AnnouncementCenter] / [AnnouncementRepository]；
 * 本类只负责一次取数，任何失败都返回 null（不抛、不弹窗）。
 */
open class AnnouncementClient {
    private val http: OkHttpClient = AppHttp.base.newBuilder()
        .callTimeout(ATTEMPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    open suspend fun fetchFeed(): AnnouncementFeed? = withContext(Dispatchers.IO) {
        MirrorHedgeFetcher(http, Announcement.LIST_URLS, TAG)
            .firstValid(Announcement::parseFeed)
    }

    private companion object {
        const val TAG = "Announcement"
        const val ATTEMPT_TIMEOUT_SECONDS = 4L
    }
}

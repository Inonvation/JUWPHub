package edu.jxslu.schedule.data.repo

import edu.jxslu.schedule.BuildConfig
import edu.jxslu.schedule.data.net.AppHttp
import edu.jxslu.schedule.domain.UpdateCheck
import edu.jxslu.schedule.domain.UpdateManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * 检查更新的网络执行：拉版本清单、解析、比对版本。
 *
 * 取数采用「对冲请求」：[MirrorHedgeFetcher] 主源立即发，900ms 内没有合法响应就并行启动
 * 备用源；首个合法清单胜出并取消其余请求，整轮 6 秒封顶。此前逐源串行、
 * 每源最多 10 秒，前一个源卡住就要白等 10 秒，最坏会超过 50 秒。
 *
 * 调度、退避与「稍后更新」在 [UpdateCenter]；本类只负责一次网络检查，不落盘。
 */
class UpdateCheckClient(private val currentVersionName: String) {

    constructor() : this(BuildConfig.VERSION_NAME)

    // 清单只有几 KB，4 秒足够覆盖一次正常 TLS + 下载；慢尾交给备用源，不拖整轮。
    private val http: OkHttpClient = AppHttp.base.newBuilder()
        .callTimeout(ATTEMPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    /**
     * 执行一次检查。**任何失败都不抛**：全源失败返回 [UpdateCheckResult.Failed]，
     * 由调用方决定静默、短退避重试或给手动检查提示。
     */
    suspend fun check(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val latest = fetchFirstAvailableManifest()
        when {
            latest == null -> UpdateCheckResult.Failed(UpdateCheckResult.FailReason.Network)
            !UpdateCheck.isNewer(latest.version, currentVersionName) -> UpdateCheckResult.UpToDate(latest)
            else -> UpdateCheckResult.UpdateAvailable(latest)
        }
    }

    /**
     * 并发对冲取首个合法清单。
     *
     * 最多同时挂两个请求；任一个失败立刻补下一个源，任一个成功立刻返回并取消其余
     * 正在飞的 OkHttp Call。用 `enqueue` 而不是阻塞 `execute()`，取消能真正落到连接上。
     */
    private suspend fun fetchFirstAvailableManifest(): UpdateManifest? {
        return MirrorHedgeFetcher(http, UpdateCheck.LIST_URLS, TAG)
            .firstValid(UpdateCheck::parseManifest)
    }

    private companion object {
        const val TAG = "UpdateCheck"
        const val ATTEMPT_TIMEOUT_SECONDS = 4L
    }
}

/** 一次检查的结论（UI 按此给提示与详情弹层）。 */
sealed interface UpdateCheckResult {

    /** 已是最新（含解析到的清单，供手动检查给结果文案）。 */
    data class UpToDate(val latest: UpdateManifest) : UpdateCheckResult

    /** 有新版本：自动路径交今日页更新卡，手动路径打开详情弹层。 */
    data class UpdateAvailable(val latest: UpdateManifest) : UpdateCheckResult

    /** 检查失败。 */
    data class Failed(val reason: FailReason) : UpdateCheckResult

    /** 失败原因细分（文案由 UI 出；当前实际只有网络一类）。 */
    enum class FailReason {
        /** 所有清单源都不可达 / 内容不合法。 */
        Network,
    }
}

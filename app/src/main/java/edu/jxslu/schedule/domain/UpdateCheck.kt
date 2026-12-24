package edu.jxslu.schedule.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 检查更新的取数与判定规则（DESIGN §3.3）。
 *
 * 数据源 = 开发者仓库镜像 `docs-public/update/latest.json`（同校历 §4.34 的公开仓库
 * 镜像模式），**不请求 api.github.com**——GitHub API 域名国内直连经常不通。清单走
 * [RepoMirror.freshUrls] 的即时源（两个加速源 + raw，排除有小时级缓存的 jsDelivr），
 * 由客户端并发对冲取首个合法响应；直链本身由发版口径推出（tag = versionName、资产名
 * `JUWPHub-<版本>.apk`，见 `.agents/skills/publish-release/SKILL.md`），
 * 不需要查 API。
 *
 * 镜像下载链接 = 镜像前缀 + GitHub 直链（gh-proxy 类服务的标准拼法）。清单可用
 * `mirrorPrefixes` 按优先级给出多个前缀，旧版客户端只认 `mirrorPrefix`（= 列表第一个）；
 * 前缀是时常会变/下线的公共第三方服务，所以放清单里维护：失效时改 JSON 即可，不用发版。
 * 新客户端点下载前并发探测全部前缀，挑首个真能取到 APK 的。镜像是第三方通道，真实性
 * 只能靠 SHA-256 自证——清单里的值来自发版流程对 APK 的 `Get-FileHash`，UI 展示出来供用户核对。
 *
 * 本对象只放纯判定（解析、比对、拼链接），网络在 `data/repo/UpdateCheckClient`。
 * 纯 Kotlin，JVM 可测。
 */
object UpdateCheck {

    /** 清单在仓库内的相对路径（多源完整地址由 [RepoMirror] 拼出）。 */
    private const val MANIFEST_PATH = "docs-public/update/latest.json"

    /**
     * App 侧并发对冲的清单地址（首个合法响应即用）。
     *
     * 版本判断不能吃 jsDelivr 的小时级分支缓存：旧清单会把新版本误判成「已是最新」，
     * 所以更新检查只用即时源，不走 [RepoMirror.urls] 的完整 CDN 列表。
     */
    val LIST_URLS: List<String> = RepoMirror.freshUrls(MANIFEST_PATH)

    /** 同一进程里两次自动检查的最小间隔；回前台更频繁时不重复发请求。 */
    const val AUTO_CHECK_INTERVAL_MILLIS: Long = 10L * 60L * 1000L

    /** 「稍后更新」的延后时长：只压住同一版本的自动提醒，不做永久忽略。 */
    const val SNOOZE_DURATION_MILLIS: Long = 24L * 60L * 60L * 1000L

    /** 自动检查失败后的首次重试间隔；连续失败按指数增长，封顶 [RETRY_MAX_MILLIS]。 */
    const val RETRY_BASE_MILLIS: Long = 30L * 1000L
    const val RETRY_MAX_MILLIS: Long = 30L * 60L * 1000L

    /** GitHub 直链前缀：`releases/download/<版本>/<资产名>`。 */
    private const val DOWNLOAD_BASE: String =
        "https://github.com/Inonvation/JUWPHub/releases/download"

    /** 发版 APK 资产命名（发版流程重命名步骤的口径，纯 ASCII）。 */
    private const val APK_NAME_TEMPLATE: String = "JUWPHub-%s.apk"

    /** 清单限长：远超实际大小（<2KB），只挡被改坏的巨型响应。 */
    private const val MAX_MANIFEST_BYTES = 512 * 1024

    /** latest.json 的形状（宽容解析：GitHub / jsdelivr 侧加字段不影响）。 */
    @Serializable
    internal data class ManifestDto(
        val version: String = "",
        val apk: String = "",
        val sha256: String = "",
        val notes: String = "",
        val mirrorPrefix: String = "",
        val mirrorPrefixes: List<String> = emptyList(),
    )

    private val json = Json { ignoreUnknownKeys = true }

    /** 版本号白名单：`主.次.修订` 纯数字（tag 不带 v 前缀，发版口径）。 */
    private val VERSION_RE = Regex("""^(\d+)\.(\d+)\.(\d+)$""")

    /** 解析 latest.json；不合法（坏 JSON / 版本号不合规）返回 null。 */
    fun parseManifest(text: String): UpdateManifest? {
        if (text.length > MAX_MANIFEST_BYTES) return null
        val dto = runCatching { json.decodeFromString<ManifestDto>(text) }.getOrNull() ?: return null
        return toManifest(dto)
    }

    private fun toManifest(dto: ManifestDto): UpdateManifest? {
        val apk = dto.apk.ifBlank { APK_NAME_TEMPLATE.format(dto.version) }
        // 版本号与 APK 文件名都过白名单：文件名只用来拼下载链接，防注入怪 URL
        if (!VERSION_RE.matches(dto.version)) return null
        if (!APK_NAME_RE.matches(apk)) return null
        return UpdateManifest(
            version = dto.version,
            apkName = apk,
            sha256 = dto.sha256.trim().lowercase(),
            notes = dto.notes.trim(),
            mirrorPrefix = dto.mirrorPrefix.trim(),
            mirrorPrefixes = dto.mirrorPrefixes.map { it.trim() }.filter { it.isNotEmpty() },
        )
    }

    /** APK 资产名白名单：ASCII 文件名字符，且以 .apk 结尾。 */
    private val APK_NAME_RE = Regex("""^[A-Za-z0-9._-]+\.apk$""")

    /** 把 `BuildConfig.VERSION_NAME`（可能带 `-debug` 等变体后缀）拆成三段数字。 */
    fun parseVersion(versionName: String): List<Int>? {
        val numeric = versionName.substringBefore('-')
        val match = VERSION_RE.find(numeric) ?: return null
        val (major, minor, patch) = match.destructured
        return listOf(major.toInt(), minor.toInt(), patch.toInt())
    }

    /** 逐段数字比较：2.10.0 > 2.9.0；任一侧解析不了返回 false（宁可漏报不误报）。 */
    fun isNewer(latestVersion: String, currentVersionName: String): Boolean {
        val latest = parseVersion(latestVersion) ?: return false
        val current = parseVersion(currentVersionName) ?: return false
        for (i in 0..2) {
            when {
                latest[i] > current[i] -> return true
                latest[i] < current[i] -> return false
            }
        }
        return false
    }

    /** 距上次自动检查是否已过最小间隔；时钟回拨时重查，避免无限等待。 */
    fun shouldAutoCheck(nowElapsedMillis: Long, lastAttemptElapsedMillis: Long): Boolean =
        lastAttemptElapsedMillis <= 0L ||
            nowElapsedMillis < lastAttemptElapsedMillis ||
            nowElapsedMillis - lastAttemptElapsedMillis >= AUTO_CHECK_INTERVAL_MILLIS

    /** 连续失败后的重试间隔：30s、60s、120s… 最长 30 分钟。 */
    fun retryDelayMillis(consecutiveFailures: Int): Long {
        val exponent = (consecutiveFailures - 1).coerceIn(0, 10)
        return minOf(RETRY_MAX_MILLIS, RETRY_BASE_MILLIS * (1L shl exponent))
    }

    /** 「稍后更新」写入的截止时刻。 */
    fun snoozeUntil(nowWallMillis: Long): Long = nowWallMillis + SNOOZE_DURATION_MILLIS

    /**
     * 今日页是否显示更新卡：确实有更高版本，且不在同版本的「稍后更新」窗口内。
     *
     * 延后只认同一版本；窗口内发布更高版本立即重新提示。手动检查不读这个判定。
     */
    fun shouldShowUpdateCard(
        latestVersion: String,
        currentVersionName: String,
        snoozedVersion: String,
        snoozedUntilWallMillis: Long,
        nowWallMillis: Long,
    ): Boolean {
        if (!isNewer(latestVersion, currentVersionName)) return false
        val sameVersionSnoozed = snoozedVersion == latestVersion &&
            snoozedUntilWallMillis > nowWallMillis
        return !sameVersionSnoozed
    }

    /** GitHub Releases 直链（tag 与资产名都是发版口径的确定性值，不用查 API）。 */
    fun githubDownloadUrl(manifest: UpdateManifest): String =
        "$DOWNLOAD_BASE/${manifest.version}/${manifest.apkName}"

    /**
     * 国内镜像下载地址（按清单优先级、去重）；没有可用前缀返回空表。
     *
     * 前缀只收 https，漏写结尾 `/` 的自动补上（否则拼出的地址打不开）。
     * [UpdateManifest.mirrorPrefixes] 优先，旧字段 `mirrorPrefix` 追加在后，
     * 兼容只有单前缀的旧清单。
     */
    fun mirrorDownloadUrls(manifest: UpdateManifest): List<String> {
        val github = githubDownloadUrl(manifest)
        return (manifest.mirrorPrefixes + manifest.mirrorPrefix)
            .map { it.trim() }
            .filter { it.startsWith("https://") }
            .map { if (it.endsWith("/")) it else "$it/" }
            .distinct()
            .map { it + github }
    }

    /** 首个国内镜像下载地址；没有可用前缀给 null，UI 只出「GitHub 下载」一个出口。 */
    fun mirrorDownloadUrl(manifest: UpdateManifest): String? =
        mirrorDownloadUrls(manifest).firstOrNull()

    /** 清单 SHA-256 是否形如 64 位十六进制（空/缺省视为「未提供」，UI 不显示该行）。 */
    fun hasUsableDigest(manifest: UpdateManifest): Boolean =
        manifest.sha256.matches(Regex("""^[0-9a-f]{64}$"""))
}

/**
 * latest.json 解析结果（已过校验）：一次检查更新需要的全部事实。
 */
data class UpdateManifest(
    /** 最新版本号，`主.次.修订`（发版口径：tag = versionName，不带 v 前缀）。 */
    val version: String,
    /** 发版 APK 资产名，如 `JUWPHub-2.2.0.apk`。 */
    val apkName: String,
    /** APK 的 SHA-256（十六进制小写）；发版时 `Get-FileHash` 写入，镜像通道的核对凭据。 */
    val sha256: String,
    /** 更新日志正文（发版流程用户确认过的那份）。 */
    val notes: String,
    /** 镜像下载前缀（旧版客户端只认这个；发版时填 [mirrorPrefixes] 的第一个）。 */
    val mirrorPrefix: String,
    /** 国内镜像前缀列表（按优先级，新版客户端逐个探测）；缺省为空时回退 [mirrorPrefix]。 */
    val mirrorPrefixes: List<String> = emptyList(),
)

/** 一次「稍后更新」：同一版本到 [untilWallMillis] 前不自动展示更新卡。 */
data class UpdateSnooze(
    val version: String,
    val untilWallMillis: Long,
)

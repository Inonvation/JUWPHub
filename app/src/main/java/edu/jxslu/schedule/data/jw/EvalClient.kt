package edu.jxslu.schedule.data.jw

import android.util.Log
import edu.jxslu.schedule.data.net.AppHttp
import edu.jxslu.schedule.data.session.CasFetchResult
import edu.jxslu.schedule.data.session.CasSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * 学生评教平台（`jiaowupj.juwp.edu.cn`）的 HTTP 客户端（DESIGN §4.44）。
 *
 * 两条域：
 * - **取 token 走教务**（`POST /jsxsd/qzzlpt/getToken_11319`，返回
 *   `http://jiaowupj.juwp.edu.cn/api/…/authentication/<JWT>` 纯文本），复用 [CasSession]
 *   的整条会话编排（含被顶重登）。
 * - **调平台走 Bearer**：平台是独立域、只认 `Authorization: Bearer <JWT>`，
 *   不认教务的 cookie。所以这里自己持一份 OkHttp 直发，不经 cookie jar。
 *
 * 2026-12-14 真机验证：同一条 JWT 在 App 进程里直连
 * `findPjTaskState` 回 HTTP 200，接口链路成立。
 *
 * **写接口只有 [submit] 一处**，且只在用户点提交时调用——不自动、不批量。
 */
class EvalClient(
    private val cas: CasSession,
    private val http: OkHttpClient = AppHttp.base,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    /** token 缓存（JWT 实测约 4 小时；这里留 30 分钟余量）。 */
    private var cachedToken: String? = null
    private var cachedAt: Long = 0L

    /**
     * 拿一条可用的 JWT。
     *
     * 失败分两类：[EvalResult.NeedLogin]（教务会话不可用，用户要重登）与
     * [EvalResult.Failed]（网络 / 应答形态不对）。
     */
    suspend fun token(force: Boolean = false): EvalResult<String> = withContext(Dispatchers.IO) {
        val now = clock()
        cachedToken?.let { if (!force && now - cachedAt < TOKEN_TTL_MS) return@withContext EvalResult.Ok(it) }
        when (val r = cas.postForm("${JwUrls.XSD_BASE}${EvalParser.TOKEN_PATH}", emptyList())) {
            is CasFetchResult.Ok -> {
                val jwt = EvalParser.extractToken(r.body)
                if (jwt == null) {
                    // 只记长度与开头形态，**绝不记应答正文**（那是带 JWT 的 URL）
                    Log.w(TAG, "getToken 应答不可用：len=${r.body.length} httpLike=${r.body.trim().startsWith("http")}")
                    EvalResult.Failed("评教平台登录失败（教务没返回有效凭据）")
                } else {
                    // **必须先去入口走一次 302**（2026-12-14 真机踩到）：`getToken_11319` 给的
                    // 188 字符 JWT 只是**票据**，`/jwxsjdp` → `/home?xlgToken=` 这一跳之后
                    // 服务端会**换发**成 180 字符的会话 token，API 只认换发后的那个。
                    // 拿票据直接调 API 一律 401（`user/info` 也 401），现象和「凭证错」一模一样。
                    val issued = activate(r.body.trim()) ?: jwt
                    Log.i(TAG, "token ok len=${issued.length}（票据 ${jwt.length}）")
                    cachedToken = issued
                    cachedAt = now
                    EvalResult.Ok(issued)
                }
            }
            is CasFetchResult.Failed -> {
                Log.w(TAG, "getToken 失败：${r.reason}")
                EvalResult.NeedLogin(r.reason)
            }
        }
    }

    /**
     * 调平台接口。GET 传 [body] = null；其余一律 POST JSON。
     *
     * 401 明确映射成 [EvalResult.NeedLogin]（token 过期或被顶），**不在这里自动重拿**——
     * 调用方拿到 NeedLogin 后重试一次即可（见 [call]），避免在写路径上静默重发。
     */
    private suspend fun call(
        url: String,
        body: String?,
        retryOnAuth: Boolean = true,
    ): EvalResult<String> = withContext(Dispatchers.IO) {
        val tok = when (val t = token()) {
            is EvalResult.Ok -> t.value
            is EvalResult.NeedLogin -> return@withContext t
            is EvalResult.Failed -> return@withContext t
        }
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $tok")
            .header("Accept", "application/json, text/plain, */*")
            .header("Origin", "http://${JwTeachingEval.PLATFORM_HOST}")
            .header("Referer", "http://${JwTeachingEval.PLATFORM_HOST}/")
            .header("User-Agent", UA)
        val req = if (body == null) builder.get().build()
        else builder.post(body.toRequestBody(jsonMedia)).build()
        try {
            http.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                Log.d(TAG, "${url.substringBefore('?')} -> ${r.code} len=${text.length}")
                if (r.code == 401) Log.w(TAG, "401 body: ${text.take(160)}")
                when {
                    r.code == 401 -> if (retryOnAuth) {
                        // token 可能刚过期：作废缓存、重拿一次再试（只重试一次）
                        cachedToken = null
                        return@withContext call(url, body, retryOnAuth = false)
                    } else {
                        EvalResult.NeedLogin("评教平台登录已过期，请重新登录教务")
                    }
                    r.code >= 400 -> EvalResult.Failed("评教平台返回 HTTP ${r.code}")
                    else -> EvalResult.Ok(text)
                }
            }
        } catch (e: IOException) {
            EvalResult.Failed("网络错误：${e.message ?: "连接失败"}")
        }
    }

    /**
     * 走一遍入口 302（`<base>/jwxsjdp` → `/home?xlgToken=…`），让服务端登记这条 JWT。
     *
     * 只为了那一次跳转的副作用，**不读应答正文**（SPA 的 HTML 几百 KB，读它纯浪费）。
     * 失败不抛：真错了后面的 API 会回 401，由 [call] 统一映射。
     */
    private fun activate(baseUrl: String): String? {
        if (!baseUrl.startsWith("http")) return null
        return runCatching {
            val req = Request.Builder()
                .url("$baseUrl/jwxsjdp")
                .header("User-Agent", UA)
                .get()
                .build()
            http.newCall(req).execute().use { r ->
                val xlg = r.request.url.queryParameter("xlgToken")
                Log.d(TAG, "activate -> ${r.code} ${r.request.url.encodedPath} issuedLen=${xlg?.length ?: 0}")
                r.body?.close()
                xlg
            }
        }.onFailure { Log.w(TAG, "activate 失败：${it.message}") }.getOrNull()
    }

    /**
     * 当前学期的评教任务 id。没有任务（未发布）返回 `Ok(null)`。
     *
     * 入口只能是 [EvalParser.SUMMARY_API]——它是唯一「给学期、不给 taskid」的接口；
     * `findPjTaskState` 反过来要求先有 taskid，不能当入口。
     */
    suspend fun taskId(term: String): EvalResult<String?> =
        when (val r = call(EvalParser.SUMMARY_API, EvalParser.summaryBody(term))) {
            is EvalResult.Ok -> EvalResult.Ok(EvalParser.parseTaskIdFromSummary(r.value))
            is EvalResult.NeedLogin -> r
            is EvalResult.Failed -> r
        }

    /** 该任务下的全部课程（含已提交，由界面区分）。 */
    suspend fun courses(taskId: String, term: String): EvalResult<List<EvalCourse>> =
        when (val r = call(EvalParser.COURSE_LIST_API, EvalParser.courseListBody(taskId, term))) {
            is EvalResult.Ok -> {
                val list = EvalParser.parseCourses(r.value)
                // null = 应答不是 JSON（平台回 HTML 错误页 / 登录页，HTTP 仍是 200）。
                // 不能当成空列表：界面会显示「本学期还没有评教任务」，把故障说成没发布。
                if (list == null) {
                    Log.w(TAG, "课程列表应答不是 JSON：len=${r.value.length}")
                    EvalResult.Failed("评教平台返回了无法识别的内容，请稍后重试")
                } else {
                    EvalResult.Ok(list)
                }
            }
            is EvalResult.NeedLogin -> r
            is EvalResult.Failed -> r
        }

    /** 指标库 id（提交体 `libid`）。 */
    suspend fun libId(taskId: String): EvalResult<String> =
        when (val r = call("${EvalParser.TASK_LIB_API}/$taskId", "{}")) {
            is EvalResult.Ok -> {
                val id = EvalParser.parseLibId(r.value)
                if (id == null) EvalResult.Failed("评教指标库为空（教务可能还没配）") else EvalResult.Ok(id)
            }
            is EvalResult.NeedLogin -> r
            is EvalResult.Failed -> r
        }

    /** 一门课的表单结构。 */
    suspend fun form(course: EvalCourse, libId: String): EvalResult<EvalForm> =
        when (val r = call(EvalParser.formUrl(course, libId), "{}")) {
            is EvalResult.Ok -> {
                val f = EvalParser.parseForm(r.value)
                if (f == null) EvalResult.Failed("评教表单结构变了（解析不出指标）") else EvalResult.Ok(f)
            }
            is EvalResult.NeedLogin -> r
            is EvalResult.Failed -> r
        }

    /**
     * 提交一门课。**唯一的写接口**，只在用户点「提交」时调用。
     *
     * 写路径**不自动重登重发**（与选课提交同一纪律）：401 原样交给调用方提示重登，
     * 避免重复提交。
     */
    suspend fun submit(submission: EvalSubmission): EvalResult<Unit> =
        when (val r = call(EvalParser.SUBMIT_API, EvalParser.submitBody(submission), retryOnAuth = false)) {
            // HTTP 200 即成功（2026-12-14 实测：应答体只有 7 字节的纯文本 `success`）。
            // **不要再解析 body 判成败**——它不是 JSON，解出来的 null 会把成功误判成失败。
            is EvalResult.Ok -> {
                Log.i(TAG, "submit ok body=${r.value.take(40)}")
                EvalResult.Ok(Unit)
            }
            is EvalResult.NeedLogin -> r
            // 400 是「这门课已经评过了」：服务端对重复提交直接回 400，不是前端拦的。
            // 原样抛「HTTP 400」用户看不懂，还以为是自己操作错。
            is EvalResult.Failed ->
                if (r.message.contains("400")) {
                    EvalResult.Failed("这门课可能已经评过了（教务不接受重复提交）")
                } else {
                    r
                }
        }

    private companion object {
        const val TAG = "EvalClient"

        const val TOKEN_TTL_MS = 30L * 60 * 1000

        const val UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    }
}

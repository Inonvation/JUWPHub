package edu.jxslu.schedule.data.repo

import edu.jxslu.schedule.SubpageScreen
import edu.jxslu.schedule.data.jw.JwHtml
import edu.jxslu.schedule.data.jw.JwUrls
import edu.jxslu.schedule.data.jw.OneClickImport
import edu.jxslu.schedule.data.jw.OneClickResult
import edu.jxslu.schedule.data.jw.ImportSource
import edu.jxslu.schedule.data.jw.ImportParseResult
import edu.jxslu.schedule.data.jw.QiangzhiScheduleParser
import edu.jxslu.schedule.data.jw.SyjxScheduleParser
import edu.jxslu.schedule.data.prefs.DisplayPrefsStore
import edu.jxslu.schedule.data.session.AutoSyncRules
import edu.jxslu.schedule.data.session.CasEnsureResult
import edu.jxslu.schedule.data.session.CasFetchResult
import edu.jxslu.schedule.data.session.CasSession
import edu.jxslu.schedule.domain.Course
import edu.jxslu.schedule.domain.CourseKind
import edu.jxslu.schedule.domain.InboxKind
import edu.jxslu.schedule.domain.InboxKeys
import edu.jxslu.schedule.domain.ScheduleChangeRow
import edu.jxslu.schedule.domain.ScheduleCourseRow
import edu.jxslu.schedule.domain.ScheduleDiff
import edu.jxslu.schedule.domain.SchedulePendingChanges
import edu.jxslu.schedule.domain.TermNaming
import edu.jxslu.schedule.domain.Timetable
import edu.jxslu.schedule.domain.scheduleApplySummary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 课表直取与变动检测（DESIGN §4.17，2026-10-04 重立）。
 *
 * 走 [CasSession.fetchHtml]（已存凭证 + OkHttp）依次抓学期理论课表与实验课表两页，
 * 解析用 [QiangzhiScheduleParser.parseFromHtml] / [SyjxScheduleParser.parseFromHtml]——
 * 与教务 WebView 导入**同一套判定算法**（当年为单测写的备用路径），只是传输层换成
 * OkHttp（同 `ScoreSync` 与成绩页的关系）。合成口径直接复用 [OneClickImport.combine]，
 * 产物与 WebView 一键导入同型（`OneClickResult`）。
 *
 * 两个入口、两种用途：
 * - [fetch]：纯读。理论页学期以页面学期下拉为准；请求带了学期时校验
 *   「请求学期 = 返回学期」，不一致直接报错（同 `scripts/fetch_courses.py` 纪律——
 *   拿错学期的数据当基线会刷一屏假差异）；
 * - [check]：变动检测的差异段。抓最新教务课表与基线比对，**差异直接并进课表**
 *   （2026-12-11 用户口径：上游课表就是真值，不再等用户逐条确认），基线随合并推进。
 *   与本机修改冲突的组（`ScheduleDiff.isConflicted`，写路径同样按指纹跳过）不并，
 *   落「待处置缓存」交给处置页手动确认；缓存同时充当「这批差异已报过」的记忆。
 *
 * 首启与历史学期的整批导入走 `ScheduleTermImport`（2026-11-19 起），它复用 [fetch]，
 * 不再有「只为当前课表空表导一次」的第二条写库路径。
 *
 * 闸门纪律同成绩/考试：开关关着不发请求、间隔内不抓、失败静默且不落检查时刻、
 * 失败不重试（防撞风控）；两页之间 [AutoSyncRules.interRequestDelayMs] 随机间隔。
 */
class ScheduleSync(
    private val cas: CasSession,
    private val repo: ScheduleRepository,
    private val prefs: DisplayPrefsStore,
    /** 收件箱留痕（DESIGN §4.38）：差异并入课表后静默入箱。 */
    private val inbox: InboxRepository,
    /** 调课记录留痕（DESIGN §4.17 / §4.39）：自动合并成功才记一条，带差异明细。 */
    private val history: AiApplyHistoryStore,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {

    /**
     * 抓取失败的**性质**（2026-11-19）。归档与新学期探测要区分「教务还没开放这一学期」
     * 与「真的出错了」：前者是正常空态（静默），后者要记日志等下一轮。字符串比对
     * 会把「页面结构变了」和「学期没开放」混在一起。
     */
    enum class FailureKind {
        /** 取页失败 / 网络 / 会话被顶后仍失败。 */
        Network,

        /**
         * 请求的学期在教务里还没有：理论页的下拉存在但没有选中项（实测请求
         * `2019-2020-1` 这种下拉外的学期返回完整网格但零选中），或返回学期与请求不一致。
         */
        TermNotOpen,

        /** 页面骨架认不出（缺学期下拉 / 缺课表网格）：结构可能变了。 */
        PageUnreliable,
    }

    sealed interface FetchResult {
        /**
         * [result] 与 WebView 一键导入同型；[theoryReliable] / [labReliable] 是两页的
         * 结构可信度（页面骨架在不在）。导入只要求理论页可靠（实验 0 条不是失败），
         * 调课检查要求两页都可靠——实验页结构变了却当「没课」，会把整批实验课报成
         * 「教务删除」。
         */
        data class Ok(
            val result: OneClickResult,
            val term: String,
            val theoryReliable: Boolean,
            val labReliable: Boolean,
            /** 理论课表条数（分项；[result.courses] 是两页合计，不能拿来判断某一页是否已出）。 */
            val theoryCount: Int,
            /** 实验课表条数。 */
            val labCount: Int,
        ) : FetchResult

        data class Failed(
            val reason: String,
            val kind: FailureKind = FailureKind.Network,
        ) : FetchResult
    }

    sealed interface CheckResult {
        /**
         * [changes] 是本次**自动并进课表**的差异（已滤掉「已阅」与「已报过」的重复），
         * 为空 = 没动静、重复检查或全被冲突挡下。[leftover] 是因与本机修改冲突而没能
         * 并入、留给处置页的**处数**（按「一次调课」计，与处置页 / 通知同口径）。
         * [repeated] = 差异与上次报过的相同，提醒层据此不再发通知。
         */
        data class Ok(
            val term: String,
            val changes: List<ScheduleDiff.Change>,
            val repeated: Boolean,
            val leftover: Int = 0,
            /**
             * 本轮自动合并写下的「调课记录」id（`AiApplyRecord.id`，2026-12-30）：收件箱 /
             * 通知据此直达那条记录并展开明细。null = 本轮没有落库记录（无差异 / 全冲突待确认）。
             */
            val recordId: Long? = null,
        ) : CheckResult

        data object Skipped : CheckResult

        data class Failed(val reason: String) : CheckResult
    }

    /**
     * 直取两张课表页并解析。[term] 非空时带 `xnxq01id` 请求并校验返回学期；
     * 空 = 教务默认学期（返回页面学期下拉的选中项）。
     */
    suspend fun fetch(term: String? = null): FetchResult {
        when (val ensured = cas.ensureValid()) {
            is CasEnsureResult.Ready -> Unit
            else -> return FetchResult.Failed(ScholarProgressSync.describe(ensured))
        }

        val safeTerm = term?.takeIf { JwUrls.TERM_PATTERN.matches(it) }
        val theoryUrl = if (safeTerm != null) "${JwUrls.SCHEDULE_LIST}&xnxq01id=$safeTerm" else JwUrls.SCHEDULE_LIST
        val theoryHtml = when (val fetched = cas.fetchHtml(theoryUrl)) {
            is CasFetchResult.Ok -> fetched.body
            is CasFetchResult.Failed -> return FetchResult.Failed("没取到理论课表页，${fetched.reason}")
        }
        // 有下拉但没选中项 = 教务没开放这个学期（实测请求下拉外的学期返回完整网格但零选中），
        // 这是探测链的正常空态，不能报成「结构变了」（2026-11-19 实测）
        // 解析一律挪到 Default（2026-12-12，R5）：`cas.fetchHtml` 自己在 IO 上跑，但它
        // **返回之后**的整页正则扫描跑在调用方的 dispatcher 上——导入确认弹窗那条是
        // `rememberCoroutineScope()`（Main），190KB 级 HTML 一次扫 50~200ms，直接掉帧。
        // 纯 CPU、无挂起点，包 `withContext(Dispatchers.Default)` 不影响任何语义。
        val pageTerm = withContext(Dispatchers.Default) { termFromHtml(theoryHtml) } ?: return FetchResult.Failed(
            reason = "课表页没有选中学期（教务尚未开放该学期）",
            kind = if (JwHtml.hasTermSelect(theoryHtml, TERM_SELECT)) FailureKind.TermNotOpen
            else FailureKind.PageUnreliable,
        )
        if (safeTerm != null && pageTerm != safeTerm) {
            return FetchResult.Failed(
                reason = "教务返回学期（$pageTerm）与请求学期（$safeTerm）不一致",
                kind = FailureKind.TermNotOpen,
            )
        }

        val theoryParsed = try {
            withContext(Dispatchers.Default) { QiangzhiScheduleParser.parseFromHtml(theoryHtml) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return FetchResult.Failed("理论课表解析失败：${e.message}", FailureKind.PageUnreliable)
        }
        val theoryReliable = theoryParsed is ImportParseResult.Success || "kbDataTd" in theoryHtml
        if (!theoryReliable) {
            return FetchResult.Failed("理论课表页未识别到课表网格（页面结构可能已变化）", FailureKind.PageUnreliable)
        }

        delay(AutoSyncRules.interRequestDelayMs())

        val labHtml = when (val fetched = cas.fetchHtml(JwUrls.labScheduleUrl(pageTerm))) {
            is CasFetchResult.Ok -> fetched.body
            is CasFetchResult.Failed -> return FetchResult.Failed("没取到实验课表页，${fetched.reason}")
        }
        // 实验页同样带学期下拉，必须与理论页一致（2026-10-07 复核补）：教务若忽略
        // 实验页的学期参数、按自己的默认学期渲染，直取会把两个学期的课混在一起比对。
        labTermError(pageTerm, labHtml)?.let {
            return FetchResult.Failed(
                reason = it,
                kind = if (JwHtml.hasTermSelect(labHtml, TERM_SELECT)) FailureKind.TermNotOpen
                else FailureKind.PageUnreliable,
            )
        }
        val labParsed = try {
            withContext(Dispatchers.Default) { SyjxScheduleParser.parseFromHtml(labHtml) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return FetchResult.Failed("实验课表解析失败：${e.message}", FailureKind.PageUnreliable)
        }
        val labReliable = labParsed is ImportParseResult.Success || LAB_TABLE_MARK in labHtml

        val theoryCourses = (theoryParsed as? ImportParseResult.Success)?.courses.orEmpty()
        val labCourses = (labParsed as? ImportParseResult.Success)?.courses.orEmpty()
        val combined = OneClickImport.combine(
            ImportSource(
                label = OneClickImport.THEORY_LABEL,
                courses = theoryCourses,
                term = pageTerm,
                recognized = true,
            ),
            ImportSource(
                label = OneClickImport.LAB_LABEL,
                courses = labCourses,
                term = pageTerm,
                recognized = labReliable,
            ),
        )
        return FetchResult.Ok(
            result = combined,
            term = pageTerm,
            theoryReliable = true,
            labReliable = labReliable,
            theoryCount = theoryCourses.size,
            labCount = labCourses.size,
        )
    }

    /**
     * 变动检测：抓最新教务课表与基线比对，差异**直接并进课表**（2026-12-11）；
     * 与本机修改冲突的组落「待处置缓存」交提醒层与处置页。指纹与已阅记录或
     * 待处置缓存相同的差异不重复处理。
     */
    suspend fun check(force: Boolean = false): CheckResult {
        if (!force) {
            if (!prefs.scheduleAlertEnabled.first()) return CheckResult.Skipped
            if (!AutoSyncRules.shouldAttemptAt(
                    prefs.scheduleCheckMillis(),
                    prefs.scheduleAlertIntervalHours.first(),
                    nowMillis(),
                )
            ) {
                return CheckResult.Skipped
            }
        }

        // 检测目标 = **term 最大的完整课表**，不是「当前课表」（2026-11-19 改，2026-12-29 修）：
        // 新学期课表由探测自动建出来之后，后续教务继续排课 / 改课要继续以差异报出来；
        // 而用户此刻可能正翻看历史学期的课表。基线是单快照，也只跟着这张表走。
        // 「只有实验课」的阶段课表（实验先出、理论未出）不是完整课表，不当检测目标——
        // 否则下学期实验课表一出，本学期的调课就再也检不到（2026-12-29 用户报障）。
        val timetable = repo.latestCompleteTimetable() ?: return CheckResult.Skipped
        val ttId = timetable.id
        // 学期是唯一钥匙（抓取 URL 与基线对齐都靠它）：旧课表没有学期号就不检查，不猜
        val term = timetable.term?.takeIf { JwUrls.TERM_PATTERN.matches(it) }
            ?: return CheckResult.Skipped

        val fetchResult = fetch(term)
        val ok = fetchResult as? FetchResult.Ok ?: return CheckResult.Failed((fetchResult as FetchResult.Failed).reason)
        if (!ok.labReliable) {
            // 实验页结构不可信：硬着头皮比对会把整批实验课报成「教务删除」
            return CheckResult.Failed("实验课表页未识别到课表（页面结构可能已变化）")
        }
        if (ok.result.blocked != null) {
            // 理论页识别成功但 0 条 + 实验 0 条：可能真没课（假期），也可能数据异常。
            // 不动基线也不报差异，等下个周期再看
            return CheckResult.Ok(term = term, changes = emptyList(), repeated = false)
        }

        var baseline = repo.loadScheduleBaseline()
        // 已坏状态自愈（2026-12-29）：旧版本建「只有实验课」的阶段课表时把基线也重建成了自己，
        // 基线从此不属于检测目标——每次检查都走「首跑」重建基线，真实差异被永久吞掉。
        // 认出这种基线（只装实验课、又不属于目标课表）就按目标课表的本地课表重建一次，
        // 本轮照常比对；重建的基线含本机加的课，删除类差异不自动并（见 autoIndexes）。
        val recovered = baseline.timetableId != ttId && isStagedLabOnly(baseline.courses.map { it.toCourse() })
        if (recovered) {
            repo.refreshBaselineFromDb(ttId)
            baseline = repo.loadScheduleBaseline()
        }
        if (baseline.timetableId != ttId || baseline.term != term) {
            // 首跑 / 换课表 / 换学期：只建基线不通知，防整表刷屏（同 ExamSync 闸门）
            repo.saveScheduleBaseline(ttId, term, ok.result.courses)
            prefs.setScheduleCheckMillis(nowMillis())
            return CheckResult.Ok(term = term, changes = emptyList(), repeated = false)
        }
        // 整类课解析为 0 而基线里有该类课 = 解析器与教务页面脱节的可疑信号，
        // 硬比对会把整类课报成「教务删除」——这轮放弃，不落检查时刻（下个周期自动重试）
        vanishingKindError(ok.result.courses, baseline.courses)?.let { return CheckResult.Failed(it) }
        val changes = ScheduleDiff.detect(baseline.courses.map { it.toCourse() }, ok.result.courses)
        prefs.setScheduleCheckMillis(nowMillis())

        if (changes.isEmpty()) {
            // 无差异 = 待处置缓存里那批差异已不存在（教务改回 / 基线刚被重新导入推进过）。
            // 缓存是派生数据，留着只会让处置页一直挂着已经不存在的变动，而「合并」会把
            // 它们照指纹套到当前课表上（静默删课）——2026-10-07 用户报障的「重新导入后
            // 仍显示有差异 / 与教务对不上」有一半是这里。只清属于本次检查课表的缓存。
            if (prefs.schedulePendingChanges()?.timetableId == ttId) {
                prefs.setSchedulePendingChanges(null)
            }
            return CheckResult.Ok(term = term, changes = emptyList(), repeated = false)
        }
        val fingerprint = ScheduleDiff.fingerprintOf(changes)
        if (fingerprint == prefs.scheduleIgnoredFingerprint()) {
            // 用户明确忽略过这批差异：课表不动，也不再打扰
            return CheckResult.Ok(term = term, changes = emptyList(), repeated = true)
        }
        // 与待处置缓存同指纹 = 上一轮报过但没并进去（冲突组）。**仍然再试一次**：
        // 用户可能刚把自己的调课改回去，冲突消失后这一轮就该并上；还是并不进去才不打扰
        val reported = fingerprint == prefs.schedulePendingChanges()?.fingerprint

        // 自动合并（2026-12-11 用户口径）：教务是上游真值，差异直接落库，不再等用户
        // 逐条勾选。**按组并**——单周调课在库里是「缩周 + 插行」两行，只并一行会让
        // 那一周从课表里消失；组里有任何一条与本机修改冲突（用户自己调过 / 已有同一
        // 节课）就整组不并，留给处置页手动确认。
        val current = repo.observeCoursesFor(ttId).first()
        val autoIndexes = ScheduleDiff.group(changes)
            .filter { group ->
                group.indexes.none { ScheduleDiff.isConflicted(changes[it], current) } &&
                    // 恢复轮的基线是本地课表（不是教务快照）：REMOVED 可能是用户自己加的课，不自动删
                    !(recovered && group.changes.any { it.kind == ScheduleDiff.ChangeKind.REMOVED })
            }
            .flatMap { it.indexes }
            .toSet()
        val report = if (autoIndexes.isEmpty()) {
            null
        } else {
            runCatching { repo.applyScheduleChanges(changes, autoIndexes, ttId) }.getOrNull()
        }
        val appliedIndexes = report?.appliedIndexes.orEmpty()
        val applied = changes.filterIndexed { index, _ -> index in appliedIndexes }
        // 没能并进课表的部分留在待处置缓存：既是处置页的数据源，也是「这批差异已经
        // 报过」的记忆——下一轮同样的差异靠它判 repeated，不会每个周期重发一次通知
        val leftover = changes.filterIndexed { index, _ -> index !in appliedIndexes }
        if (leftover.isNotEmpty()) {
            prefs.setSchedulePendingChanges(
                SchedulePendingChanges(
                    timetableId = ttId,
                    term = term,
                    changes = leftover.map { ScheduleChangeRow.of(it) },
                    fingerprint = ScheduleDiff.fingerprintOf(leftover),
                    savedAt = nowMillis(),
                ),
            )
        }

        val appliedGroups = ScheduleDiff.group(applied).size
        val leftoverGroups = ScheduleDiff.group(leftover).size
        var recordId: Long? = null
        if (report != null && applied.isNotEmpty()) {
            // 留痕（DESIGN §4.17 / §4.39）：真正落库才记一条，存明细供「调课记录」点开看
            val id = nowMillis()
            recordId = id
            history.append(
                AiApplyRecord(
                    id = id,
                    source = AiApplyRecord.SOURCE_DETECT,
                    appliedCourses = report.applied,
                    appliedGroups = appliedGroups,
                    skipped = leftoverGroups,
                    timetableId = ttId,
                    summary = scheduleApplySummary(report.entries, 0),
                    changes = applied.map { ScheduleChangeRow.of(it) },
                ),
            )
        }
        // 同一批差异再跑一遍（上轮没并进去）不重投：没有新事实，也不该让那条消息的
        // 时间戳每轮往前挪
        val repeated = applied.isEmpty() && reported
        if (!repeated) {
            // 收件箱留痕（DESIGN §4.38）：**静默投递**——课表已经改好了，这是可回查的
            // 事实，不是待办，不点红点（2026-12-11 用户口径）；消息本身保留在收件箱里
            // 落点（2026-12-30 用户报障）：自动合并成功后待处置缓存是空的，落处置页只有空态；
            // 真正改了什么在「调课记录」那条记录里——有落库记录就直达并展开它的明细弹窗，
            // 没并进去（全是冲突待确认）才落处置页。
            inbox.post(
                kind = InboxKind.SCHEDULE_CHANGE,
                dedupeKey = InboxKeys.SCHEDULE_PREFIX + fingerprint,
                title = if (applied.isEmpty()) "有课程变动未能自动合并" else "课表已自动更新",
                body = if (applied.isEmpty()) {
                    "教务课表有 $leftoverGroups 处变动与你改过的课冲突，需在「变动检测」里确认。"
                } else {
                    "教务课表检测到 $appliedGroups 处差异，已自动并入课表" +
                        if (leftover.isNotEmpty()) "；另有 $leftoverGroups 处待确认。" else "。"
                },
                route = if (recordId != null) SubpageScreen.AI_HISTORY.name else SubpageScreen.SCHEDULE_CHANGES.name,
                focusItemId = recordId?.toString(),
                silent = true,
            )
        }
        return CheckResult.Ok(
            term = term,
            changes = applied,
            repeated = repeated,
            leftover = leftoverGroups,
            recordId = recordId,
        )
    }

    companion object {
        /**
         * 实验课表页的骨架标记（与 `SyjxScheduleParser.EXTRACT_JS` 的 container 判据同源）：
         * 页面渲染了周次表骨架 = 「这张表在」，只是本学期没有课块。
         */
        private const val LAB_TABLE_MARK = "qz-weeklyTable"

        /** 课表页学期下拉的 id（理论与实验页同一个）。 */
        internal const val TERM_SELECT = "xnxq01id"

        /**
         * 从理论课表页 HTML 抽 `select#xnxq01id` 的当前选中项。
         * 先定位到该 select 块再找 selected option——页面可能有多个下拉，
         * 整页搜 `<option selected>` 会串（同 [ExamSync.termFromShell] 的教训）。
         * value 与文本兜底各一次，抽不到返回 null（调用方报失败，不猜学期）。
         */
        internal fun termFromHtml(html: String): String? =
            JwHtml.selectedTerm(html, selectId = TERM_SELECT)

        /**
         * 实验课表的学期校验（2026-10-07 复核补）：实验页也带 `select#xnxq01id`
         * （实测 56 个选项、选中项即服务端渲染的学期），必须与理论页一致——教务若忽略
         * 学期参数、按自己的默认学期渲染实验页，直取就会把两个学期的课混为一批。
         * 抽不到下拉同样视为不可信（结构变了就别猜）。返回 null = 校验通过。
         */
        internal fun labTermError(theoryTerm: String, labHtml: String): String? {
            val labTerm = termFromHtml(labHtml)
                ?: return "实验课表页没有学期下拉（教务结构可能已变化）"
            return if (labTerm == theoryTerm) null
            else "实验课表页返回学期（$labTerm）与理论课表页（$theoryTerm）不一致"
        }

        /**
         * 「整类课解析为 0」的可疑判定（2026-10-07 复核补）：教务页骨架都在（否则
         * fetch 已经失败），但理论 / 实验有一整类课解析为 0 条，而**基线里该类课有货**
         * ——大概率是解析器与页面脱节（改版 / 字段改名）或教务整表异常，硬比对会把
         * 整类课报成「教务删除」，勾选合并就是批量删课。返回人话描述（给提醒层与
         * logcat），正常时 null。
         *
         * 只守「有 → 零」这一侧：基线没有、教务新有的课（0 → N）是正常新增，照报。
         */
        internal fun vanishingKindError(
            remote: List<Course>,
            baselineRows: List<ScheduleCourseRow>,
        ): String? {
            val baseTheory = baselineRows.count { it.kind == CourseKind.Theory.name }
            val baseLab = baselineRows.count { it.kind == CourseKind.Lab.name }
            val remoteTheory = remote.count { it.kind == CourseKind.Theory }
            val remoteLab = remote.count { it.kind == CourseKind.Lab }
            val gone = buildList {
                if (baseTheory > 0 && remoteTheory == 0) add("理论课 ${baseTheory}→0")
                if (baseLab > 0 && remoteLab == 0) add("实验课 ${baseLab}→0")
            }
            if (gone.isEmpty()) return null
            return "教务课表解析异常（${gone.joinToString("、")}），本轮放弃比对，下个周期自动重试"
        }

        /**
         * 「只有实验课」的阶段课表（2026-12-24 分阶段发布）：实验课表先出、理论课表未出时
         * 建的那张快照。它不参加差异比对、不当检测目标、也不占基线（基线只跟完整课表走）；
         * 理论课表公布后由 `ScheduleTermImport.probeNextTerm` 补全成完整课表。
         *
         * 只看库里这张表有没有理论课（实验 ≥1 门、理论 0 门），不看基线归属——阶段表本来
         * 就不该拥有基线（2026-12-29 修：此前要求基线属于这张表，基线被抢走后判定就失效）。
         */
        internal fun isStagedLabOnly(courses: List<Course>): Boolean =
            courses.none { it.kind == CourseKind.Theory } && courses.any { it.kind == CourseKind.Lab }

        /**
         * 变动检测的目标：带学期号的课表里 term 最大、且是**完整课表**（有理论课）的那张。
         * 同 term 取 id 最小的（与 `timetableByTerm` 同口径，复制品不参与自动链）。
         * 阶段课表（[isStagedLabOnly]）没有理论课，不是可比的完整课表，直接跳过。
         */
        internal fun pickCheckTarget(candidates: List<Pair<Timetable, List<Course>>>): Timetable? =
            candidates
                .filter { TermNaming.sortKey(it.first.term) != null }
                .sortedWith(
                    compareByDescending<Pair<Timetable, List<Course>>> { TermNaming.sortKey(it.first.term) }
                        .thenBy { it.first.id },
                )
                .firstOrNull { (_, courses) -> courses.any { it.kind == CourseKind.Theory } }
                ?.first
    }
}

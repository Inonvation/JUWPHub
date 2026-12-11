package edu.jxslu.schedule.domain

import java.time.LocalDate

/**
 * 调课通知的**本地文字识别**（DESIGN §4.39，2026-12-11）。
 *
 * 与 AI 调课并列的第二种「通知 → 改动」生产者：不联网、不需要 API Key，把粘贴进来的
 * 通知文字解析成 [AiScheduleTool.Result]。下游（提案卡勾选、`applyLocalChanges` 事务、
 * 撤销、调课记录）与 AI 那条链**完全共用**，所以这里只做一件事：文本 → 结构化改动。
 *
 * ## 为什么不是一条大正则
 *
 * 中文通知的自由度在**语序与省略**，不在字符。一条正则解析整句，任何一处措辞变化
 * 都会整体失配。这里分四步：
 * 1. [normalize]：全角 → 半角、中文数字 → 阿拉伯（只在「第X周 / 第X节 / 周X」上下文里换）、
 *    去零宽字符；
 * 2. [splitSentences]：按句号 / 分号 / 换行切句，逐句处理（一份通知常同时说停课与补课）；
 * 3. 每句抽**实体**（时间组 / 课程 / 教室 / 动词），实体抽取全是小正则，各自可测；
 * 4. 按动词归类成事件，再翻译成 [ScheduleDiff.Change] 与 [ScheduleOverride]。
 *
 * ## 覆盖边界（重要）
 *
 * 正则**不可能**覆盖所有中文表述。这里保证的是：
 * - 认出来的都是**可执行**的改动，宁可少认也不乱认；
 * - 认不出的句子进 [AiScheduleTool.Result.rejected]，原文与原因一起给用户看
 *   （提案卡的「拒绝项」区块已经会渲染它）——**不静默吞**；
 * - 一句话既没有时间也没有课程时**静默跳过**（那是「补课时间另行通知」这类没有
 *   可执行信息的句子，报出来只会变成噪音）。
 *
 * ## 口径（与 AI 那条链逐条对齐）
 *
 * - 单次调课 = 原行缩周 `MODIFIED` + 目标周 `ADDED`（库里就是「原块去掉那一周 +
 *   新块只含那一周」），`ScheduleDiff.group` 会自动合成一张「调课」卡；
 * - 停**一门课的一次** = 缩周，**不是** `SUSPENDED`（那是整天停课，会误伤同一天别的课）；
 * - 放假 / 整天停课 = `SUSPENDED` 日期区间；
 * - 「某日按某周某天的课表上课」= `FOLLOW`（借课）；
 * - 没写周次的换教室 / 换教师 = 整门课（全部周次）改，卡片上可逐条取消。
 */
object NoticeParser {

    /** 解析所需的上下文。全部只读，纯函数，JVM 可测。 */
    data class Context(
        /** 当前课表（非考试条目）。 */
        val courses: List<Course>,
        /** 学期配置：周次 ↔ 日期的唯一换算依据；缺失时只能处理「周次 + 星期」写法。 */
        val semester: SemesterConfig?,
        /** 相对日期（本周 / 下周）的锚点。 */
        val today: LocalDate,
        /** 已生效的日期安排：等价的提议不再重复报（与 `AiScheduleTool.parse` 同一道兜底）。 */
        val existingOverrides: List<ScheduleOverride> = emptyList(),
    )

    /** 句子里的一句话解析产物。 */
    private class Builder {
        val changes = mutableListOf<ScheduleDiff.Change>()
        val reasons = mutableListOf<String>()
        val overrides = mutableListOf<ScheduleOverride>()
        val overrideReasons = mutableListOf<String>()
        val rejected = mutableListOf<AiScheduleTool.Rejection>()

        fun addChange(change: ScheduleDiff.Change, reason: String) {
            // 同一批里重复解析出同一条（分句重叠）时只留一份
            if (changes.any { ScheduleDiff.fingerprintOf(listOf(it)) == ScheduleDiff.fingerprintOf(listOf(change)) }) return
            changes += change
            reasons += reason
        }

        fun addOverride(override: ScheduleOverride, reason: String) {
            if (overrides.any { ScheduleOverrides.sameEffect(it, override) }) return
            overrides += override
            overrideReasons += reason
        }

        fun reject(raw: String, reason: String) {
            rejected += AiScheduleTool.Rejection(raw.take(160), reason)
        }
    }

    /**
     * 解析一段通知文字。永远返回一个 [AiScheduleTool.Result]（可能是空改动 + 拒绝项），
     * 不抛异常——调用方是 UI 的「识别」按钮，崩在这里等于整页失效。
     */
    fun parse(text: String, ctx: Context): AiScheduleTool.Result {
        val normalized = normalize(text)
        if (normalized.isBlank()) {
            return AiScheduleTool.Result(message = "没有可识别的文字")
        }
        val out = Builder()
        splitSentences(normalized).forEach { sentence ->
            runCatching { parseSentence(sentence, ctx, out) }
                .onFailure { out.reject(sentence, "这段没能解析（${it.message ?: "未知原因"}）") }
        }
        dropAlreadyApplied(ctx, out)

        val message = summarize(out)
        return AiScheduleTool.Result(
            message = message,
            changes = out.changes,
            reasons = out.reasons,
            overrides = out.overrides,
            overrideReasons = out.overrideReasons,
            rejected = out.rejected,
        )
    }

    // ------------------------------------------------------------------
    // 归一化与分句
    // ------------------------------------------------------------------

    private val RE_SPACES = Regex("""[ \t\u3000]+""")
    private val RE_CN_WEEK = Regex("""第([零一二两三四五六七八九十]{1,3})周""")
    private val RE_CN_SECTION = Regex("""第([零一二两三四五六七八九十]{1,3})节""")
    private val RE_CN_RANGE = Regex(
        """([零一二两三四五六七八九十]{1,3})\s*[-~至到、,，]\s*([零一二两三四五六七八九十]{1,3})\s*节""",
    )
    private val RE_CN_WEEKDAY = Regex("""(周|星期|礼拜)([一二三四五六日天])""")

    /** 全角 → 半角、中文数字 → 阿拉伯、去零宽字符。公开给单测直接钉。 */
    fun normalize(raw: String): String {
        val sb = StringBuilder(raw.length)
        raw.forEach { c ->
            sb.append(
                when (c) {
                    in '０'..'９' -> '0' + (c - '０')
                    in 'Ａ'..'Ｚ' -> 'A' + (c - 'Ａ')
                    in 'ａ'..'ｚ' -> 'a' + (c - 'ａ')
                    '：' -> ':'
                    '，' -> ','
                    '．' -> '.'
                    '／' -> '/'
                    '（' -> '('
                    '）' -> ')'
                    '－', '—', '–' -> '-'
                    '～' -> '~'
                    '\u3000' -> ' '
                    '\u200b', '\u200c', '\u200d', '\ufeff' -> ' '
                    else -> c
                },
            )
        }
        var s = sb.toString()
        // 只换「周 / 节 / 星期」上下文里的中文数字：裸换会把「一次」「一起」这类词改坏
        s = RE_CN_RANGE.replace(s) { m ->
            "${cnNumber(m.groupValues[1]) ?: m.groupValues[1]}-${cnNumber(m.groupValues[2]) ?: m.groupValues[2]}节"
        }
        s = RE_CN_WEEK.replace(s) { m -> "第${cnNumber(m.groupValues[1]) ?: m.groupValues[1]}周" }
        s = RE_CN_SECTION.replace(s) { m -> "第${cnNumber(m.groupValues[1]) ?: m.groupValues[1]}节" }
        s = RE_CN_WEEKDAY.replace(s) { m ->
            val day = cnWeekday(m.groupValues[2]) ?: m.groupValues[2]
            m.groupValues[1] + day
        }
        return RE_SPACES.replace(s, " ").trim()
    }

    private fun cnNumber(value: String): Int? {
        if (value.isEmpty()) return null
        if (value.all { it.isDigit() }) return value.toIntOrNull()
        val digits = mapOf(
            '零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
            '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
        )
        val ten = value.indexOf('十')
        return if (ten < 0) {
            if (value.length == 1) digits[value[0]] else null
        } else {
            val high = if (ten == 0) 1 else digits[value[ten - 1]] ?: return null
            val low = if (ten == value.lastIndex) 0 else digits[value.last()] ?: return null
            high * 10 + low
        }
    }

    private fun cnWeekday(value: String): String? = when (value) {
        "一" -> "1"
        "二" -> "2"
        "三" -> "3"
        "四" -> "4"
        "五" -> "5"
        "六" -> "6"
        "日", "天" -> "7"
        else -> null
    }

    private val RE_SENTENCE_SPLIT = Regex("""[。；;\n\r]+""")

    /** 按句号 / 分号 / 换行切句；空白句丢掉。 */
    fun splitSentences(text: String): List<String> =
        text.split(RE_SENTENCE_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }

    // ------------------------------------------------------------------
    // 实体：时间组
    // ------------------------------------------------------------------

    private data class Span(val start: Int, val end: Int)

    /** 一个「时间」：周次 / 日期 / 星期 三者可组合，节次是可选的。 */
    private data class TimeGroup(
        var week: Int? = null,
        var date: LocalDate? = null,
        var day: Int? = null,
        var start: Int? = null,
        var end: Int? = null,
        var startPos: Int = 0,
        var endPos: Int = 0,
    ) {
        /** 解析成周次：显式周次优先，其次由日期换算（没有学期时只能靠显式周次）。 */
        fun weekOf(ctx: Context): Int? {
            week?.let { return it }
            val date = date ?: return null
            val semester = ctx.semester ?: return null
            return runCatching { ScheduleCalculator.weekNumberOf(semester, date) }.getOrNull()
        }

        fun dayOf(): Int? = day ?: date?.dayOfWeek?.value

        /** 这个时间组的日期（周次 + 星期 / 绝对日期）。 */
        fun dateOf(ctx: Context): LocalDate? {
            date?.let { return it }
            val w = week ?: return null
            val d = day ?: return null
            return ScheduleCalculator.dateOf(ctx.semester, w, d)
        }
    }

    private val RE_WEEK = Regex("""第\s*(\d{1,2})\s*周""")
    private val RE_DATE_MD = Regex("""(?:(20\d{2})\s*年\s*)?(\d{1,2})\s*月\s*(\d{1,2})\s*[日号]""")
    private val RE_DATE_DOT = Regex("""(?<![\d.])(\d{1,2})\s*[./]\s*(\d{1,2})(?![\d.])""")
    private val RE_WEEKDAY = Regex("""(?:周|星期|礼拜)\s*([1-7一二三四五六日天])""")
    private val RE_RELATIVE = Regex("""(本|这|下)\s*(?:周|星期|礼拜)\s*([1-7一二三四五六日天])""")
    private val RE_SECTION_RANGE = Regex("""第?\s*(\d{1,2})\s*[-~至到]\s*(\d{1,2})\s*节""")
    private val RE_SECTION_LIST = Regex("""第?\s*(\d{1,2})\s*[、,]\s*(\d{1,2})\s*节""")
    private val RE_SECTION_SINGLE = Regex("""第\s*(\d{1,2})\s*节""")

    private data class Anchor(
        val span: Span,
        val week: Int? = null,
        val date: LocalDate? = null,
        val day: Int? = null,
    )

    /**
     * 抽时间组：先把周次 / 日期 / 星期各自扫成锚点，再按「紧邻且互补」合并
     * （「第16周周三」「12月17日(周三)」合成一组），最后给每组补节次。
     */
    private fun timeGroups(sentence: String, ctx: Context): List<TimeGroup> {
        val anchors = mutableListOf<Anchor>()
        RE_WEEK.findAll(sentence).forEach { m ->
            val week = m.groupValues[1].toIntOrNull() ?: return@forEach
            anchors += Anchor(Span(m.range.first, m.range.last + 1), week = week)
        }
        RE_DATE_MD.findAll(sentence).forEach { m ->
            val month = m.groupValues[2].toIntOrNull() ?: return@forEach
            val day = m.groupValues[3].toIntOrNull() ?: return@forEach
            val year = m.groupValues[1].toIntOrNull()
            val date = year?.let { runCatching { LocalDate.of(it, month, day) }.getOrNull() }
                ?: resolveMonthDay(month, day, ctx)
                ?: return@forEach
            anchors += Anchor(Span(m.range.first, m.range.last + 1), date = date)
        }
        RE_DATE_DOT.findAll(sentence).forEach { m ->
            val month = m.groupValues[1].toIntOrNull() ?: return@forEach
            val day = m.groupValues[2].toIntOrNull() ?: return@forEach
            val date = resolveMonthDay(month, day, ctx) ?: return@forEach
            anchors += Anchor(Span(m.range.first, m.range.last + 1), date = date)
        }
        RE_RELATIVE.findAll(sentence).forEach { m ->
            val day = weekdayValue(m.groupValues[2]) ?: return@forEach
            val week = relativeWeek(m.groupValues[1], ctx) ?: return@forEach
            anchors += Anchor(Span(m.range.first, m.range.last + 1), week = week, day = day)
        }
        RE_WEEKDAY.findAll(sentence).forEach { m ->
            val day = weekdayValue(m.groupValues[1]) ?: return@forEach
            anchors += Anchor(Span(m.range.first, m.range.last + 1), day = day)
        }
        if (anchors.isEmpty()) return emptyList()

        // 同一段文字会被多个正则命中（「本周3」既是相对周几，也含「周3」）：
        // 同起点留长的、被别的锚点覆盖的丢掉，否则一个时间会变成两个组
        val unique = mutableListOf<Anchor>()
        anchors
            .sortedWith(compareBy({ it.span.start }, { -(it.span.end - it.span.start) }))
            .forEach { anchor ->
                val overlaps = unique.any {
                    it.span.start < anchor.span.end && anchor.span.start < it.span.end
                }
                if (!overlaps) unique += anchor
            }

        val sorted = unique.sortedBy { it.span.start }
        val groups = mutableListOf<TimeGroup>()
        var current: TimeGroup? = null
        sorted.forEach { anchor ->
            val group = current
            if (group != null && mergeable(group, anchor)) {
                group.week = group.week ?: anchor.week
                group.date = group.date ?: anchor.date
                group.day = group.day ?: anchor.day
                group.endPos = maxOf(group.endPos, anchor.span.end)
            } else {
                val next = TimeGroup(
                    week = anchor.week,
                    date = anchor.date,
                    day = anchor.day,
                    startPos = anchor.span.start,
                    endPos = anchor.span.end,
                )
                groups += next
                current = next
            }
        }
        // 节次：在每组之后 12 个字符内找，找不到就留空（沿用课程自带节次）
        groups.forEachIndexed { index, group ->
            val limit = groups.getOrNull(index + 1)?.startPos ?: sentence.length
            val window = sentence.substring(group.endPos, minOf(group.endPos + 12, limit))
            sectionsIn(window)?.let { (start, end) ->
                group.start = start
                group.end = end
            }
        }
        return groups
    }

    /**
     * 两个锚点能不能并成一个时间组：必须紧邻（≤2 字符）且**互补**——
     * 周 + 星期 / 日期 + 星期 / 周 + 日期 / 日期 + 周。
     *
     * 距离闸是必需的：「第16周周三调至第16周周五」里两个「第16周」之间隔着「调至」，
     * 只看互补会把源与目标并成同一个时间。
     */
    private fun mergeable(group: TimeGroup, anchor: Anchor): Boolean {
        if (anchor.span.start - group.endPos > 2) return false
        val addWeek = anchor.week != null && anchor.day == null && anchor.date == null
        val addDate = anchor.date != null && anchor.week == null && anchor.day == null
        val addDay = anchor.day != null && anchor.week == null && anchor.date == null
        return when {
            addWeek -> group.week == null
            addDate -> group.date == null
            addDay -> group.day == null
            else -> false
        }
    }

    private fun weekdayValue(raw: String): Int? = when (raw) {        "一", "1" -> 1
        "二", "2" -> 2
        "三", "3" -> 3
        "四", "4" -> 4
        "五", "5" -> 5
        "六", "6" -> 6
        "日", "天", "7" -> 7
        else -> null
    }

    private fun relativeWeek(prefix: String, ctx: Context): Int? {
        val semester = ctx.semester
        val current = ScheduleCalculator.todayWeekOf(semester, ctx.today) ?: return null
        return when (prefix) {
            "本", "这" -> current
            "下" -> current + 1
            else -> null
        }
    }

    /** `3-4节` / `3、4节` / `第3节` → (start, end)。 */
    private fun sectionsIn(window: String): Pair<Int, Int>? {
        RE_SECTION_RANGE.find(window)?.let { m ->
            val a = m.groupValues[1].toIntOrNull() ?: return@let
            val b = m.groupValues[2].toIntOrNull() ?: return@let
            return validSpan(a, b)
        }
        RE_SECTION_LIST.find(window)?.let { m ->
            val a = m.groupValues[1].toIntOrNull() ?: return@let
            val b = m.groupValues[2].toIntOrNull() ?: return@let
            return validSpan(a, b)
        }
        RE_SECTION_SINGLE.find(window)?.let { m ->
            val a = m.groupValues[1].toIntOrNull() ?: return@let
            return validSpan(a, a)
        }
        return null
    }

    private fun validSpan(start: Int, end: Int): Pair<Int, Int>? =
        if (start in 1..AiScheduleTool.MAX_SECTION && end in start..AiScheduleTool.MAX_SECTION) {
            start to end
        } else {
            null
        }

    private fun resolveMonthDay(month: Int, day: Int, ctx: Context): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        val base = ctx.semester?.let { runCatching { ScheduleCalculator.parseDate(it.startDate) }.getOrNull() }
            ?: ctx.today
        var date = runCatching { LocalDate.of(base.year, month, day) }.getOrNull() ?: return null
        // 学期跨年（9 月开学、次年 1 月放假）：月份比开学月小很多时算下一年
        if (date.isBefore(base.minusDays(120))) {
            date = date.plusYears(1)
        }
        return date
    }

    // ------------------------------------------------------------------
    // 实体：课程 / 教室 / 动词
    // ------------------------------------------------------------------

    private val RE_COURSE_BRACKET = Regex("""《([^》]{1,30})》""")
    private val RE_COURSE_QUOTE = Regex("""[「“"]([^」”"]{1,30})[」”"]""")

    /** 简称 → 全称（校内常用）。只做「包含」匹配，不做模糊相似度。 */
    private val COURSE_ALIASES = mapOf(
        "高数" to "高等数学",
        "大英" to "大学英语",
        "线代" to "线性代数",
        "大物" to "大学物理",
        "概统" to "概率论与数理统计",
        "概率论" to "概率论与数理统计",
        "马原" to "马克思主义基本原理",
        "毛概" to "毛泽东思想和中国特色社会主义理论体系概论",
        "思修" to "思想道德与法治",
        "近代史" to "中国近现代史纲要",
        "现史" to "中国近现代史纲要",
    )

    /** 句子里用书名号 / 引号标出来的课程名（未与课表对齐）。 */
    private fun bracketTokens(sentence: String): List<String> {
        val tokens = mutableListOf<String>()
        RE_COURSE_BRACKET.findAll(sentence).forEach { tokens += it.groupValues[1].trim() }
        RE_COURSE_QUOTE.findAll(sentence).forEach { tokens += it.groupValues[1].trim() }
        return tokens.filter { it.length >= 2 }
    }

    /** 句子里提到的课程（去重后按课表顺序）。 */
    private fun matchedCourses(sentence: String, ctx: Context): List<Course> {
        val real = ctx.courses.filter { it.kind != CourseKind.Exam }
        val tokens = bracketTokens(sentence)
        val names = mutableSetOf<String>()
        tokens.forEach { token ->
            val expanded = COURSE_ALIASES[token] ?: token
            real.filter { nameMatches(expanded, it.name) }.forEach { names += it.name }
        }
        if (names.isEmpty()) {
            // 没有书名号：直接找课表里的课名（≥2 字），长的优先，避免「体育」命中「体育馆」
            real.map { it.name }.distinct()
                .filter { it.length >= 2 && mentions(sentence, it) }
                .sortedByDescending { it.length }
                .forEach { names += it }
        }
        if (names.isEmpty()) {
            COURSE_ALIASES.forEach { (alias, full) ->
                if (mentions(sentence, alias)) {
                    real.filter { nameMatches(full, it.name) }.forEach { names += it.name }
                }
            }
        }
        return real.filter { it.name in names }.distinctBy { it.name }
    }

    /**
     * 句子里是否**真的**提到这个词：短课名（「体育」）不能命中更长的场所名（「体育馆」）。
     * 命中点后面紧跟「馆 / 楼 / 室 / 场」时换下一个位置再找。
     */
    private fun mentions(sentence: String, word: String): Boolean {
        var from = 0
        while (true) {
            val index = sentence.indexOf(word, from)
            if (index < 0) return false
            val after = sentence.getOrNull(index + word.length)
            if (after == null || after !in "馆楼室场") return true
            from = index + 1
        }
    }

    private fun nameMatches(token: String, name: String): Boolean =
        name == token || (token.length >= 2 && name.contains(token)) || (name.length >= 2 && token.contains(name))

    private val RE_ROOM_LABEL = Regex(
        """(?:教室|地点|上课地点)\s*(?:改|换|调)?(?:为|至|到|在)?\s*:?\s*([^\s,，。;；]{2,20})""",
    )
    private val RE_ROOM_VERB = Regex("""(?:改|换|调)(?:为|至|到|在)\s*([^\s,，。;；]{2,20})""")
    private val RE_ROOM_WORD = Regex("""([^\s,，。;；]{0,6}(?:楼|馆|机房|实验室|教室)[A-Za-z0-9\u4e00-\u9fa5]{0,8})""")

    private fun roomIn(sentence: String): String? {
        fun accept(token: String?): String? {
            val value = token?.trim()?.trimEnd('，', ',', '。', ';', '；') ?: return null
            if (value.length < 2) return null
            // 时间是「周五」「第3节」「12月17日」这类，不是教室
            if (value.any { it in "周星期节月日" } && !value.contains("楼")) return null
            return value
        }
        RE_ROOM_LABEL.find(sentence)?.let { return accept(it.groupValues[1]) }
        RE_ROOM_VERB.find(sentence)?.let { return accept(it.groupValues[1]) }
        RE_ROOM_WORD.find(sentence)?.let { return accept(it.groupValues[1]) }
        return null
    }

    private val RE_VERB_MOVE = Regex("""调(?:整|换|课)?\s*(?:至|到)|改(?:为|到|至)|换(?:至|到)|移至|搬至|顺延""")
    private val RE_VERB_STOP = Regex("""停课|停上|暂停|取消|放假|不(?:上|安排)课|停一次""")
    private val RE_VERB_MAKEUP = Regex("""补课|补上|加课""")
    private val RE_FOLLOW_HINT = Regex("""课表|教学安排""")
    private val RE_FOLLOW_VERB = Regex("""按(?:照)?""")
    private val RE_TEACHER = Regex("""(?:任课教师|教师|老师)\s*(?:改|换|调整)(?:为|成)?\s*([^\s,，。;；]{2,10})""")

    // ------------------------------------------------------------------
    // 句子 → 改动
    // ------------------------------------------------------------------

    private fun parseSentence(sentence: String, ctx: Context, out: Builder) {
        val groups = timeGroups(sentence, ctx)
        val courses = matchedCourses(sentence, ctx)
        val room = roomIn(sentence)
        val follow = RE_FOLLOW_HINT.containsMatchIn(sentence) && RE_FOLLOW_VERB.containsMatchIn(sentence)
        val stop = RE_VERB_STOP.containsMatchIn(sentence)
        val makeup = RE_VERB_MAKEUP.containsMatchIn(sentence)
        val move = RE_VERB_MOVE.containsMatchIn(sentence)
        val teacher = RE_TEACHER.find(sentence)?.groupValues?.get(1)

        // 点名了课程却在课表里找不到：不能退回「整天停课」去猜——那会把同一天别的课也停掉
        val named = bracketTokens(sentence)
        if (named.isNotEmpty() && courses.isEmpty()) {
            out.reject(sentence, "课表里没有《${named.first()}》这门课（先确认课表已导入或名字是否写全）")
            return
        }

        when {
            // ① 借课 / 补课：「某日按某周某天的课表上课」
            follow -> handleFollow(sentence, ctx, out)
            // ② 停课 / 放假
            stop -> handleStop(sentence, groups, courses, ctx, out)
            // ③ 补课：在某个时间额外上一次（不是挪课）
            makeup && courses.size == 1 -> handleMakeup(sentence, groups, courses.single(), ctx, out)
            // ④ 没有时间信息时，「改为 X」只能是换教师 / 换教室，不是调课——
            //    必须排在 move 之前（「教师改为王五」里的「改为」也会命中调课动词）
            groups.isEmpty() && courses.size == 1 && teacher != null ->
                handleTeacherOnly(sentence, groups, courses.single(), teacher, ctx, out)
            groups.isEmpty() && courses.size == 1 && room != null ->
                handleRoomOnly(sentence, groups, courses.single(), room, ctx, out)
            // ⑤ 调课（含换教室）
            move -> handleMove(sentence, groups, courses, room, ctx, out)
            // ⑥ 只换了教师 / 教室
            teacher != null && courses.size == 1 ->
                handleTeacherOnly(sentence, groups, courses.single(), teacher, ctx, out)
            room != null && courses.size == 1 ->
                handleRoomOnly(sentence, groups, courses.single(), room, ctx, out)
            // ⑦ 没有任何可执行信息：不报噪音（「补课时间另行通知」这类）
            groups.isEmpty() && courses.isEmpty() -> Unit
            else -> out.reject(sentence, "没识别出要调哪门课、调到什么时间")
        }
    }

    private fun handleFollow(sentence: String, ctx: Context, out: Builder) {
        val verb = RE_FOLLOW_VERB.find(sentence) ?: return
        val before = sentence.substring(0, verb.range.first)
        val after = sentence.substring(verb.range.first)
        val target = timeGroups(before, ctx).lastOrNull()
        val source = timeGroups(after, ctx).firstOrNull()
        if (target == null || source == null) {
            out.reject(sentence, "借课要同时写清「哪一天」和「按哪一周/哪一天的课表」")
            return
        }
        val targetDate = target.dateOf(ctx)
        val sourceWeek = source.weekOf(ctx)
        val sourceDay = source.dayOf()
        if (targetDate == null || sourceWeek == null || sourceDay == null) {
            out.reject(sentence, "借课的日期或源课表算不出来（学期未配置或日期不全）")
            return
        }
        out.addOverride(
            ScheduleOverride(
                fromDate = targetDate.toString(),
                toDate = targetDate.toString(),
                kind = OverrideKind.FOLLOW,
                sourceWeek = sourceWeek,
                sourceWeekday = sourceDay,
                note = sentence.take(40),
            ),
            "按第${sourceWeek}周${weekdayLabel(sourceDay)}的课表上课",
        )
    }

    private fun handleStop(
        sentence: String,
        groups: List<TimeGroup>,
        courses: List<Course>,
        ctx: Context,
        out: Builder,
    ) {
        if (courses.isNotEmpty() && groups.isNotEmpty()) {
            // 停一门课的一次 = 缩周（不是整天停课，SUSPENDED 会误伤同一天别的课）
            courses.forEach { course -> shrinkOneWeek(course, groups.first(), sentence, ctx, out) }
            return
        }
        if (groups.isNotEmpty()) {
            val dates = groups.mapNotNull { it.dateOf(ctx) }.sorted()
            if (dates.isEmpty()) {
                out.reject(sentence, "停课日期算不出来（缺学期或日期写法不认识）")
                return
            }
            val from = dates.first()
            val to = dates.last()
            out.addOverride(
                ScheduleOverride(
                    fromDate = from.toString(),
                    toDate = to.toString(),
                    kind = OverrideKind.SUSPENDED,
                    note = sentence.take(40),
                ),
                if (from == to) "${shortDate(from)} 停课" else "${shortDate(from)} 至 ${shortDate(to)} 停课",
            )
            return
        }
        out.reject(sentence, "停课通知里没有日期或周次")
    }

    private fun handleMove(
        sentence: String,
        groups: List<TimeGroup>,
        courses: List<Course>,
        room: String?,
        ctx: Context,
        out: Builder,
    ) {
        if (groups.isEmpty()) {
            out.reject(sentence, "调课通知里没有时间（日期 / 周次 / 星期）")
            return
        }
        if (groups.size == 1) {
            // 只有一个时间：可能是「换教室」，也可能缺目标时间
            if (courses.size == 1 && room != null) {
                handleRoomOnly(sentence, groups, courses.single(), room, ctx, out)
            } else {
                out.reject(sentence, "只写了一个时间，没说要调到什么时候")
            }
            return
        }
        val from = groups[0]
        val to = groups[1]
        // 目标没写周次 = 同周内调（「周三调到周五」）
        if (to.week == null && to.date == null) {
            to.week = from.week ?: from.weekOf(ctx)
            to.date = from.date
        }
        if (courses.size > 1) {
            out.reject(sentence, "这句话提到多门课（${courses.joinToString("、") { it.name }}），没法确定调哪一门")
            return
        }
        if (courses.size == 1) {
            moveCourse(courses.single(), from, to, room, sentence, ctx, out)
        } else {
            moveWholeDay(from, to, sentence, ctx, out)
        }
    }

    /** 调一门课：缩周 + 目标周新增；没写周次时按「整门课」改时间/地点。 */
    private fun moveCourse(
        course: Course,
        from: TimeGroup,
        to: TimeGroup,
        room: String?,
        sentence: String,
        ctx: Context,
        out: Builder,
    ) {
        val week = from.weekOf(ctx)
        val fromDay = from.dayOf()
        val rows = ctx.courses.filter {
            it.kind != CourseKind.Exam &&
                it.name == course.name &&
                (week == null || week in it.weeks) &&
                (fromDay == null || it.day == fromDay) &&
                (from.start == null || it.startSection == from.start)
        }
        if (rows.isEmpty()) {
            out.reject(sentence, "课表里找不到《${course.name}》在${weekLabel(week, fromDay)}的这一块")
            return
        }
        if (rows.size > 1) {
            out.reject(sentence, "《${course.name}》在课表里有 ${rows.size} 块，没法确定是哪一块（写成「第N周周X第M节」可精确定位）")
            return
        }
        val row = rows.single()
        val targetDay = to.dayOf() ?: row.day
        val start = to.start ?: row.startSection
        val end = to.end ?: row.endSection
        val position = room ?: row.position

        if (week == null) {
            // 整门课改时间 / 地点（「《C语言》周五5-8节改在实验楼B301」）
            val updated = row.copy(
                day = targetDay,
                startSection = start,
                endSection = end,
                position = position,
            )
            if (ScheduleDiff.fingerprint(updated) == ScheduleDiff.fingerprint(row)) {
                out.reject(sentence, "改动前后完全一样，没有可应用的变化")
                return
            }
            out.addChange(
                ScheduleDiff.Change(ScheduleDiff.ChangeKind.MODIFIED, old = row, new = updated),
                "《${row.name}》整门课改为${weekdayLabel(targetDay)}第${start}-${end}节${if (room != null) " · $room" else ""}",
            )
            return
        }
        if (targetDay == row.day && start == row.startSection && end == row.endSection && position == row.position) {
            out.reject(sentence, "目标与原安排一样，没有可应用的变化")
            return
        }
        val remaining = row.weeks - week
        if (remaining.isEmpty()) {
            out.addChange(
                ScheduleDiff.Change(ScheduleDiff.ChangeKind.REMOVED, old = row),
                "《${row.name}》第${week}周没有其他周次，整门课移走",
            )
        } else {
            out.addChange(
                ScheduleDiff.Change(
                    ScheduleDiff.ChangeKind.MODIFIED,
                    old = row,
                    new = row.copy(weeks = remaining),
                ),
                "《${row.name}》第${week}周调出（其余周次不变）",
            )
        }
        out.addChange(
            ScheduleDiff.Change(
                ScheduleDiff.ChangeKind.ADDED,
                new = row.copy(
                    id = 0,
                    weeks = setOf(week),
                    day = targetDay,
                    startSection = start,
                    endSection = end,
                    position = position,
                ),
            ),
            "《${row.name}》第${week}周改到${weekdayLabel(targetDay)}第${start}-${end}节" +
                if (room != null) " · $room" else "",
        )
    }

    /** 整天调课：源日停课 + 目标日按源槽位上课（与调休同一套日期覆盖）。 */
    private fun moveWholeDay(from: TimeGroup, to: TimeGroup, sentence: String, ctx: Context, out: Builder) {
        val fromWeek = from.weekOf(ctx)
        val fromDay = from.dayOf()
        val toWeek = to.weekOf(ctx)
        val toDay = to.dayOf()
        val fromDate = from.dateOf(ctx) ?: ScheduleCalculator.dateOf(ctx.semester, fromWeek ?: 0, fromDay ?: 0)
        val toDate = to.dateOf(ctx) ?: ScheduleCalculator.dateOf(ctx.semester, toWeek ?: 0, toDay ?: 0)
        if (fromWeek == null || fromDay == null || toWeek == null || toDay == null || fromDate == null || toDate == null) {
            out.reject(sentence, "整天调课需要写清源日期与目标日期（学期未配置时算不出日期）")
            return
        }
        out.addOverride(
            ScheduleOverride(
                fromDate = fromDate.toString(),
                toDate = fromDate.toString(),
                kind = OverrideKind.SUSPENDED,
                note = sentence.take(40),
            ),
            "${shortDate(fromDate)} 停课（调走）",
        )
        out.addOverride(
            ScheduleOverride(
                fromDate = toDate.toString(),
                toDate = toDate.toString(),
                kind = OverrideKind.FOLLOW,
                sourceWeek = fromWeek,
                sourceWeekday = fromDay,
                note = sentence.take(40),
            ),
            "${shortDate(toDate)} 按第${fromWeek}周${weekdayLabel(fromDay)}的课表上课",
        )
    }

    /** 停一门课的一次：从该周的 weeks 里摘掉（不删整行、不整天停课）。 */
    private fun shrinkOneWeek(
        course: Course,
        at: TimeGroup,
        sentence: String,
        ctx: Context,
        out: Builder,
    ) {
        val week = at.weekOf(ctx)
        val day = at.dayOf()
        val rows = ctx.courses.filter {
            it.kind != CourseKind.Exam &&
                it.name == course.name &&
                (week == null || week in it.weeks) &&
                (day == null || it.day == day)
        }
        if (rows.isEmpty()) {
            out.reject(sentence, "课表里找不到《${course.name}》在${weekLabel(week, day)}的这一块")
            return
        }
        if (rows.size > 1) {
            out.reject(sentence, "《${course.name}》有 ${rows.size} 块，没法确定停哪一块")
            return
        }
        val row = rows.single()
        if (week == null) {
            out.reject(sentence, "停课通知里没有周次或日期")
            return
        }
        val remaining = row.weeks - week
        if (remaining.isEmpty()) {
            out.addChange(
                ScheduleDiff.Change(ScheduleDiff.ChangeKind.REMOVED, old = row),
                "《${row.name}》只上第${week}周，停课后整门课移除",
            )
        } else {
            out.addChange(
                ScheduleDiff.Change(
                    ScheduleDiff.ChangeKind.MODIFIED,
                    old = row,
                    new = row.copy(weeks = remaining),
                ),
                "《${row.name}》第${week}周停课",
            )
        }
    }

    /** 补课：在指定时间额外上一次（ADDED）。该时段本来就有这门课时不当补课处理。 */
    private fun handleMakeup(
        sentence: String,
        groups: List<TimeGroup>,
        course: Course,
        ctx: Context,
        out: Builder,
    ) {
        val at = groups.firstOrNull()
        if (at == null) {
            out.reject(sentence, "补课通知里没有时间")
            return
        }
        val week = at.weekOf(ctx)
        val day = at.dayOf()
        if (week == null || day == null) {
            out.reject(sentence, "补课通知里没有周次或日期")
            return
        }
        val start = at.start ?: course.startSection
        val end = at.end ?: course.endSection
        val exists = ctx.courses.any {
            it.kind != CourseKind.Exam &&
                it.name == course.name &&
                it.day == day &&
                week in it.weeks &&
                it.startSection == start
        }
        if (exists) {
            out.reject(sentence, "课表里这一周已经有《${course.name}》，看起来不是补课")
            return
        }
        out.addChange(
            ScheduleDiff.Change(
                ScheduleDiff.ChangeKind.ADDED,
                new = course.copy(
                    id = 0,
                    weeks = setOf(week),
                    day = day,
                    startSection = start,
                    endSection = end,
                ),
            ),
            "《${course.name}》第${week}周${weekdayLabel(day)}补课",
        )
    }

    /** 只换教师：有周次就只动那一周，没写周次就动整门课。 */
    private fun handleTeacherOnly(
        sentence: String,
        groups: List<TimeGroup>,
        course: Course,
        rawTeacher: String,
        ctx: Context,
        out: Builder,
    ) {
        val teacher = rawTeacher.removeSuffix("老师").removeSuffix("教师").trim()
        if (teacher.length < 2) {
            out.reject(sentence, "没读出换的是哪位教师")
            return
        }
        val at = groups.firstOrNull()
        val week = at?.weekOf(ctx)
        val day = at?.dayOf()
        val rows = ctx.courses.filter {
            it.kind != CourseKind.Exam &&
                it.name == course.name &&
                (week == null || week in it.weeks) &&
                (day == null || it.day == day)
        }
        if (rows.isEmpty()) {
            out.reject(sentence, "课表里找不到《${course.name}》")
            return
        }
        if (rows.size > 1) {
            out.reject(sentence, "《${course.name}》有 ${rows.size} 块，没法确定改哪一块")
            return
        }
        val row = rows.single()
        if (row.teacher == teacher) {
            out.reject(sentence, "教师没有变化（原本就是 $teacher）")
            return
        }
        if (week == null) {
            out.addChange(
                ScheduleDiff.Change(
                    ScheduleDiff.ChangeKind.MODIFIED,
                    old = row,
                    new = row.copy(teacher = teacher),
                ),
                "《${row.name}》整门课换教师为 $teacher",
            )
            return
        }
        val remaining = row.weeks - week
        if (remaining.isNotEmpty()) {
            out.addChange(
                ScheduleDiff.Change(
                    ScheduleDiff.ChangeKind.MODIFIED,
                    old = row,
                    new = row.copy(weeks = remaining),
                ),
                "《${row.name}》第${week}周换教师（其余周次不变）",
            )
        }
        out.addChange(
            ScheduleDiff.Change(
                ScheduleDiff.ChangeKind.ADDED,
                new = row.copy(id = 0, weeks = setOf(week), teacher = teacher),
            ),
            "《${row.name}》第${week}周换教师为 $teacher",
        )
    }

    /** 只换教室 / 教师：有周次就只动那一周，没写周次就动整门课。 */
    private fun handleRoomOnly(
        sentence: String,
        groups: List<TimeGroup>,
        course: Course,
        room: String,
        ctx: Context,
        out: Builder,
    ) {
        val at = groups.firstOrNull()
        val week = at?.weekOf(ctx)
        val day = at?.dayOf()
        val rows = ctx.courses.filter {
            it.kind != CourseKind.Exam &&
                it.name == course.name &&
                (week == null || week in it.weeks) &&
                (day == null || it.day == day)
        }
        if (rows.isEmpty()) {
            out.reject(sentence, "课表里找不到《${course.name}》")
            return
        }
        if (rows.size > 1) {
            out.reject(sentence, "《${course.name}》有 ${rows.size} 块，没法确定改哪一块")
            return
        }
        val row = rows.single()
        if (row.position == room) {
            out.reject(sentence, "教室没有变化（原本就是 $room）")
            return
        }
        if (week == null) {
            out.addChange(
                ScheduleDiff.Change(
                    ScheduleDiff.ChangeKind.MODIFIED,
                    old = row,
                    new = row.copy(position = room),
                ),
                "《${row.name}》整门课换到 $room",
            )
            return
        }
        val remaining = row.weeks - week
        if (remaining.isNotEmpty()) {
            out.addChange(
                ScheduleDiff.Change(
                    ScheduleDiff.ChangeKind.MODIFIED,
                    old = row,
                    new = row.copy(weeks = remaining),
                ),
                "《${row.name}》第${week}周换教室（其余周次不变）",
            )
        }
        out.addChange(
            ScheduleDiff.Change(
                ScheduleDiff.ChangeKind.ADDED,
                new = row.copy(id = 0, weeks = setOf(week), position = room),
            ),
            "《${row.name}》第${week}周换到 $room",
        )
    }

    // ------------------------------------------------------------------
    // 收尾：去重 / 已生效 / 结论
    // ------------------------------------------------------------------

    private fun dropAlreadyApplied(ctx: Context, out: Builder) {
        if (ctx.existingOverrides.isEmpty() || out.overrides.isEmpty()) return
        val reasons = out.overrideReasons.toMutableList()
        while (reasons.size < out.overrides.size) reasons += ""
        val pairs = out.overrides.zip(reasons)
        out.overrides.clear()
        out.overrideReasons.clear()
        pairs.forEach { (candidate, reason) ->
            if (ctx.existingOverrides.any { ScheduleOverrides.sameEffect(it, candidate) }) {
                out.reject(
                    ScheduleOverrides.describe(candidate, ctx.semester),
                    "这条日期安排已经生效，无需重复应用",
                )
            } else {
                out.overrides += candidate
                out.overrideReasons += reason
            }
        }
    }

    private fun summarize(out: Builder): String {
        // 计数单位是「一次调课」（与处置页 / 通知 / 历史记录同口径），不是行级 Change
        val changeCount = ScheduleDiff.group(out.changes).size
        val overrideCount = out.overrides.size
        if (changeCount == 0 && overrideCount == 0) {
            return if (out.rejected.isEmpty()) {
                "没识别出可执行的改动"
            } else {
                "没识别出可执行的改动，看下面的「未识别」"
            }
        }
        val parts = mutableListOf<String>()
        if (changeCount > 0) parts += "$changeCount 处课表改动"
        if (overrideCount > 0) parts += "$overrideCount 条日期安排"
        return "识别到 " + parts.joinToString("、") + "，确认后应用"
    }

    private fun weekLabel(week: Int?, day: Int?): String = when {
        week != null && day != null -> "第${week}周${weekdayLabel(day)}"
        week != null -> "第${week}周"
        day != null -> weekdayLabel(day)
        else -> "课表"
    }

    private fun weekdayLabel(day: Int): String =
        listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日").getOrNull(day - 1) ?: "周$day"

    private fun shortDate(date: LocalDate): String = "${date.monthValue}月${date.dayOfMonth}日"
}

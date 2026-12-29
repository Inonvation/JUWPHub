package edu.jxslu.schedule.data.mcp

import android.content.Context
import androidx.room.withTransaction
import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.data.local.JuwDatabase
import edu.jxslu.schedule.data.repo.ExamSnapshotStore
import edu.jxslu.schedule.domain.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.LocalDateTime
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.*

/** 只读本地快照。检查日期和实际保存的数据可能不同，尤其考试空结果会保留上次快照。 */
internal class CampusData(private val app: Context) {
    suspend fun read(tool: CampusTool, input: CampusQuery): JsonObject {
        val prefs = Graph.displayPrefs(app)
        val result = when (tool) {
            CampusTool.Schedule -> {
                val id = Graph.repository(app).currentTimetableId.first()
                val db = JuwDatabase.get(app)
                val schedule = db.withTransaction {
                    campusSchedule(input.date, input.days,
                        db.semesterConfigDao().getForTimetable(id)?.toDomain(),
                        db.courseDao().getForTimetable(id).map { it.toDomain() },
                        db.timeSlotDao().getForTimetable(id).map { it.toDomain() },
                        db.dateOverrideDao().getForTimetable(id).map { it.toDomain() })
                }
                schedule + checkedOn(prefs.scheduleCheckMillis())
            }
            CampusTool.Exams -> {
                val snapshot = ExamSnapshotStore(app).loadOrNull()
                val legacyCheck = if (snapshot?.checkedAtMillis == 0L) prefs.examAlertCheckMillis() else 0L
                campusExams(snapshot, Graph.repository(app).currentTerm(),
                    upcomingOnly = input.upcomingOnly, legacyCheck = legacyCheck)
            }
            CampusTool.Scores -> campusScores(Graph.scoreRepository(app).getAll(), input.term,
                prefs.scoreIncludeFreeElectives.first(), input.summaryOnly) + importedOn(prefs.scoreSyncDate.first())
            CampusTool.Progress -> {
                val db = JuwDatabase.get(app)
                db.withTransaction {
                    val dao = db.scholarProgressDao()
                    campusProgress(dao.getGroups().map { it.toDomain() }, dao.getCourses().map { it.toDomain() })
                } + importedOn(prefs.scholarSyncDate.first())
            }
        }
        val protected = protectCampusData(JsonObject(result), listOf(
            prefs.profileName.first(), prefs.profileStudentId.first(), prefs.profileClass.first(),
        ))
        return buildJsonObject {
            put("source", "手机本地缓存，非实时查询")
            put("today", LocalDate.now().toString())
            protected.forEach { (k, v) -> put(k, v) }
        }
    }

    private fun checkedOn(millis: Long) = buildJsonObject {
        if (millis > 0) put("lastCheckDate", Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toString())
    }

    private fun importedOn(date: String) = buildJsonObject {
        if (date.isNotBlank()) put("lastImportDate", date)
    }
}

private fun missing() = buildJsonObject {
    put("status", "本地暂无对应数据，请先在应用中同步或导入。")
}

internal fun campusSchedule(
    start: LocalDate, days: Int, semester: SemesterConfig?, courses: List<Course>,
    slots: List<TimeSlot>, overrides: List<ScheduleOverride>,
): JsonObject {
    require(days in 1..7)
    // 考试可自动并入课表，查询课表不能顺带拿到未授权的考试。
    val classes = courses.filterNot { it.kind == CourseKind.Exam }
    if (semester == null || classes.isEmpty()) return missing()
    val plan = ScheduleOverrides.plan(overrides, semester)
    return buildJsonObject {
        putJsonArray("days") {
            repeat(days) { offset ->
                val date = start.plusDays(offset.toLong())
                val week = ScheduleCalculator.todayWeekOf(semester, date)
                addJsonObject {
                    put("date", date.toString())
                    if (week == null) {
                        put("status", "不在当前课表学期内")
                        return@addJsonObject
                    }
                    put("week", week)
                    val day = date.dayOfWeek.value
                    put("suspended", ScheduleOverrides.isSuspended(plan, week, day))
                    val items = ScheduleCalculator.coursesOnDay(classes, week, day, plan)
                    putJsonArray("classes") {
                        items.sortedBy { ScheduleCalculator.courseStartMinutes(slots, it) }.forEach { c ->
                            addJsonObject {
                                put("name", c.name)
                                put("kind", c.kind.label)
                                put("room", c.position)
                                put("teacher", c.teacher)
                                put("sections", sectionRange(c))
                                put("start", clockOf(slots, c))
                                put("end", ScheduleCalculator.courseEndMinutes(slots, c)?.let(::minutesToClock))
                            }
                        }
                    }
                }
            }
        }
    }
}

private val EXAM_CLOCK_RE = Regex("""^(\d{1,2}):(\d{2})$""")

/**
 * 教务给的时刻可能是 `8:30`（单数字小时，`ExamScheduleParser.TIME_RE` 放行）；
 * `LocalDateTime.parse` 与按字符串排序都要求 `08:30`，这里统一补零。非法返回 null。
 */
private fun examClock(raw: String): String? {
    val m = EXAM_CLOCK_RE.matchEntire(raw.trim()) ?: return null
    val hour = m.groupValues[1].toInt()
    val minute = m.groupValues[2].toInt()
    if (hour !in 0..23 || minute !in 0..59) return null
    // 固定 ASCII 数字：LocalDateTime.parse 不认本地化的数字。
    return String.format(Locale.ROOT, "%02d:%02d", hour, minute)
}

private fun ExamMapper.ExamEntry.statusAt(now: LocalDateTime): String {
    val startClock = examClock(startTime) ?: return "unknown"
    val endClock = examClock(endTime) ?: return "unknown"
    return try {
        val start = LocalDateTime.parse(date + "T" + startClock)
        val end = LocalDateTime.parse(date + "T" + endClock)
        when {
            end <= start -> "unknown"
            now < start -> "upcoming"
            now < end -> "ongoing"
            else -> "finished"
        }
    } catch (_: DateTimeParseException) {
        "unknown"
    }
}

internal fun campusExams(
    snapshot: ExamSnapshotStore.Snapshot?, currentTerm: String? = null,
    now: ZonedDateTime = ZonedDateTime.now(), upcomingOnly: Boolean = false, legacyCheck: Long = 0L,
): JsonObject = buildJsonObject {
    if (snapshot == null) {
        put("status", "尚未同步考试安排或缓存不可用，请先在应用中同步。")
        return@buildJsonObject
    }
    val term = snapshot.emptyTerm ?: snapshot.term
    val exams = if (snapshot.emptyTerm != null) emptyList() else snapshot.exams
    val checkedAt = snapshot.checkedAtMillis.takeIf { it > 0 } ?: legacyCheck
    val checked = checkedAt.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atZone(now.zone).toLocalDate() }
    if (checked != null) put("lastCheckDate", checked.toString())
    if (TermNaming.parse(term) != null) put("term", term)
    put("timeZone", now.zone.id)
    when {
        TermNaming.parse(currentTerm) != null && TermNaming.parse(term) != null && term != currentTerm ->
            put("sourceNote", "考试与当前课表学期不同，请核对学期。")
        checked != null && checked <= now.toLocalDate().minusDays(7) ->
            put("sourceNote", "距上次检查已满 7 天，安排可能有变化。")
    }
    val items = exams.sortedBy { it.date + (examClock(it.startTime) ?: it.startTime) }
        .map { it to it.statusAt(now.toLocalDateTime()) }
        .filter { !upcomingOnly || it.second == "upcoming" }
    if (exams.isEmpty()) put("status", "已同步，该学期暂无考试安排。")
    else if (items.isEmpty()) put("status", "没有可确认尚未开始的考试。")
    putJsonArray("exams") {
        items.forEach { (exam, status) ->
            addJsonObject {
                put("name", exam.name)
                put("date", exam.date)
                put("start", exam.startTime)
                put("end", exam.endTime)
                put("status", status)
                put("campus", exam.campus)
                put("room", exam.room)
                if (exam.teacher.isNotBlank()) put("teacher", exam.teacher)
                if (exam.seatNo.isNotBlank()) put("seat", exam.seatNo)
            }
        }
    }
}

internal fun campusScores(
    records: List<ScoreRecord>, term: String?, includeFreeElectives: Boolean = false, summaryOnly: Boolean = false,
): JsonObject {
    val terms = records.map { it.term }.distinct().filter { TermNaming.parse(it) != null }.sortedDescending()
    val selected = term ?: terms.firstOrNull() ?: return buildJsonObject {
        put("status", "本地暂无有效学期的成绩，请先导入成绩。")
    }
    val rows = records.filter { it.term == selected }
    val summary = ScoreCalculator.summarize(selected, rows, includeFreeElectives) ?: return buildJsonObject {
        if (terms.isEmpty()) put("status", "本地暂无成绩，请先导入成绩。")
        else {
            put("status", "该学期无成绩记录。")
            putJsonArray("availableTerms") { terms.forEach { add(it) } }
        }
    }
    return buildJsonObject {
        put("term", selected)
        put("count", summary.courseCount)
        put("lockedCount", summary.lockedCount)
        put("totalCredits", summary.credits)
        put("weightedGPA", summary.gpa)
        put("weightedAverage", summary.weightedAverage)
        put("includeFreeElectives", includeFreeElectives)
        if (summaryOnly) return@buildJsonObject
        putJsonArray("scores") {
            rows.forEach { row ->
                addJsonObject {
                    put("name", row.name)
                    put("credit", row.credit)
                    if (row.courseAttr.isNotBlank()) put("courseAttr", row.courseAttr)
                    if (row.category.isNotBlank()) put("category", row.category)
                    if (row.pendingReview) {
                        put("status", "待评教，成绩不可见")
                    } else {
                        put("score", row.scoreStr.ifBlank { row.score?.toString().orEmpty() })
                        put("gradePoint", row.gradePoint)
                    }
                }
            }
        }
    }
}

internal fun campusProgress(groups: List<ScholarGroup>, courses: List<ScholarCourse>): JsonObject {
    val system = ScholarDimension.System.id
    val rows = groups.filter { it.dimension == system }
    if (rows.isEmpty()) return missing()
    val totals = ScholarProgressRules.totals(rows, courses.filter { it.dimension == system })
    return buildJsonObject {
        put("required", totals.required)
        put("earned", totals.earned)
        put("ongoing", totals.ongoing)
        put("remaining", totals.remaining)
        putJsonArray("groups") {
            rows.forEach { row ->
                addJsonObject {
                    put("name", row.name)
                    put("required", row.requiredCredit)
                    put("earned", row.earnedCredit)
                    put("remaining", row.remainingCredit)
                }
            }
        }
    }
}

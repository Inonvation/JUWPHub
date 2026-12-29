package edu.jxslu.schedule.data.repo

import edu.jxslu.schedule.Graph
import edu.jxslu.schedule.data.DefaultData
import edu.jxslu.schedule.data.local.CourseEntity
import edu.jxslu.schedule.data.local.CurriculumCourseEntity
import edu.jxslu.schedule.data.local.DateOverrideEntity
import edu.jxslu.schedule.data.local.HomeworkEntity
import edu.jxslu.schedule.data.local.JuwDatabase
import edu.jxslu.schedule.data.local.NoteEntity
import edu.jxslu.schedule.data.local.ScoreEntity
import edu.jxslu.schedule.data.local.ScholarCourseEntity
import edu.jxslu.schedule.data.local.ScholarGroupEntity
import edu.jxslu.schedule.data.local.SemesterConfigEntity
import edu.jxslu.schedule.data.local.TextbookEntity
import edu.jxslu.schedule.data.local.TimeSlotEntity
import edu.jxslu.schedule.data.local.TimetableEntity
import edu.jxslu.schedule.data.prefs.DisplayPrefs
import edu.jxslu.schedule.data.prefs.DisplayPrefsStore
import edu.jxslu.schedule.data.prefs.ReminderKeyKind
import edu.jxslu.schedule.data.prefs.guessUsage
import edu.jxslu.schedule.data.prefs.guessYouWantEnabled
import edu.jxslu.schedule.data.prefs.setGuessYouWantEnabled
import edu.jxslu.schedule.domain.AiScheduleConfig
import edu.jxslu.schedule.domain.Course
import edu.jxslu.schedule.domain.courseRemarksCarriedOver
import edu.jxslu.schedule.domain.CourseFilter
import edu.jxslu.schedule.domain.CourseKind
import edu.jxslu.schedule.domain.ExamMerge
import edu.jxslu.schedule.domain.ExamMapper.ExamEntry
import edu.jxslu.schedule.domain.GuessUsage
import edu.jxslu.schedule.domain.CourseTweaker
import edu.jxslu.schedule.domain.AppliedEntry
import edu.jxslu.schedule.domain.CurrentTimetableRules
import edu.jxslu.schedule.domain.ScheduleDiff
import edu.jxslu.schedule.domain.TermNaming
import edu.jxslu.schedule.domain.ScheduleUndo
import edu.jxslu.schedule.domain.ScheduleOverride
import edu.jxslu.schedule.domain.ScheduleOverrides
import edu.jxslu.schedule.domain.EbikeUseMode
import edu.jxslu.schedule.domain.QuietWindow
import edu.jxslu.schedule.domain.ScheduleCalculator
import edu.jxslu.schedule.domain.BgScale
import edu.jxslu.schedule.domain.ScheduleBackground
import edu.jxslu.schedule.domain.ScheduleExporter
import edu.jxslu.schedule.domain.ScheduleExporter.CourseEvent
import edu.jxslu.schedule.domain.ScoreRecord
import edu.jxslu.schedule.domain.SemesterConfig
import edu.jxslu.schedule.domain.ShortcutItem
import edu.jxslu.schedule.domain.ShortcutSettings
import edu.jxslu.schedule.domain.StartPage
import edu.jxslu.schedule.domain.ThemeMode
import edu.jxslu.schedule.domain.ThemePalette
import edu.jxslu.schedule.domain.ThemeStyle
import edu.jxslu.schedule.domain.TimeSlot
import edu.jxslu.schedule.domain.Timetable
import edu.jxslu.schedule.domain.Textbook
import edu.jxslu.schedule.domain.TimetablePrefs
import edu.jxslu.schedule.domain.TimeSlotRules
import edu.jxslu.schedule.domain.TweakMode
import edu.jxslu.schedule.domain.TweakPlan
import androidx.room.withTransaction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.SharingStarted
import java.time.LocalDate

/**
 * 课表仓储：课表 / 课程 / 作息 / 学期 / 教材 / 调课 / 导入导出的唯一入口。
 *
 * 备份文件模型与校验在 [ScheduleBackup]（同包）；本类只负责落库与业务编排。
 */
class ScheduleRepository(
    private val db: JuwDatabase,
    private val prefs: DisplayPrefsStore,
    /** 调课检测的基线快照（DESIGN §4.17）：导入/合并成功时推进，检查时与教务比对。 */
    private val baselineStore: ScheduleBaselineStore? = null,
) {

    private val json = CourseJsonFormat

    companion object {
        /** 首装建表的名字（`ensureDefaults`）。 */
        const val DEFAULT_TIMETABLE_NAME = "我的课表"

        /** 新建对话框留空时的兜底名。 */
        const val BLANK_TIMETABLE_NAME = "新课表"

        /**
         * 「用户没给这张表起过名」的两个默认值。学期归档据此把默认名改成学期标签
         * （「大三上」），**只认这两个串**——用户自己起的名字一律不动。
         */
        val DEFAULT_TIMETABLE_NAMES = setOf(DEFAULT_TIMETABLE_NAME, BLANK_TIMETABLE_NAME)
    }

    /** displayPrefs 合并用的全局偏好切片（combine 参数上限的收拢容器）。 */
    private data class GlobalPrefs(
        val theme: ThemeMode,
        val dynamicColor: Boolean,
        val haptics: Boolean,
        val qiekjAutoSignIn: Boolean,
    )

    /** 共享单车相关偏好的收拢切片（DESIGN §3.9；combine 参数上限的同款处理）。 */
    private data class EbikePrefs(
        val autoSave: Boolean,
        val recentIds: List<String>,
        /** 使用方式（§3.9 / §4.32）：小程序方式 / 账号登录，能力的唯一判据。 */
        val useMode: EbikeUseMode,
    )

    /** 页面外壳类偏好的收拢切片：底栏形态（§4.22）、启动页（§3.3）与苹果风玻璃外观。 */
    private data class ShellPrefs(
        val floatingNavBar: Boolean,
        val startPage: StartPage,
        val liquidGlassEnabled: Boolean,
        val reduceTransparency: Boolean,
        val legacyGlassNoticeShown: Boolean,
    )

    /** 杂项单值的收拢切片：校园卡开关 + 字体缩放锁定 + 百宝箱 + VPN 检测开关（combine 上限同款处理）。 */
    private data class MiscPrefs(
        val campusCard: Boolean,
        val fontScaleLocked: Boolean,
        val toolboxEnabled: Boolean,
        val vpnGuardEnabled: Boolean,
    )

    // ------------------------------------------------------------------
    // 课表清单与当前课表
    // ------------------------------------------------------------------

    val timetables: Flow<List<Timetable>> =
        db.timetableDao().observeAll().map { list -> list.map { it.toDomain() } }

    /**
     * 当前课表的**已解析** id：存储值失效（被删/未设置）时回退到第一张。
     * 直接暴露解析后的值，调用方不用各自处理「指向已删除课表」的脏状态。
     */
    val currentTimetableId: Flow<Long> = combine(
        db.timetableDao().observeAll(),
        prefs.currentTimetableId,
    ) { list, stored ->
        val id = stored ?: 1L
        if (list.any { it.id == id }) id else list.firstOrNull()?.id ?: 1L
    }.distinctUntilChanged()

    // ------------------------------------------------------------------
    // 当前课表的数据流（换课表即换内容）
    // ------------------------------------------------------------------

    @OptIn(ExperimentalCoroutinesApi::class)
    val courses: Flow<List<Course>> = currentTimetableId.flatMapLatest { id ->
        db.courseDao().observeForTimetable(id).map { list -> list.map { it.toDomain() } }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val timeSlots: Flow<List<TimeSlot>> = currentTimetableId.flatMapLatest { id ->
        db.timeSlotDao().observeForTimetable(id).map { list -> list.map { it.toDomain() } }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val semester: Flow<SemesterConfig?> = currentTimetableId.flatMapLatest { id ->
        db.semesterConfigDao().observeForTimetable(id).map { it?.toDomain() }
    }

    /**
     * 显示偏好 = 全局项（主题、动态取色、触感、开水双击）+ 全局视图偏好（DESIGN §4.9）。
     * 2026-09-19 起全部字段全局，不再依赖当前课表——换课表不换观感。
     * 对 UI 仍暴露合并后的 [DisplayPrefs]，调用点签名与分层时期一致。
     */
    private val baseDisplayPrefs: Flow<DisplayPrefs> = combine(
        // 全局项先合成一层：combine 的类型安全重载最多 5 参，全局项已满员
        combine(
            prefs.themeMode,
            prefs.dynamicColor,
            prefs.hapticsEnabled,
            prefs.qiekjAutoSignIn,
        ) { theme, dynamicColor, haptics, qiekjAutoSignIn ->
            GlobalPrefs(theme, dynamicColor, haptics, qiekjAutoSignIn)
        },
        // 共享单车切片（DESIGN §3.9）：三个流合成一层，再并入最外层 combine
        combine(
            prefs.ebikeAutoSave,
            prefs.ebikeRecentIds,
            prefs.ebikeUseMode,
            ::EbikePrefs,
        ),
        // 校园卡开关 + 字体缩放锁定 + 百宝箱开关：单值并一槽（外层 combine 五参已满）
        combine(
            prefs.campusCardEnabled,
            prefs.fontScaleLocked,
            prefs.toolboxEnabled,
            prefs.vpnGuardEnabled,
            ::MiscPrefs,
        ),
        prefs.viewPrefs,
        // 外壳类偏好（DESIGN §3.3 今日页抽屉 / §4.22 悬浮导航栏 / §3.13 生活页）：
        // 最外层 combine 的第 5 个参数
        combine(
            prefs.floatingNavBar,
            prefs.startPage,
            prefs.liquidGlassEnabled,
            prefs.reduceTransparency,
            prefs.legacyGlassNoticeShown,
            ::ShellPrefs,
        ),
    ) { global, ebike, misc, p, shell ->
        // 夹取沿用旧 DataStore 读路径的防线：旧数据/手改数据超出收紧后的滑块范围会让 Slider 抛异常
        DisplayPrefs(
            themeMode = global.theme,
            dynamicColor = global.dynamicColor,
            hapticsEnabled = global.haptics,
            fontScaleLocked = misc.fontScaleLocked,
            qiekjAutoSignIn = global.qiekjAutoSignIn,
            ebikeAutoSave = ebike.autoSave,
            ebikeRecentIds = ebike.recentIds,
            ebikeUseMode = ebike.useMode,
            campusCardEnabled = misc.campusCard,
            toolboxEnabled = misc.toolboxEnabled,
            vpnGuardEnabled = misc.vpnGuardEnabled,
            floatingNavBar = shell.floatingNavBar,
            startPage = shell.startPage,
            liquidGlassEnabled = shell.liquidGlassEnabled,
            reduceTransparency = shell.reduceTransparency,
            legacyGlassNoticeShown = shell.legacyGlassNoticeShown,
            // 遗留单开关也一并透出，与实际存储保持一致，免得读了它的人拿到陈旧值。
            // **这个字段不能删**：它是导出格式（`TimetablePrefs`）的一部分，拾光侧可能读它；
            // 删了镜像会让「用户关掉周末」在导出文件里永远写成 true（2026-11-06 复核）。
            showWeekend = p.showSaturday && p.showSunday,
            showSaturday = p.showSaturday,
            showSunday = p.showSunday,
            showNonCurrentWeek = p.showNonCurrentWeek,
            courseFilter = p.courseFilter,
            gridFontDp = p.gridFontDp,
            gridRoomDp = p.gridRoomDp,
            gridTeacherDp = p.gridTeacherDp,
            gridRailDp = p.gridRailDp,
            gridDateDp = p.gridDateDp,
            rowHeightScale = p.rowHeightScale.coerceIn(0.5f, 1.5f),
            railWidthDp = p.railWidthDp.coerceIn(
                TimetablePrefs.MinRailWidthDp,
                TimetablePrefs.MaxRailWidthDp,
            ),
            dayHeaderHeightDp = p.dayHeaderHeightDp.coerceIn(
                TimetablePrefs.MinDayHeaderHeightDp,
                TimetablePrefs.MaxDayHeaderHeightDp,
            ),
            cellRadiusDp = p.cellRadiusDp.coerceIn(0f, 12f),
            cellOpacity = p.cellOpacity.coerceIn(0.5f, 1f),
            cellCenterH = p.cellCenterH,
            cellCenterV = p.cellCenterV,
            showTeacher = p.showTeacher,
            showNowLine = p.showNowLine,
            showCellBorder = p.showCellBorder,
            showGridLines = p.showGridLines,
            showAtSign = p.showAtSign,
            tapBlankToAdd = p.tapBlankToAdd,
            bgImageName = p.bgImageName?.takeIf { ScheduleBackground.isValidFileName(it) },
            bgImageOpacity = p.bgImageOpacity.coerceIn(
                TimetablePrefs.MinBgImageOpacity,
                1f,
            ),
            bgImageDim = p.bgImageDim.coerceIn(0f, TimetablePrefs.MaxBgImageDim),
            bgImageBlur = p.bgImageBlur.coerceIn(0f, 1f),
            bgImageScale = p.bgImageScale,
        )
        // 去重：combine 每次发射都 new 一个 DisplayPrefs，值实际没变（如写库后回读同值）
        // 时下游两个 VM 不必整体重算
    }.distinctUntilChanged()

    /**
     * 内置主题配色与主题风格并入基础偏好（DESIGN §3.3）：外层 combine 五参已满员，
     * 单独并一层，copy 改动只在值真的变了时透传（data class equals 去重）。
     *
     * **共享热流**（shareIn）：上游是 17 条 DataStore 订阅合成的冷流，此前每个收集者
     * （rememberAppHaptics 全应用 60+ 个调用点）都各自重建并订阅整条链；收成共享后
     * 上游只有一份。`replay = 1` 让后到的订阅者立即拿到最近值；首个订阅者仍等
     * DataStore 首发射，与冷流语义一致（首帧由各调用点的 initialValue 兜底）。
     * `WhileSubscribed(5s)`：无人收集 5 秒后释放上游，不常驻。
     */
    val displayPrefs: Flow<DisplayPrefs> = combine(
        baseDisplayPrefs,
        prefs.themePalette,
        prefs.themeStyle,
    ) { base, palette, style -> base.copy(themePalette = palette, themeStyle = style) }
        .distinctUntilChanged()
        .shareIn(scope = Graph.appScope, started = SharingStarted.WhileSubscribed(5_000), replay = 1)

    /**
     * 触感开关的轻流：[edu.jxslu.schedule.ui.common.rememberAppHaptics] 的 60+ 调用点
     * 只关心这一个布尔，不该为它拖整份 [DisplayPrefs]（收共享热流后再收一层轻流，
     * 其他偏好变化完全不经过触感收集器）。
     */
    val hapticsEnabled: Flow<Boolean> = prefs.hapticsEnabled

    /**
     * 壳层切片（[edu.jxslu.schedule.MainActivity] 的 JuwApp）：课表背景图五参数，
     * 是壳层唯一消费的字段。壳收切片而不是整份 [DisplayPrefs]——
     * NavHost 挂在壳里，此前拖一根字号滑杆都会重组整个壳。
     */
    val appShellPrefs: Flow<AppShellPrefs> = displayPrefs.map { p ->
        AppShellPrefs(
            themeStyle = p.themeStyle,
            bgImageName = p.bgImageName,
            bgImageOpacity = p.bgImageOpacity,
            bgImageDim = p.bgImageDim,
            bgImageBlur = p.bgImageBlur,
            bgImageScale = p.bgImageScale,
        )
    }.distinctUntilChanged()

    /**
     * 今日页快捷方式（DESIGN §3.8/§4.16）。全局 DataStore 项，与当前课表无关，直接透传 store。
     */
    val shortcutSettings: Flow<ShortcutSettings> = prefs.shortcutSettings

    /**
     * 今日页顶栏天气提示开关（DESIGN §3.29）。**默认关**，单独一条流——
     * `baseDisplayPrefs` 的 combine 已满员（AGENTS.md 口径），不进合并模型；
     * 消费方是功能页与今日页 ViewModel，各自 collect 即可。
     */
    val weatherEnabled: Flow<Boolean> = prefs.weatherEnabled

    /**
     * 今日页「猜你想用」开关（DESIGN §4.51）。**默认开**，单独一条流——
     * `baseDisplayPrefs` 的 combine 已满员，不进合并模型；今日页 ViewModel 与设置页各取所需。
     */
    val guessYouWantEnabled: Flow<Boolean> = prefs.guessYouWantEnabled

    /**
     * 「猜你想用」的订单事件（近 60 天，最多 400 条）。只由五个业务成功点写入，
     * 今日页 ViewModel 只读它算权重；空表 = 还没下过单，时段表照常工作。
     */
    val guessUsage: Flow<List<GuessUsage>> = prefs.guessUsage

    // ------------------------------------------------------------------
    // 偏好写入：视图偏好写全局 DataStore 键，主题等全局项同层
    // ------------------------------------------------------------------

    /** 今日页「猜你想用」开关（DESIGN §4.51）。关 → 开时由 store 清空习惯数据。 */
    suspend fun setGuessYouWantEnabled(value: Boolean) = prefs.setGuessYouWantEnabled(value)

    // 快捷方式（DESIGN §4.16）：开关与条目列表统一走 store 的 updateShortcuts
    suspend fun setShortcutsEnabled(value: Boolean) = prefs.setShortcutsEnabled(value)

    /** 今日页顶栏天气提示开关（DESIGN §3.29）。 */
    suspend fun setWeatherEnabled(value: Boolean) = prefs.setWeatherEnabled(value)

    /** VPN / 代理前置检测开关（DESIGN §4.52）。默认开；关闭即时放行，重新打开即时复检。 */
    suspend fun setVpnGuardEnabled(value: Boolean) = prefs.setVpnGuardEnabled(value)

    /** 今日页校园卡付款码卡开关（DESIGN §3.10）。凭证的写/清走 YktCredentialStore，不在这里。 */
    suspend fun setCampusCardEnabled(value: Boolean) = prefs.setCampusCardEnabled(value)

    /** 今日页底部抽屉展开态（DESIGN §3.3）。 */
    suspend fun updateShortcuts(transform: (List<ShortcutItem>) -> List<ShortcutItem>) =
        prefs.updateShortcuts(transform)

    /** 视图偏好统一写全局键（2026-09-19 起不再按课表分，DESIGN §4.9）。 */
    private suspend fun updateViewPrefs(transform: (TimetablePrefs) -> TimetablePrefs) =
        prefs.updateViewPrefs(transform)

    suspend fun setShowSaturday(value: Boolean) =
        updateViewPrefs { it.copy(showSaturday = value, showWeekend = value && it.showSunday) }

    suspend fun setShowSunday(value: Boolean) =
        updateViewPrefs { it.copy(showSunday = value, showWeekend = it.showSaturday && value) }


    suspend fun setShowAtSign(value: Boolean) = updateViewPrefs { it.copy(showAtSign = value) }

    suspend fun setTapBlankToAdd(value: Boolean) = updateViewPrefs { it.copy(tapBlankToAdd = value) }

    suspend fun setShowNonCurrentWeek(value: Boolean) = updateViewPrefs { it.copy(showNonCurrentWeek = value) }

    suspend fun setCourseFilter(value: CourseFilter) =
        updateViewPrefs { it.copy(courseFilter = value) }

    /** null = 清掉覆盖，回到跟随（口径同 gridFontDp）。 */
    suspend fun setGridFontDp(value: Float?) = updateViewPrefs { it.copy(gridFontDp = value) }

    suspend fun setGridRoomDp(value: Float?) = updateViewPrefs { it.copy(gridRoomDp = value) }

    suspend fun setGridTeacherDp(value: Float?) = updateViewPrefs { it.copy(gridTeacherDp = value) }

    /** 时间轴字号；null = 跟随（同课名口径，独立于课名）。 */
    suspend fun setGridRailDp(value: Float?) = updateViewPrefs { it.copy(gridRailDp = value) }

    /** 月份 / 日期表头字号；null = 跟随（同上）。 */
    suspend fun setGridDateDp(value: Float?) = updateViewPrefs { it.copy(gridDateDp = value) }

    suspend fun setRowHeightScale(value: Float) = updateViewPrefs { it.copy(rowHeightScale = value) }

    /** 左侧时间轴栏宽（dp）；写入前夹进滑块范围，防脏数据撑爆布局。 */
    suspend fun setRailWidthDp(value: Float) = updateViewPrefs {
        it.copy(railWidthDp = value.coerceIn(TimetablePrefs.MinRailWidthDp, TimetablePrefs.MaxRailWidthDp))
    }

    /** 顶部表头高度（dp）；写入前夹进滑块范围。 */
    suspend fun setDayHeaderHeightDp(value: Float) = updateViewPrefs {
        it.copy(
            dayHeaderHeightDp = value.coerceIn(
                TimetablePrefs.MinDayHeaderHeightDp,
                TimetablePrefs.MaxDayHeaderHeightDp,
            ),
        )
    }

    suspend fun setCellRadiusDp(value: Float) = updateViewPrefs { it.copy(cellRadiusDp = value) }

    suspend fun setCellOpacity(value: Float) = updateViewPrefs { it.copy(cellOpacity = value) }

    suspend fun setCellCenterH(value: Boolean) = updateViewPrefs { it.copy(cellCenterH = value) }

    suspend fun setCellCenterV(value: Boolean) = updateViewPrefs { it.copy(cellCenterV = value) }

    suspend fun setShowTeacher(value: Boolean) = updateViewPrefs { it.copy(showTeacher = value) }

    suspend fun setShowNowLine(value: Boolean) = updateViewPrefs { it.copy(showNowLine = value) }

    suspend fun setShowCellBorder(value: Boolean) = updateViewPrefs { it.copy(showCellBorder = value) }

    suspend fun setShowGridLines(value: Boolean) = updateViewPrefs { it.copy(showGridLines = value) }

    // ---- 课表页背景图（DESIGN §4.21）：文件名之外的三个数值写入前夹取，防脏数据撑爆绘制 ---

    /**
     * 设置背景图文件名；同时把三个数值参数重置回默认（不透明度 1、无遮罩、无模糊）。
     *
     * 根因：换一张图后旧图的参数不该沿用——上一条是「压暗 80% 的深色图」，
     * 换成亮色图后整页糊成一片，用户还得自己一项项调回去。每次选图从干净状态起步。
     */
    suspend fun setBackgroundImage(fileName: String?) = updateViewPrefs {
        if (fileName == null) {
            it.copy(bgImageName = null)
        } else {
            it.copy(
                bgImageName = fileName,
                bgImageOpacity = 1f,
                bgImageDim = 0f,
                bgImageBlur = 0f,
            )
        }
    }

    suspend fun setBgImageOpacity(value: Float) = updateViewPrefs {
        it.copy(bgImageOpacity = value.coerceIn(TimetablePrefs.MinBgImageOpacity, 1f))
    }

    suspend fun setBgImageDim(value: Float) = updateViewPrefs {
        it.copy(bgImageDim = value.coerceIn(0f, TimetablePrefs.MaxBgImageDim))
    }

    suspend fun setBgImageBlur(value: Float) = updateViewPrefs {
        it.copy(bgImageBlur = value.coerceIn(0f, 1f))
    }

    suspend fun setBgImageScale(value: BgScale) = updateViewPrefs { it.copy(bgImageScale = value) }

    suspend fun setThemeMode(value: ThemeMode) = prefs.setThemeMode(value)

    /** 动态取色开关（全局，默认开）。 */
    suspend fun setDynamicColor(value: Boolean) = prefs.setDynamicColor(value)

    /** 内置主题配色（DESIGN §3.3）。动态取色开着时被 UI 置灰提示、实际不生效。 */
    suspend fun setThemePalette(value: ThemePalette) = prefs.setThemePalette(value)

    /** 主题风格（2026-12-17）：默认原 Material3；苹果风由 JuwRoot 全局启用，即时生效。 */
    suspend fun setThemeStyle(value: ThemeStyle) = prefs.setThemeStyle(value)

    /** 苹果风液态玻璃总开关（仅 Apple 风格生效）。 */
    suspend fun setLiquidGlassEnabled(value: Boolean) = prefs.setLiquidGlassEnabled(value)

    /** 降低透明度（Android 12/12L 上运行时强制开启，不响应开关）。 */
    suspend fun setReduceTransparency(value: Boolean) = prefs.setReduceTransparency(value)

    /** 标记 Android 12/12L 外观兼容提示已弹过（只弹一次）。 */
    suspend fun setLegacyGlassNoticeShown() = prefs.setLegacyGlassNoticeShown()

    /** 悬浮导航栏（DESIGN §4.22）：底栏半透明磨砂，课表背景图透到屏幕底部。默认关。 */
    suspend fun setFloatingNavBar(value: Boolean) = prefs.setFloatingNavBar(value)

    /** 启动页（DESIGN §3.3）。重启应用后生效（读口径见 MainActivity 的启动期冻结）。 */
    suspend fun setStartPage(value: StartPage) = prefs.setStartPage(value)

    /** 触感反馈开关（全局）。 */
    suspend fun setHapticsEnabled(value: Boolean) = prefs.setHapticsEnabled(value)

    /** 字体缩放锁定（「固定字体大小」，默认开）。即时生效，无重启要求。 */
    suspend fun setFontScaleLocked(value: Boolean) = prefs.setFontScaleLocked(value)

    /** 胖乖「打开软件自动签到」（全局，默认关）。 */
    suspend fun setQiekjAutoSignIn(value: Boolean) = prefs.setQiekjAutoSignIn(value)

    /** 日历同步提前提醒分钟数（全局，0 = 不提醒），供设置页与同步动作共用（DESIGN §4.12）。 */
    val calendarReminderMinutes: Flow<Int> = prefs.calendarReminderMinutes

    suspend fun setCalendarReminderMinutes(value: Int) = prefs.setCalendarReminderMinutes(value)

    // ---- 上课提醒（全局，DESIGN §3.7；调度在 ui/reminder，数据口径在这里） ----

    val reminderEnabled: Flow<Boolean> = prefs.reminderEnabled

    val reminderLeadMinutes: Flow<Int> = prefs.reminderLeadMinutes

    /**
     * 通知强提醒（2026-10-06，通用设置；语义见 `DisplayPrefsStore.strongReminderVibration`）：
     * 上课 / 作业截止 / 免费时长三类提醒发出即直接震动。**单独一条流，不进
     * `baseDisplayPrefs` 合并模型**（combine 已满员）——消费方是提醒链（receiver/
     * worker 里的 suspend 读）与通用设置页，各自 `first()` / collect 即可。
     */
    val strongReminderVibration: Flow<Boolean> = prefs.strongReminderVibration

    // ---- 免扰时段（quiet hours，DESIGN §3.7）：两条独立单流（combine 已满员）。
    // 消费方是提醒链（Gate 拦截判定）与免扰设置页，各自 first() / collect 即可。

    /** 免扰总开关，默认开。关 = 通知回到立即发送，时段配置保留。 */
    val quietHoursEnabled: Flow<Boolean> = prefs.quietHoursEnabled

    /** 免扰时段全表（含停用窗口），缺键 / 坏 JSON 回预置两时段。 */
    val quietHoursWindows: Flow<List<QuietWindow>> = prefs.quietHoursWindows

    suspend fun setReminderEnabled(value: Boolean) = prefs.setReminderEnabled(value)

    suspend fun setStrongReminderVibration(value: Boolean) =
        prefs.setStrongReminderVibration(value)

    suspend fun setQuietHoursEnabled(value: Boolean) = prefs.setQuietHoursEnabled(value)

    suspend fun setQuietHoursWindows(windows: List<QuietWindow>) =
        prefs.setQuietHoursWindows(windows)

    // ---- 自动检查更新（DESIGN §3.3）：开关。
    // 独立单流（combine 已满员，口径同上）。消费方 = UpdateCenter 与关于页开关。

    /** 自动检查更新开关，默认开。关 = 自动检查零网络空跑。 */
    val autoUpdateCheckEnabled: Flow<Boolean> = prefs.autoUpdateCheckEnabled

    suspend fun setAutoUpdateCheckEnabled(value: Boolean) =
        prefs.setAutoUpdateCheckEnabled(value)

    // ---- AI 调课（DESIGN §4.39，2026-10-06）----
    // 四条偏好各自单独成流，不进 baseDisplayPrefs（combine 已满员）。
    // API Key 不在 Repository 暴露：它走 AiCredentialStore，只由 AI 页面/配置页直接读。

    /** 服务地址（默认 DeepSeek 兼容端点；空串 = 用户清空待重填）。 */
    val aiBaseUrl: Flow<String> = prefs.aiBaseUrl

    /** 模型名（默认 [AiScheduleConfig.DEFAULT_MODEL]，旧预填名在 prefs 读取处已归一）。 */
    val aiModel: Flow<String> = prefs.aiModel

    /** 教师名脱敏开关，默认开。 */
    val aiMaskTeacher: Flow<Boolean> = prefs.aiMaskTeacher

    /** 首次隐私确认是否已完成。 */
    val aiPrivacyAcknowledged: Flow<Boolean> = prefs.aiPrivacyAcknowledged

    suspend fun setAiBaseUrl(value: String) = prefs.setAiBaseUrl(value)

    suspend fun setAiModel(value: String) = prefs.setAiModel(value)

    suspend fun setAiMaskTeacher(value: Boolean) = prefs.setAiMaskTeacher(value)

    suspend fun setAiPrivacyAcknowledged(value: Boolean) = prefs.setAiPrivacyAcknowledged(value)

    /** 思考档位（none / low / high / max，§4.39）。 */
    val aiThinkingEffort: Flow<String> = prefs.aiThinkingEffort

    /** 是否在页面上显示思考过程（§4.39）。 */
    val aiShowReasoning: Flow<Boolean> = prefs.aiShowReasoning

    suspend fun setAiThinkingEffort(value: String) = prefs.setAiThinkingEffort(value)

    suspend fun setAiShowReasoning(value: Boolean) = prefs.setAiShowReasoning(value)

    /** 该模型是否支持图片识别（§4.39），默认关。见 `DisplayPrefsStore.aiSupportsImage`。 */
    val aiSupportsImage: Flow<Boolean> = prefs.aiSupportsImage

    suspend fun setAiSupportsImage(value: Boolean) = prefs.setAiSupportsImage(value)

    suspend fun setReminderLeadMinutes(value: Int) = prefs.setReminderLeadMinutes(value)

    suspend fun reminderLastKey(kind: ReminderKeyKind): String? = prefs.reminderLastKey(kind)

    suspend fun setReminderLastKey(kind: ReminderKeyKind, key: String) =
        prefs.setReminderLastKey(kind, key)

    // ---- 作业截止提醒（全局，DESIGN §3.11；与上课提醒共用闹钟与核对 Worker） ----

    val homeworkReminderEnabled: Flow<Boolean> = prefs.homeworkReminderEnabled

    suspend fun setHomeworkReminderEnabled(value: Boolean) = prefs.setHomeworkReminderEnabled(value)

    suspend fun homeworkRemindedKeys(): Set<String> = prefs.homeworkRemindedKeys()

    suspend fun addHomeworkRemindedKey(key: String) = prefs.addHomeworkRemindedKey(key)

    // ---- 余额提醒（全局，DESIGN §3.10 / §3.13；调度在 ui/reminder/BalanceAlertReminder） ----

    /** 寝室电费提醒开关（默认关：通知是打扰型能力，用户显式开启）。 */
    val powerAlertEnabled: Flow<Boolean> = prefs.powerAlertEnabled

    /** 寝室电费提醒阈值（元，10–80 步长 5）。 */
    val powerAlertYuan: Flow<Int> = prefs.powerAlertYuan

    /** 一卡通余额提醒开关（默认关）。 */
    val yktAlertEnabled: Flow<Boolean> = prefs.yktAlertEnabled

    /** 一卡通余额提醒阈值（元，10–50 步长 5）。 */
    val yktAlertYuan: Flow<Int> = prefs.yktAlertYuan

    suspend fun setPowerAlertEnabled(value: Boolean) = prefs.setPowerAlertEnabled(value)

    suspend fun setPowerAlertYuan(value: Int) = prefs.setPowerAlertYuan(value)

    suspend fun setYktAlertEnabled(value: Boolean) = prefs.setYktAlertEnabled(value)

    suspend fun setYktAlertYuan(value: Int) = prefs.setYktAlertYuan(value)


    /**
     * 切换当前课表。调用点都是用户动作（课表页切换 / 管理页选中 / 导入后切到目标表），
     * 因此顺手记下自动选表基线：之后冷启动 / 周期同步算出的目标没变时不得把表切回去。
     */
    suspend fun setCurrentTimetable(id: Long) {
        prefs.setCurrentTimetable(id)
        val autoId = autoPickedTimetableId()
        prefs.setScheduleAutoPickBaseline(autoId?.takeIf { it != id })
    }

    /** null = 清掉默认配置源，回退内置默认。 */
    suspend fun setDefaultConfigSource(id: Long?) = prefs.setDefaultConfigSource(id)

    suspend fun defaultConfigSourceId(): Long? = prefs.defaultConfigSourceId.first()

    // ------------------------------------------------------------------
    // 课表管理
    // ------------------------------------------------------------------

    /**
     * 新建课表。配置（学期/作息/作息自定义标记）按用户拍板用**引用型**默认：
     * 实时拷贝 [copyFromId]（缺省取全局默认配置源，再缺省用内置默认）当时的值。
     * 显示偏好 2026-09-19 起全局，不再随配置拷贝。
     */
    suspend fun createTimetable(name: String, copyFromId: Long? = null): Long {
        val sourceId = copyFromId ?: prefs.defaultConfigSourceId.first()
        val source = sourceId?.let { db.timetableDao().getById(it) }
        val sortOrder = (db.timetableDao().getAll().maxOfOrNull { it.sortOrder } ?: 0) + 1
        return createTimetableInternal(
            name = name.trim().ifEmpty { BLANK_TIMETABLE_NAME },
            source = source,
            sortOrder = sortOrder,
        )
    }

    /** 复制课表：除配置外连同课程一起拷贝。 */
    suspend fun duplicateTimetable(id: Long): Long? {
        val source = db.timetableDao().getById(id) ?: return null
        val courses = getTimetableCourses(id)
        val newId = createTimetableInternal(
            name = "${source.name} 副本",
            source = source,
            sortOrder = (db.timetableDao().getAll().maxOfOrNull { it.sortOrder } ?: 0) + 1,
        )
        db.courseDao().insertAll(
            courses.map { CourseEntity.fromDomain(it).copy(id = 0, timetableId = newId) },
        )
        // 日期覆盖（调休 / 停课）也要跟着复制：漏了它，副本在调休日照常显示课
        val overrides = db.dateOverrideDao().getForTimetable(id)
        if (overrides.isNotEmpty()) {
            db.dateOverrideDao().insertAll(
                overrides.map { it.copy(id = 0, timetableId = newId) },
            )
        }
        return newId
    }

    private suspend fun createTimetableInternal(
        name: String,
        source: TimetableEntity?,
        sortOrder: Int,
    ): Long {
        val id = db.timetableDao().upsert(
            TimetableEntity(
                name = name,
                createdAt = System.currentTimeMillis(),
                sortOrder = sortOrder,
                slotsCustomized = source?.slotsCustomized ?: false,
                // prefs_json 列已退役（显示偏好全局化）：只写内置默认占位，读写都走 DataStore
                prefsJson = TimetablePrefs().encode(),
            ),
        )
        if (source != null) {
            // 引用型拷贝：拿源课表「当时」的学期与作息快照
            db.semesterConfigDao().getForTimetable(source.id)?.let {
                db.semesterConfigDao().upsert(it.copy(timetableId = id))
            }
            db.timeSlotDao().upsertAll(
                db.timeSlotDao().getForTimetable(source.id).map { it.copy(timetableId = id) },
            )
        } else {
            db.semesterConfigDao().upsert(
                SemesterConfigEntity.fromDomain(id, DefaultData.defaultSemester),
            )
            writeDefaultTimeSlots(id)
        }
        return id
    }

    suspend fun renameTimetable(id: Long, name: String) {
        val entity = db.timetableDao().getById(id) ?: return
        db.timetableDao().upsert(entity.copy(name = name.trim().ifEmpty { entity.name }))
    }

    /**
     * 删除课表。返回 false 表示拒绝执行：至少要保留一张课表。
     * 删除当前课表时自动切到剩下第一张；删除默认配置源时清回内置默认。
     *
     * 带学期号的课表被删时记一笔「用户主动放弃的学期」（[DisplayPrefsStore.scheduleDismissedTerms]）：
     * 自动归档 / 新学期探测据此不再把它重建回来，否则用户删掉、下个周期又自动出现。
     * 手动「导入全部学期」会清掉标记并重建（见 `ScheduleTermImport`）。
     */
    suspend fun deleteTimetable(id: Long): Boolean {
        if (db.timetableDao().count() <= 1) return false
        db.timetableDao().getById(id)?.term?.takeIf { it.isNotBlank() }?.let { term ->
            prefs.addScheduleDismissedTerm(term)
        }
        db.courseDao().clearForTimetable(id)
        db.timeSlotDao().clearForTimetable(id)
        db.semesterConfigDao().deleteForTimetable(id)
        // 日期覆盖跟着课表走：课表没了，挂在它上面的调休/停课一起清（§4.40）
        db.dateOverrideDao().deleteForTimetable(id)
        db.timetableDao().delete(id)
        clearScheduleBaseline(id)
        if (prefs.defaultConfigSourceId.first() == id) {
            prefs.setDefaultConfigSource(null)
        }
        if (prefs.currentTimetableId.first() == id) {
            db.timetableDao().getAll().firstOrNull()?.let { prefs.setCurrentTimetable(it.id) }
        }
        return true
    }

    suspend fun timetableCourseCount(id: Long): Int = db.courseDao().countForTimetable(id)

    suspend fun allTimetables(): List<Timetable> = db.timetableDao().getAll().map { it.toDomain() }

    /**
     * 按学期找课表（DESIGN §4.17 归档链的幂等键）。同一学期原则上只有一张；用户复制
     * 课表会造出两张同 term 的，取 id 最小的那张（最早创建），复制品不参与自动链。
     */
    suspend fun timetableByTerm(term: String): Timetable? =
        db.timetableDao().getAll()
            .filter { it.term == term }
            .minByOrNull { it.id }
            ?.toDomain()

    /**
     * term 最大的课表 = 变动检测与新学期探测的基准（见 `ScheduleSync.check`）。
     *
     * 同一学期理论上只有一张；用户「复制课表」会造出第二张同 term 的，此时取 **id 最小**
     * （最早创建）那张——与 [timetableByTerm] 同一口径，否则检测目标与基线归属会在两张
     * 表之间来回跳（每次都按「首跑」重建基线、永远不报差异）。
     */
    suspend fun latestTermTimetable(): Timetable? =
        db.timetableDao().getAll()
            .mapNotNull { entity -> TermNaming.sortKey(entity.term)?.let { it to entity } }
            .maxWithOrNull(
                compareBy<Pair<Int, edu.jxslu.schedule.data.local.TimetableEntity>> { it.first }
                    .thenByDescending { it.second.id },
            )
            ?.second
            ?.toDomain()

    /**
     * 变动检测的目标：term 最大、且是**完整课表**（有理论课）的那张（2026-12-29 修）。
     *
     * 不能直接用 [latestTermTimetable]：下学期「只有实验课」的阶段课表一建出来，它就是 term
     * 最大的那张，检测目标与基线全被它占走，本学期的调课从此检不到（2026-12-29 用户报障）。
     * 排序口径与 [latestTermTimetable] 一致（同 term 取 id 最小的那张）。
     */
    suspend fun latestCompleteTimetable(): Timetable? =
        ScheduleSync.pickCheckTarget(allTimetables().map { it to getTimetableCourses(it.id) })

    suspend fun setTimetableTerm(id: Long, term: String) {
        db.timetableDao().getById(id)?.let { db.timetableDao().upsert(it.copy(term = term)) }
    }

    /**
     * 当前课表按日期自动选定（DESIGN §4.17）：今天落在哪个学期就切到那张表，假期退回
     * [preferredTerm]（教务最近给出的当前学期）对应的表。返回 true = 真的换了表，调用方
     * 据此刷桌面小组件。
     *
     * 触发点只有三个：导入完成 / 冷启动 / 周期检查——**不在页面切换时**，否则用户翻看
     * 历史学期课表会被立刻弹回当前学期。
     *
     * 自动选表不覆盖用户的手动选择（2026-12-24）：[setCurrentTimetable] 是手动入口，会记下
     * 「自动规则此刻的目标」为基线；本轮算出的目标仍是基线就保持现状（冷启动 5 秒后那次也
     * 不例外），只有目标变了（新学期开学 / 教务当前学期变了）才接管。
     */
    suspend fun syncCurrentTimetableToDate(today: LocalDate, preferredTerm: String?): Boolean {
        val candidates = timetableCandidates()
        if (candidates.isEmpty()) return false
        val picked = CurrentTimetableRules.pick(candidates, today, preferredTerm) ?: return false
        val currentId = prefs.currentTimetableId.first()
        val decision = CurrentTimetableRules.decideSync(
            pickedId = picked,
            currentId = currentId,
            autoBaseline = prefs.scheduleAutoPickBaseline(),
            currentTerm = candidates.firstOrNull { it.timetableId == currentId }?.term,
            pickedTerm = candidates.firstOrNull { it.timetableId == picked }?.term,
        )
        // 基线总是跟着自动规则的最新目标走：即便本轮保留用户选择（Keep），
        // 下次目标变化时才能识别出「学期边界到了」并接管。
        prefs.setScheduleAutoPickBaseline(decision.baseline)
        if (decision.action == CurrentTimetableRules.SyncAction.Keep) return false
        if (currentId == picked) return false
        prefs.setCurrentTimetable(picked)
        return true
    }

    /** 当前所有课表的自动选表候选（只认带学期号且配置了开学日的）。 */
    private suspend fun timetableCandidates(): List<CurrentTimetableRules.Candidate> =
        db.timetableDao().getAll().map { entity ->
            val config = db.semesterConfigDao().getForTimetable(entity.id)
            CurrentTimetableRules.Candidate(
                timetableId = entity.id,
                term = entity.term,
                startDate = config?.startDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                totalWeeks = config?.totalWeeks ?: 0,
            )
        }

    /** 用户此刻若没手动选表，自动规则会选哪张（用于记录手动选表后的覆盖基线）。 */
    private suspend fun autoPickedTimetableId(): Long? {
        val candidates = timetableCandidates()
        if (candidates.isEmpty()) return null
        return CurrentTimetableRules.pick(candidates, LocalDate.now(), prefs.scheduleJwCurrentTerm())
    }

    // ------------------------------------------------------------------
    // 启动初始化与迁移
    // ------------------------------------------------------------------

    /**
     * 进程内「默认值已就位」标记（2026-12-12，性能 R2）。
     *
     * 此前 `JuwApplication.onCreate` 与 `TodayViewModel.init` **各调一次**，两处都没有互斥：
     * 冷启动时同一份活干两遍（每张课表一次全表扫 + 一次撞色重排），首启还可能并发走到
     * `count() == 0 → createTimetable`，各建一张默认课表。
     *
     * 现在第一次调用干活，第二次（以及并发进来的）等锁后直接返回——语义不变，
     * 两个调用点仍然「返回即代表默认值已就位」（今日页的 `ready` 门闸依赖这一点，
     * 所以不能改成「后台跑、不等」）。
     */
    @Volatile
    private var defaultsEnsured = false
    private val ensureDefaultsMutex = Mutex()

    suspend fun ensureDefaults() {
        if (defaultsEnsured) return
        ensureDefaultsMutex.withLock {
            if (defaultsEnsured) return
            // 课表兜底：全新安装建第一张；升级安装已由 MIGRATION_2_3 插入 id=1
            if (db.timetableDao().count() == 0) {
                createTimetableInternal(name = DEFAULT_TIMETABLE_NAME, source = null, sortOrder = 0)
            }
            globalizeViewPrefs()
            migrateTimeSlotSchema()
            rebalanceCourseColorsIfColliding()
            defaultsEnsured = true
        }
    }

    /**
     * 显示偏好全局化一次性迁移（DESIGN §4.9，2026-09-19）：把显示偏好搬进 DataStore
     * `view_prefs_json`，此后所有课表共用一份。
     *
     * 数据源优先级：
     * - v2 直升用户：旧全局键还在（`prefs_migrated` 未落）→ 以 `legacyViewPrefs()` 为准
     *   （此时课表行的 prefs_json 是 MIGRATION_2_3 写的内置默认，不能代表用户设置）；
     * - v3 时期用户：旧全局键已清（`legacyViewPrefs()` 返回 null）→ 取**当前课表行**的
     *   `prefs_json`（保留用户正在使用的观感）；
     * - 全新安装：两者皆默认值，写入等价默认。
     *
     * 幂等靠 `view_prefs_globalized` 标记；旧「改过作息」标记仍映射到课表 1（作息仍课表级）。
     */
    private suspend fun globalizeViewPrefs() {
        if (prefs.viewPrefsGlobalized()) return
        val source = prefs.legacyViewPrefs()
            ?: currentTimetableId.first()
                .let { db.timetableDao().getById(it) }
                ?.let { TimetablePrefs.decode(it.prefsJson) }
            ?: TimetablePrefs()
        prefs.setInitialViewPrefs(source)
        if (prefs.legacySlotCustomized()) {
            db.timetableDao().getById(1)?.let {
                db.timetableDao().upsert(it.copy(slotsCustomized = true))
            }
        }
        prefs.setPrefsMigrated(true)
        prefs.setViewPrefsGlobalized()
    }

    /**
     * 根因：老版本的节次表是 5 条「大节」（08:00/10:00/…），而课程存的是小节号 1–11，
     * 语义不一致会让第 7 行以后的课落到网格外。这里按版本号做一次性覆盖。
     * 用 DataStore 记版本而不是改 Room 版本号：节次表结构没变，只是数据语义变了。
     *
     * v3 起作息表按课表各一份：迁移对**未自定义**的每张课表逐张覆盖；
     * 旧全局 slotCustomized 标记已在 globalizeViewPrefs 映射到课表 1。
     */
    private suspend fun migrateTimeSlotSchema() {
        if (prefs.slotSchemaVersion() >= DefaultData.SLOT_SCHEMA_VERSION) return
        db.timetableDao().getAll()
            .filter { !it.slotsCustomized }
            .forEach { writeDefaultTimeSlots(it.id) }
        prefs.setSlotSchemaVersion(DefaultData.SLOT_SCHEMA_VERSION)
    }

    private suspend fun writeDefaultTimeSlots(timetableId: Long) {
        db.timeSlotDao().upsertAll(
            DefaultData.defaultTimeSlots.map {
                TimeSlotEntity(timetableId, it.number, it.startTime, it.endTime)
            },
        )
    }

    /**
     * 既有课程撞色自愈（按课表逐张做：配色以课表为 scope，跨课表的名次互不相干）。
     *
     * 根因：调色板 12→16 之前入库的课按 12 取模分配，不同课名超过 12 个时必然回绕撞色。
     * 色值存在数据库里，扩色板救不了旧数据，所以在启动时检测一次：
     * 若按「课名排序名次」重排能减少撞色才整体重排；确定性映射保证幂等。
     */
    private suspend fun rebalanceCourseColorsIfColliding() {
        db.timetableDao().getAll().forEach { t ->
            val courses = getTimetableCourses(t.id)
            if (courses.isEmpty()) return@forEach

            fun collisionCount(mapping: Map<String, Int>): Int =
                mapping.values.groupingBy { it }.eachCount().count { it.value > 1 }

            val current = courses.groupBy { it.name }
                .mapValues { (_, group) -> group.first().colorIndex }
            val target = ScheduleCalculator.colorIndexesBySortedName(current.keys)

            if (collisionCount(target) >= collisionCount(current)) return@forEach

            courses
                .filter { it.colorIndex != target[it.name] }
                .forEach {
                    db.courseDao().upsert(
                        CourseEntity.fromDomain(it.copy(colorIndex = target[it.name] ?: it.colorIndex))
                            .copy(timetableId = t.id),
                    )
                }
        }
    }

    // ------------------------------------------------------------------
    // 课程 CRUD（scope = 当前课表）
    // ------------------------------------------------------------------

    private suspend fun getTimetableCourses(timetableId: Long): List<Course> =
        db.courseDao().getForTimetable(timetableId).map { it.toDomain() }

    private suspend fun usedColorIndexes(timetableId: Long): List<Int> =
        db.courseDao().getForTimetable(timetableId).map { it.colorIndex }

    suspend fun upsertCourse(course: Course): Long {
        val timetableId = currentTimetableId.first()
        // 只有新增的课才重新配色；已有课程保留原色，避免改一门课把整屏颜色打乱
        val target = if (course.id > 0 || course.colorIndex != 0) {
            course
        } else {
            course.copy(colorIndex = ScheduleCalculator.nextColorIndex(usedColorIndexes(timetableId)))
        }
        return db.courseDao().upsert(CourseEntity.fromDomain(target).copy(timetableId = timetableId))
    }

    suspend fun deleteCourse(course: Course) {
        db.courseDao().delete(CourseEntity.fromDomain(course))
    }

    suspend fun clearCourses() {
        val ttId = currentTimetableId.first()
        db.courseDao().clearForTimetable(ttId)
        // 课都没了，挂在日期上的调休/停课也没有意义（§4.40）
        db.dateOverrideDao().deleteForTimetable(ttId)
        // 用户主动清空 = 与教务的一致状态也被清掉：基线一并清，检查链下次按首跑重建
        clearScheduleBaseline(ttId)
    }

    suspend fun replaceAllCourses(courses: List<Course>, timetableId: Long? = null) {
        val ttId = timetableId ?: currentTimetableId.first()
        // 覆盖导入会清表重建：先把旧行的备注按 mergeKey 搬回新行，
        // 否则用户写过的课程备注会在一次"覆盖导入"后凭空消失（DESIGN §4.3「备注的存活口径」）
        val existing = getTimetableCourses(ttId)
        val withRemarks = courseRemarksCarriedOver(existing, courses)
        // clear + insert 必须同事务：中途失败（磁盘满/进程被杀）不能留下空课表
        db.withTransaction {
            db.courseDao().clearForTimetable(ttId)
            db.courseDao().insertAll(
                withSortedNameColors(withRemarks).map { CourseEntity.fromDomain(it).copy(timetableId = ttId) },
            )
        }
    }

    /**
     * 撤销回滚专用：按**原 id 与原颜色**逐门恢复。不能用 [replaceAllCourses] 兜——
     * 那会重排序取色，撤销后整屏颜色就变了。
     */
    suspend fun restoreCourses(courses: List<Course>, timetableId: Long? = null) {
        val ttId = timetableId ?: currentTimetableId.first()
        db.courseDao().insertAll(
            courses.map { CourseEntity.fromDomain(it).copy(timetableId = ttId) },
        )
    }

    suspend fun mergeCourses(courses: List<Course>, timetableId: Long? = null): Int {
        val ttId = timetableId ?: currentTimetableId.first()
        val existing = getTimetableCourses(ttId)
        // 判重必须看「同一课块 + 周次有交集」：只比 mergeKey 会把单双周/补课的另一块
        // 静默丢掉（见 ScheduleDiff.duplicateOf 的 KDoc，2026-10-20 复核）
        val accepted = existing.toMutableList()
        val used = existing.map { it.colorIndex }.toMutableList()
        var added = 0
        db.withTransaction {
            for (c in courses) {
                if (ScheduleDiff.duplicateOf(c, accepted) != null) continue
                val colored = c.copy(colorIndex = ScheduleCalculator.nextColorIndex(used))
                db.courseDao().upsert(CourseEntity.fromDomain(colored).copy(timetableId = ttId))
                used += colored.colorIndex
                accepted += colored
                added++
            }
        }
        return added
    }

    /**
     * 考试安排**自动合并**（DESIGN §4.33，2026-11-03）：把教务最新考试列表并进**当前课表**，
     * 缺的补、时间/考场变了的原地改（保 id / 配色 / 备注），不删行。返回实际写入的行数。
     *
     * 与手动导入的分工：手动导入允许用户挑目标课表、跨学期（估算开学日兜底），
     * 自动写库没有确认弹窗，所以多一道**学期守卫**——课表自己带学期号且与考试学期不同
     * 就直接跳过（不是这张表的事，别把别的学期的考试塞进来）。
     *
     * **不推进调课检测基线**：基线本就只装 Theory+Lab（教务课表页抓不到考试），
     * 而且这里不能调 [refreshBaselineFromDb]——它会清掉待处置的调课差异与已阅指纹。
     * 写考试行不影响 [ScheduleDiff]（两侧都先滤掉考试）。
     */
    suspend fun mergeExamCourses(entries: List<ExamEntry>, term: String): Int {
        val ttId = currentTimetableId.first()
        val timetable = db.timetableDao().getById(ttId) ?: return 0
        val ttTerm = timetable.term.orEmpty()
        if (ttTerm.isNotBlank() && term.isNotBlank() && ttTerm != term) return 0
        val slots = db.timeSlotDao().getForTimetable(ttId).map { it.toDomain() }
        val config = db.semesterConfigDao().getForTimetable(ttId)?.toDomain()
        val existing = getTimetableCourses(ttId)
        val plan = ExamMerge.plan(existing, entries, slots, config, term)
        if (plan.isEmpty) return 0
        db.withTransaction {
            plan.updates.forEach { (_, new) ->
                db.courseDao().upsert(CourseEntity.fromDomain(new).copy(timetableId = ttId))
            }
            val used = existing.map { it.colorIndex }.toMutableList()
            plan.adds.forEach { course ->
                val colored = course.copy(colorIndex = ScheduleCalculator.nextColorIndex(used))
                db.courseDao().upsert(CourseEntity.fromDomain(colored).copy(timetableId = ttId))
                used += colored.colorIndex
            }
        }
        return plan.size
    }

    /**
     * 整批课程按课程名排序后的名次取色。
     * 这样同一份课表每次导入/覆盖出来的颜色完全一致，且 16 门以内不会撞色。
     */
    private fun withSortedNameColors(courses: List<Course>): List<Course> {
        val mapping = ScheduleCalculator.colorIndexesBySortedName(courses.map { it.name })
        return courses.map { c ->
            c.copy(colorIndex = mapping[c.name] ?: ScheduleCalculator.colorIndexFor(c.name))
        }
    }

    /**
     * 教务解析结果入库；merge=false 全量覆盖目标课表。
     * [term] 是本次数据的学年学期，写进目标课表（[Timetable.term]）——它是课程详情查
     * 教材（[textbooksFor]）的钥匙；null 表示这次导入不带学期口径（旧调用路径），不动课表的 term。
     *
     * 写库成功 = 与教务达成了一次一致：收口推进调课检测基线（[refreshBaselineFromDb]），
     * 之后 `ScheduleSync.check` 以它为底与教务比对。所有导入调用点都经过这里，
     * 新入口不需要（也不应该）自己记得写基线。
     */
    suspend fun importParsedCourses(
        courses: List<Course>,
        merge: Boolean,
        timetableId: Long? = null,
        term: String? = null,
    ): Int {
        val ttId = timetableId ?: currentTimetableId.first()
        if (!term.isNullOrBlank()) {
            db.timetableDao().getById(ttId)?.let {
                db.timetableDao().upsert(it.copy(term = term))
            }
        }
        val result = if (merge) mergeCourses(courses, ttId) else {
            // 覆盖导入 = 课表回到教务口径：挂在旧课表上的**日期覆盖**（调休 / 停课，§4.40）
            // 一并清掉。它们是 AI 从通知里落下的本机安排、按旧课表算出来的，
            // 整表重建后已无对应关系；留着就会出现「重导了但课表还是调休后的样子」
            // ——2026-10-06 用户实测报的就是这个。合并导入不清：那条路不重置课表。
            db.dateOverrideDao().deleteForTimetable(ttId)
            replaceAllCourses(courses, ttId)
            courses.size
        }
        refreshBaselineFromDb(ttId)
        return result
    }

    // ------------------------------------------------------------------
    // 教材（DESIGN §4.31）
    // ------------------------------------------------------------------

    /** 按学期整批替换教材（教务口径的快照；事务里先清后插，防中途读到半套）。 */
    suspend fun replaceTextbooks(term: String, books: List<Textbook>) {
        db.withTransaction {
            db.textbookDao().deleteForTerm(term)
            db.textbookDao().insertAll(books.map { TextbookEntity.fromDomain(it) })
        }
    }

    /**
     * 当前课表的学期号流（教材查询的钥匙）；没课表 / 没写过 term 时 null。
     * 教材的两条读路径（[textbooksFor] 按课查 / [textbookTitlesByCourse] 整学期映射）
     * 共用这一份推导，改学期口径只动这里。
     */
    private val currentTermFlow: Flow<String?> =
        combine(currentTimetableId, db.timetableDao().observeAll()) { id, list ->
            list.firstOrNull { it.id == id }?.term
        }.distinctUntilChanged()

    /**
     * 某门课在**当前课表学期**下的教材流。课表没有学期号（旧数据/手工建表）时永远给空——
     * 没有学期钥匙就查教材会串学期（同一门课不同学期教材不同），宁可少显示。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun textbooksFor(courseName: String): Flow<List<Textbook>> =
        currentTermFlow.flatMapLatest { term ->
            if (term.isNullOrBlank()) {
                kotlinx.coroutines.flow.flowOf(emptyList())
            } else {
                db.textbookDao().observeForCourse(term, courseName).map { list ->
                    list.map { it.toDomain() }
                }
            }
        }

    /**
     * 当前课表学期下「课程名 → 教材名列表」的映射流（今日页卡片显示教材名的数据源，
     * 2026-10-07）。与 [textbooksFor] 同一把学期钥匙（[currentTermFlow]），
     * 课表没有学期号时永远给空映射——宁可少显示，不串学期。
     * 多本教材按教务清单顺序（id 序）；查询键只认课程名逐字匹配，与详情弹窗同口径。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val textbookTitlesByCourse: Flow<Map<String, List<String>>> =
        currentTermFlow.flatMapLatest { term ->
            if (term.isNullOrBlank()) {
                flowOf(emptyMap())
            } else {
                db.textbookDao().observeForTerm(term).map { list ->
                    list.map { it.toDomain() }
                        .groupBy(keySelector = { it.courseName }, valueTransform = { it.title })
                }
            }
        }.distinctUntilChanged()

    /**
     * 当前课表学期的全部教材（教材页的数据源，2026-10-20）。
     *
     * 与 [textbooksFor] / [textbookTitlesByCourse] 共用 [currentTermFlow]；没有学期号时
     * 返回空列表，宁可少显示，也不跨学期串数据。
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val textbooksForCurrentTerm: Flow<List<Textbook>> =
        currentTermFlow.flatMapLatest { term ->
            if (term.isNullOrBlank()) {
                flowOf(emptyList())
            } else {
                db.textbookDao().observeForTerm(term).map { list ->
                    list.map { it.toDomain() }
                }
            }
        }

    /**
     * 当前课表的学期号（一次性读，教材查询的钥匙）；没课表 / 没写过 term 时 null。
     *
     * 教材原本只在导入路径上用到 term，冷启动补抓（[TextbookSync.backfillIfMissing]，
     * 2026-10-06）需要在没有导入动作时也拿到它。与流版 [currentTermFlow] 同语义：
     * 流版给订阅方，这版给挂起调用点，两处别各写一份推导。
     */
    suspend fun currentTerm(): String? =
        db.timetableDao().getById(currentTimetableId.first())?.term?.takeIf { it.isNotBlank() }

    /** 该学期有没有教材数据（[TextbookSync.backfillIfMissing] 的判据，2026-10-06）。 */
    suspend fun hasTextbooksFor(term: String): Boolean =
        db.textbookDao().getForTerm(term).isNotEmpty()

    // ------------------------------------------------------------------
    // 日期覆盖（调休 / 停课，DESIGN §4.40，2026-10-06）
    // 渲染层叠加，**不写 courses 表**：网格 / 今日页 / 小组件 / 提醒都拿它摊平后
    // 走 ScheduleCalculator.coursesOnDay，口径只有一处。
    // ------------------------------------------------------------------

    /** 当前课表的覆盖流（Room 表 `date_overrides`）。 */
    @OptIn(ExperimentalCoroutinesApi::class)
    val overrides: Flow<List<ScheduleOverride>> = currentTimetableId.flatMapLatest { id ->
        db.dateOverrideDao().observeForTimetable(id).map { list -> list.map { it.toDomain() } }
    }

    /** 非 Flow 读（导出、提醒排期这类一次性快照）。 */
    suspend fun overridesFor(timetableId: Long? = null): List<ScheduleOverride> {
        val ttId = timetableId ?: currentTimetableId.first()
        return db.dateOverrideDao().getForTimetable(ttId).map { it.toDomain() }
    }

    /**
     * 日期覆盖的写入只有两条路径：[applyChangeSet]（调课落库，去重由 `AiScheduleTool`
     * 用 `ScheduleOverrides.sameEffect` 判）与备份恢复；没有独立的 add/remove 入口。
     */

    // ------------------------------------------------------------------
    // 调课检测基线（DESIGN §4.17，2026-10-04 重立；旧 detect_baselines/detect_reports
    // 两 Room 表已随 2026-09-24 的下线 DROP，基线现走 filesDir JSON，不动 DB 版本）
    // ------------------------------------------------------------------

    /** 当前基线快照（`ScheduleSync.check` 读）。未配置基线存储（构造缺省）时返回空快照。 */
    suspend fun loadScheduleBaseline(): ScheduleBaselineStore.Snapshot =
        baselineStore?.load() ?: ScheduleBaselineStore.Snapshot()

    /**
     * 用「写库后的实际课表」推进基线（过滤考试条目——教务课表页抓不到考试，
     * 留在基线里会把每一场考试报成「教务删除」）。同时清已阅指纹与待处置差异：
     * 基线推进后旧差异整体作废，与旧指纹的比对不再有意义；待处置缓存留着只会让
     * 处置页一直挂着已经不存在的变动（2026-10-07 用户报障：重新导入后仍显示有差异），
     * 而「合并」会把它们照指纹套到刚导入的课表上（静默删课）。同课表才清。
     */
    suspend fun refreshBaselineFromDb(timetableId: Long) {
        val store = baselineStore ?: return
        val term = db.timetableDao().getById(timetableId)?.term.orEmpty()
        val courses = getTimetableCourses(timetableId).filter { it.kind != CourseKind.Exam }
        // 「只有实验课」的阶段课表不占基线（2026-12-29）：基线是单快照、只跟完整课表走。
        // 阶段表一旦把基线推进到自己身上，上一个完整学期的检测就会永远按「首跑」重建、
        // 真实差异被吞掉（用户报障）。理论公布后由探测补全成完整课表，那时才推基线。
        if (ScheduleSync.isStagedLabOnly(courses)) return
        // 写盘失败就**不要**清指纹与待处置差异：基线还停在旧版本，把差异清掉会让下一轮
        // 检查拿旧基线比对、把用户刚处理完的变动重新报一遍（合并时还会按旧指纹套到新课表上）。
        if (!store.save(ScheduleBaselineStore.snapshotOf(timetableId, term, courses, System.currentTimeMillis()))) {
            return
        }
        prefs.setScheduleIgnoredFingerprint("")
        if (prefs.schedulePendingChanges()?.timetableId == timetableId) {
            prefs.setSchedulePendingChanges(null)
        }
    }

    /** 用教务抓取结果直接建基线（检查首跑 / 换学期：此刻课表未动，教务现状即「一致状态」）。 */
    suspend fun saveScheduleBaseline(timetableId: Long, term: String, courses: List<Course>) {
        val store = baselineStore ?: return
        if (!store.save(ScheduleBaselineStore.snapshotOf(timetableId, term, courses, System.currentTimeMillis()))) {
            return
        }
        prefs.setScheduleIgnoredFingerprint("")
    }

    /** 删除课表 / 清空课程时把基线一并清掉（timetableId 归属已失效，留着只会误比对）；待处置差异同清。 */
    suspend fun clearScheduleBaseline(timetableId: Long) {
        val store = baselineStore ?: return
        if (store.load().timetableId == timetableId) {
            // 同一条纪律：清差异要跟「基线真的清掉了」绑在一起
            if (store.save(ScheduleBaselineStore.Snapshot())) {
                prefs.setSchedulePendingChanges(null)
            }
        }
    }

    /**
     * [applyScheduleChanges] / [applyLocalChanges] 的结果：
     * [applied] 实际应用条数；[skipped] 匹配不上而跳过（防重复导入）；
     * [entries] 实际生效的条目（按执行顺序），撤销时**倒序**反向操作。
     */
    data class ApplyReport(
        val applied: Int,
        val skipped: Int,
        val entries: List<AppliedEntry> = emptyList(),
        /**
         * 实际落库的改动下标（对应传入的 `changes`）。一次单周调课在库里是「缩周 + 插行」
         * 两条，[applied] 记 2；处置页按「组」汇报时用本集合判断整组是否全部生效。
         */
        val appliedIndexes: Set<Int> = emptySet(),
    )

    /**
     * 合并差异成功后的基线推进（2026-10-07 复核补）：**在旧基线上套用已应用的改动**，
     * 而不是拿写库后的课表整体重建。
     *
     * 重建会把手动添加 / AI 调课加进来的**本机条目**一起塞进基线——它们不在教务课表里，
     * 下一次检查全被报成「教务删除」，勾选合并就把用户自己的课删了（与 AI 改动
     * 「不推基线」是同一条纪律的两面，见 §4.39）。旧基线缺失 / 不属于目标课表
     * （异常路径）时退回整体重建，保证基线始终可用。
     */
    private suspend fun advanceBaselineFromApplied(timetableId: Long, entries: List<AppliedEntry>) {
        val store = baselineStore ?: return
        val current = store.load()
        val term = db.timetableDao().getById(timetableId)?.term.orEmpty()
        if (current.timetableId != timetableId || current.term != term) {
            refreshBaselineFromDb(timetableId)
            return
        }
        val after = ScheduleDiff.baselineAfter(current.courses.map { it.toCourse() }, entries)
        if (!store.save(ScheduleBaselineStore.snapshotOf(timetableId, term, after, System.currentTimeMillis()))) {
            return
        }
        prefs.setScheduleIgnoredFingerprint("")
        if (prefs.schedulePendingChanges()?.timetableId == timetableId) {
            prefs.setSchedulePendingChanges(null)
        }
    }

    /**
     * 把用户勾选的调课差异应用到**当前课表**（事务内逐条删/改/增），成功后把基线
     * 推进为「旧基线 + 已应用的改动」。未勾选的条目下一次检查仍会如实报出；
     * 本机条目（手动添加 / AI 调课）不进基线——它们从来不是教务口径的一部分。
     *
     * 这是「与教务达成一致」的合并路径（调课检测处置页）。AI 调课 / 其它本机改动走
     * [applyLocalChanges]：共用同一套写实现，但**完全不碰基线**。
     */
    suspend fun applyScheduleChanges(
        changes: List<ScheduleDiff.Change>,
        acceptedIndexes: Set<Int>,
        /**
         * 目标课表；null = 当前课表。
         *
         * 2026-11-19 起变动检测的目标是「term 最大的那张课表」，它可能**不是**当前课表
         * （用户正在翻历史学期），处置页按待处置缓存里的 timetableId 传进来。
         */
        timetableId: Long? = null,
    ): ApplyReport {
        val (report, ttId) = applyChangeSet(changes, acceptedIndexes, timetableId)
        advanceBaselineFromApplied(ttId, report.entries)
        return report
    }

    /**
     * AI 调课（或其它本机改动）的**一次落库**：课表改动 + 日期覆盖在**同一个事务**里，
     * 要么全成要么全不动（DESIGN §4.39）。语义**与用户手动改课一致**：
     * 不推进调课检测基线、不清已阅指纹。基线的语义是「上次与教务达成一致的状态」，
     * 本机改动不是与教务的一致——推进它等于把 AI 改动当成教务现状，之后
     * `ScheduleSync.check` 反而报不出教务那边的真实变动。
     *
     * 写实现与 [applyScheduleChanges] 共用 [applyChangeSet]：「合并是唯一的写路径」
     * 指的是不另造写库逻辑，不是不允许两种基线语义。
     *
     * 返回写入的覆盖行 id —— 撤销要按 id 删回去。
     */
    suspend fun applyLocalChanges(
        changes: List<ScheduleDiff.Change>,
        acceptedIndexes: Set<Int>,
        overrides: List<ScheduleOverride> = emptyList(),
        acceptedOverrides: Set<Int> = emptySet(),
    ): LocalApplyResult = db.withTransaction {
        val (report, ttId) = applyChangeSet(changes, acceptedIndexes)
        // 去重：同一条覆盖被勾两次（模型重复给 / 用户手滑）不该写两行——
        // `date_overrides` 没有唯一索引，裸插就是两份，撤销还只删得掉一份
        val picked = overrides.filterIndexed { index, _ -> index in acceptedOverrides }
            .distinctBy { listOf(it.fromDate, it.toDate, it.kind, it.sourceWeek, it.sourceWeekday) }
        val overrideIds = if (picked.isEmpty()) {
            emptyList()
        } else {
            db.dateOverrideDao().insertAll(picked.map { DateOverrideEntity.of(it.copy(id = 0), ttId) })
        }
        LocalApplyResult(report, overrideIds, ttId)
    }

    /**
     * [applyLocalChanges] 的结果：课表部分 + 写入的日期覆盖行 id + **落库时的课表 id**。
     *
     * 记 `timetableId` 是必须的：撤销可能发生在用户切换当前课表之后，
     * 那时再按「当前课表」落库会把课插进**另一张表**。
     */
    data class LocalApplyResult(
        val report: ApplyReport,
        val overrideIds: List<Long>,
        val timetableId: Long,
    )

    /**
     * 唯一写实现：事务内逐条删/改/增，**不碰基线**。返回 (report, timetableId)，
     * 由调用方决定要不要推进基线。
     *
     * 逐条匹配用 [edu.jxslu.schedule.domain.ScheduleDiff.fingerprint]：当前课表里找不到
     * 指纹一致的条目（用户又改过）就跳过而不是硬套，`skipped` 计数交给 UI 汇报。
     * 新增课程带 `id=0` 走 Room 自增并取下一个未用配色；修改课程保留原行 id、配色与备注。
     */
    private suspend fun applyChangeSet(
        changes: List<ScheduleDiff.Change>,
        acceptedIndexes: Set<Int>,
        timetableId: Long? = null,
    ): Pair<ApplyReport, Long> = db.withTransaction {
        val ttId = timetableId ?: currentTimetableId.first()
        var current = getTimetableCourses(ttId)
        var applied = 0
        var skipped = 0
        val entries = mutableListOf<AppliedEntry>()
        val appliedIndexes = mutableSetOf<Int>()
        acceptedIndexes.sorted().forEach { index ->
            val change = changes.getOrNull(index) ?: run { skipped++; return@forEach }
            when (change.kind) {
                edu.jxslu.schedule.domain.ScheduleDiff.ChangeKind.REMOVED -> {
                    val old = change.old ?: run { skipped++; return@forEach }
                    val target = current.firstOrNull {
                        ScheduleDiff.fingerprint(it) == ScheduleDiff.fingerprint(old)
                    } ?: run { skipped++; return@forEach }
                    db.courseDao().deleteByIds(listOf(target.id))
                    current = current.filterNot { it.id == target.id }
                    applied++
                    appliedIndexes += index
                    entries += AppliedEntry(
                        kind = edu.jxslu.schedule.domain.ScheduleDiff.ChangeKind.REMOVED,
                        before = target,
                    )
                }

                edu.jxslu.schedule.domain.ScheduleDiff.ChangeKind.MODIFIED -> {
                    val old = change.old ?: run { skipped++; return@forEach }
                    val new = change.new ?: run { skipped++; return@forEach }
                    val target = current.firstOrNull {
                        ScheduleDiff.fingerprint(it) == ScheduleDiff.fingerprint(old)
                    } ?: run { skipped++; return@forEach }
                    // 与预览共用同一份收口（ScheduleDiff.appliedCopy），
                    // 否则「批准的预览」与「落库结果」会不一致
                    val merged = ScheduleDiff.appliedCopy(new, target)
                    db.courseDao().upsert(CourseEntity.fromDomain(merged).copy(timetableId = ttId))
                    current = current.map { if (it.id == target.id) merged else it }
                    applied++
                    appliedIndexes += index
                    entries += AppliedEntry(
                        kind = edu.jxslu.schedule.domain.ScheduleDiff.ChangeKind.MODIFIED,
                        before = target,
                        after = merged,
                    )
                }

                edu.jxslu.schedule.domain.ScheduleDiff.ChangeKind.ADDED -> {
                    val course = change.new ?: run { skipped++; return@forEach }
                    // 防重复：同一课块且周次有交集才算重复（与预览、冲突提示同一把钥匙）；
                    // 周次不相交的同槽位课块是补课 / 回课时换教室，要另插一行
                    if (ScheduleDiff.duplicateOf(course, current) != null) {
                        skipped++
                    } else {
                        val colored = course.copy(
                            id = 0,
                            colorIndex = ScheduleCalculator.nextColorIndex(current.map { it.colorIndex }),
                        )
                        val id = db.courseDao().upsert(CourseEntity.fromDomain(colored).copy(timetableId = ttId))
                        current = current + colored.copy(id = id)
                        applied++
                        appliedIndexes += index
                        entries += AppliedEntry(
                            kind = edu.jxslu.schedule.domain.ScheduleDiff.ChangeKind.ADDED,
                            after = colored.copy(id = id),
                        )
                    }
                }
            }
        }
        ApplyReport(
            applied = applied,
            skipped = skipped,
            entries = entries,
            appliedIndexes = appliedIndexes,
        ) to ttId
    }

    /**
     * 撤销一次 [applyLocalChanges] / [applyScheduleChanges] 的**课表部分**（DESIGN §4.39）。
     *
     * 倒序反向执行（后落库的先撤，避免同门课被改两次时撤错行）：
     * - ADDED → 删掉写入的那一行（按 [AppliedEntry.after] 的 id）；
     * - MODIFIED → 用 [AppliedEntry.before] 覆盖回去（带原 id）；
     * - REMOVED → 把 [AppliedEntry.before] 原样插回（带原 id，此时 id 已空出来）。
     *
     * 单个事务：要么全撤回来，要么一行不动。**不碰基线**——与写入同语义
     * （AI 改动与手动改课同类，基线是「与教务一致的状态」）。
     */
    suspend fun undoApplied(entries: List<AppliedEntry>, timetableId: Long? = null): Int {
        if (entries.isEmpty()) return 0
        return db.withTransaction {
            val ttId = timetableId ?: currentTimetableId.first()
            // 目标课表已删除（用户先删了课表再撤销）：反向写会向不存在的 timetableId
            // 塞孤儿行——任何界面都查不到、也没有清理路径。整批按「跳过」处理，
            // 正常路径由调用方（AI 页 / 记录页）先一步拒绝并说清。
            if (db.timetableDao().getById(ttId) == null) return@withTransaction entries.size
            val current = getTimetableCourses(ttId)
            val plan = ScheduleUndo.plan(entries, current)
            plan.actions.forEach { action ->
                when (action) {
                    is ScheduleUndo.Action.Delete -> db.courseDao().deleteByIds(listOf(action.id))
                    is ScheduleUndo.Action.Upsert ->
                        db.courseDao().upsert(CourseEntity.fromDomain(action.course).copy(timetableId = ttId))
                }
            }
            plan.skipped
        }
    }

    /** 现存课表 id 集合：撤销前核对目标课表是否还在（AI 调课页与「调课记录」页共用）。 */
    suspend fun timetableIds(): Set<Long> = db.timetableDao().getAll().map { it.id }.toSet()

    /**
     * 撤销一次 [applyLocalChanges]：课表反向 + 删掉那次写入的日期覆盖行，**同一个事务**。
     * 与写入同语义，**不碰基线**。
     */
    suspend fun undoLocalChanges(
        entries: List<AppliedEntry>,
        overrideIds: List<Long>,
        timetableId: Long? = null,
    ): Int {
        if (entries.isEmpty() && overrideIds.isEmpty()) return 0
        return db.withTransaction {
            val skipped = undoApplied(entries, timetableId)
            if (overrideIds.isNotEmpty()) db.dateOverrideDao().deleteByIds(overrideIds)
            skipped
        }
    }

    /**
     * 调课（DESIGN §4.11）：把 [fromWeek] 周 [fromDay] 的课按 [mode] 调整到 [toWeek] 周 [toDay]。
     *
     * 规划与写库分离：[CourseTweaker.plan] 是纯函数（JVM 可测），这里只负责
     * 「按目标课表 scope 读全量 → 规划 → 在一个事务里删/改/插」。
     * 事务是必需的：规划基于读到的快照，中间若混进别的写入（导入、编辑），
     * 会按陈旧快照把课程改回旧值。
     *
     * 返回实际执行的动作，供 UI 汇报（不依赖再查一次库）。
     */
    suspend fun tweakCourses(
        mode: TweakMode,
        fromWeek: Int,
        fromDay: Int,
        toWeek: Int,
        toDay: Int,
        timetableId: Long? = null,
    ): TweakPlan {
        val ttId = timetableId ?: currentTimetableId.first()
        return db.withTransaction {
            val courses = getTimetableCourses(ttId)
            val plan = CourseTweaker.plan(courses, mode, fromWeek, fromDay, toWeek, toDay)
            if (plan.deleteIds.isNotEmpty()) db.courseDao().deleteByIds(plan.deleteIds)
            if (plan.updates.isNotEmpty()) {
                db.courseDao().insertAll(
                    plan.updates.map { CourseEntity.fromDomain(it).copy(timetableId = ttId) },
                )
            }
            if (plan.inserts.isNotEmpty()) {
                db.courseDao().insertAll(
                    plan.inserts.map { CourseEntity.fromDomain(it.copy(id = 0)).copy(timetableId = ttId) },
                )
            }
            plan
        }
    }

    /**
     * 写**指定课表**的学期配置（DESIGN §4.9）：课表设置页可切换编辑目标，
     * 不再隐式只写当前课表。
     */
    suspend fun updateSemesterFor(timetableId: Long, config: SemesterConfig) {
        db.semesterConfigDao().upsert(SemesterConfigEntity.fromDomain(timetableId, config))
    }

    /**
     * 指定课表的学期配置（DESIGN §4.14）：考试导入在确认弹窗选定目标课后，
     * 用**目标课表**的开学日重算周次——多课表各有自己的开学日，站在 A 课表
     * 把考试导进 B 课表时只有按 B 定位才落得准。
     */
    suspend fun semesterFor(timetableId: Long): SemesterConfig? =
        db.semesterConfigDao().getForTimetable(timetableId)?.toDomain()

    /** 指定课表学期配置的观察流：课表设置子页切换目标后实时跟随（DESIGN §4.9）。 */
    fun observeSemesterFor(timetableId: Long): Flow<SemesterConfig?> =
        db.semesterConfigDao().observeForTimetable(timetableId).map { it?.toDomain() }

    /** 指定课表的课程数观察流：课表设置页目标信息行（DESIGN §4.9）。 */
    fun observeCourseCountFor(timetableId: Long): Flow<Int> =
        db.courseDao().observeCountForTimetable(timetableId)

    /**
     * 指定课表的课程流（变动检测处置页用，DESIGN §4.17）：检测目标 2026-11-19 起是
     * **term 最大的那张课表**，它可能不是当前课表——冲突判定必须读那张表自己的课程，
     * 不能读 `courses`（当前课表）。
     */
    fun observeCoursesFor(timetableId: Long): Flow<List<Course>> =
        db.courseDao().observeForTimetable(timetableId).map { list -> list.map { it.toDomain() } }

    // ------------------------------------------------------------------
    // 作息表（scope = 当前课表）
    // ------------------------------------------------------------------

    /**
     * 保存用户自定义作息（写入当前课表并标记 slotsCustomized）。
     * 课表行高、时刻线、「还剩 X 分」、下一节判定全都依赖这张表，
     * 一旦用户按学校实际调整过，后续任何迁移都不该再覆盖它。
     * 调用方需先过 [TimeSlotRules.validate]。
     */
    suspend fun saveTimeSlots(slots: List<TimeSlot>) {
        val timetableId = currentTimetableId.first()
        db.timeSlotDao().upsertAll(
            slots.sortedBy { it.number }
                .map { TimeSlotEntity(timetableId, it.number, it.startTime, it.endTime) },
        )
        db.timetableDao().getById(timetableId)?.let {
            db.timetableDao().upsert(it.copy(slotsCustomized = true))
        }
    }

    /** 恢复默认作息（当前课表），并重新交回给迁移逻辑管辖。 */
    suspend fun resetTimeSlotsToDefault() {
        val timetableId = currentTimetableId.first()
        writeDefaultTimeSlots(timetableId)
        db.timetableDao().getById(timetableId)?.let {
            db.timetableDao().upsert(it.copy(slotsCustomized = false))
        }
    }

    // ------------------------------------------------------------------
    // JSON 导入导出（导出 = 当前课表；`courses` 段格式不变，拾光互导兼容）
    //
    // 成绩/学业/培养方案/教材/笔记/作业/学期/作息/日期覆盖都是**追加的旁路段**：
    // 读侧一律 `ignoreUnknownKeys` + 全字段默认值，所以「新读旧」「旧读新」都不破。
    // 但对方（拾光）的解码配置不归本项目管——它若严格解析，看到 `notes` 这类
    // 未知键会不会报错只能在它那一侧确认；`courses` 段的键一个都没动。
    // ------------------------------------------------------------------

    suspend fun exportJson(timetableId: Long? = null): String {
        // 目标课表只在开头解析一次：currentTimetableId 是 DataStore + Room 的合流，读两次之间
        // 用户切了课表的话，会出现「课程段来自 A 表、学期/作息/日期覆盖段来自 B 表」的备份——
        // 一份自相矛盾的文件，导入端无从判断（2026-11-06 复核）
        val ttId = timetableId ?: currentTimetableId.first()
        val courses = getTimetableCourses(ttId).map {
            CourseJson(
                id = it.id,
                name = it.name,
                teacher = it.teacher,
                position = it.position,
                day = it.day,
                startSection = it.startSection,
                endSection = it.endSection,
                weeks = it.weeks.sorted(),
                isCustomTime = it.isCustomTime,
                customStartTime = it.customStartTime,
                customEndTime = it.customEndTime,
                colorIndex = it.colorIndex,
                kind = it.kind.name.lowercase(),
                remark = it.remark,
            )
        }
        // 成绩全局归属学生（DESIGN §4.15），随备份一起带走；timetableId 不影响它
        val scores = db.scoreDao().getAll().map { it.toDomain().toBackupJson() }
        // 学业完成情况同理（DESIGN §4.29）：全局归属学生，不随课表。没抓过就是空段，
        // 导入侧对空段不动作，不会把新设备上已有的数据清掉
        val scholarGroups = db.scholarProgressDao().getGroups().map { it.toDomain().toBackupJson() }
        val scholarCourses = db.scholarProgressDao().getCourses().map { it.toDomain().toBackupJson() }
        // 培养方案（DESIGN §4.41）：同样全局归属学生，全量一起带走；没抓过就是空段
        val curriculumCourses = db.curriculumDao().getCourses().map { it.toDomain().toBackupJson() }
        // 教材（DESIGN §4.31）：同样全局归属学生，全学期一起带走
        val textbooks = db.textbookDao().getAll().map { it.toDomain().toBackupJson() }
        // 笔记 / 作业（2026-11-06 审计 D2）：**用户自写数据，本机没有第二份**，必须随备份走。
        // 两者都是全局归属（挂课程名、不带 timetableId），所以不分课表全量带走。
        // 图片附件不并进 JSON：正文里的 `img:` 引用保留，二进制留在 notes_img/（见 CourseExport 的注释）。
        val notes = db.noteDao().observeAll().first().map { it.toDomain().toBackupJson() }
        val homework = db.homeworkDao().observeAll().first().map { it.toDomain().toBackupJson() }
        // 学期配置与作息按课表（DESIGN §4.3）：导出的就是这份课表的时间口径，恢复时跟课表走
        val semester = db.semesterConfigDao().getForTimetable(ttId)?.toDomain()?.let {
            SemesterBackupJson(it.startDate, it.totalWeeks, it.firstDayOfWeek)
        }
        val slots = db.timeSlotDao().getForTimetable(ttId).map {
            TimeSlotBackupJson(it.number, it.startTime, it.endTime)
        }
        // 日期覆盖同理按课表（DESIGN §4.40）：`getForTimetable` 的 `ORDER BY id ASC` 就是
        // 「后写的覆盖前面的」那个顺序，备份列表保序、导入按序插 → 同一槽位的胜负不变。
        val overrides = db.dateOverrideDao().getForTimetable(ttId).map {
            it.toDomain().toBackupJson()
        }
        return json.encodeToString(
            CourseExport.serializer(),
            CourseExport(
                courses = courses,
                scores = scores,
                scholarGroups = scholarGroups,
                scholarCourses = scholarCourses,
                curriculumCourses = curriculumCourses,
                textbooks = textbooks,
                notes = notes,
                homework = homework,
                semester = semester,
                timeSlots = slots,
                dateOverrides = overrides,
            ),
        )
    }

    /**
     * 当前课表展开成具体日期的日历事件（DESIGN §4.12）。
     *
     * 分享弹层的「同步到日历 / 导出 CSV」与「我的 → 日历同步」共用这一条口径。
     * 学期未配置或课表为空返回 null，由调用方决定提示文案；时刻口径与跳过规则
     * 见 [ScheduleExporter.expandEvents]。
     */
    suspend fun expandedCalendarEvents(): List<CourseEvent>? {
        val semester = semester.first() ?: return null
        val slots = timeSlots.first()
        val courses = courses.first()
        if (courses.isEmpty()) return null
        // 日期覆盖（§4.40）：放假不导出、补课按借来的课导到目标日期
        return ScheduleExporter.expandEvents(courses, slots, semester, overridesFor()).ok
    }

    /**
     * 导入 JSON 到指定课表（null = 当前课表）。
     * 目标选择与覆盖/合并由 UI 弹窗强制确定（DESIGN §4.9），本方法只负责校验与写库。
     * 文件携带成绩段时**整体替换**现有成绩（先清后插，DESIGN §4.3）；空段/缺段不动成绩。
     *
     * **整个写库是一个事务**（2026-11-06 审计 D3）。此前是 6 段各自 `withTransaction`，
     * 中途失败（磁盘满 / 进程被杀 / 课程写入抛异常）会留下「成绩已换、课表没换」的半套
     * 状态，而调用方只看到「导入失败」。现在任一段抛异常 = 全部回滚，UI 的失败提示与
     * 实际状态一致。事务里**只有 DAO 调用**：网络与文件 IO 都不进来——
     * `refreshBaselineFromDb` 要写 `filesDir/schedule_baseline.json`，所以它留在事务外，
     * 且必须排在课程写完之后（否则基线存的是导入前的旧课表，见函数尾部注释）。
     *
     * 空段口径（成绩/学业/培养方案/教材/笔记/作业/日期覆盖同一套）：段里有数据才动，
     * 空列表 = 这份文件不管这件事。理由见 `validateBackup` 的 KDoc——旧备份里没有
     * 笔记/作业/覆盖这三段，若空段也清库，「恢复备份」会把本机新写的东西删光。
     */
    suspend fun importJson(text: String, merge: Boolean, timetableId: Long? = null): ImportResult {
        val export = try {
            json.decodeFromString(CourseExport.serializer(), text)
        } catch (e: Exception) {
            return ImportResult.Failure("JSON 解析失败：${e.message ?: "格式不正确"}")
        }
        val validated = when (val check = validateBackup(export)) {
            is BackupCheck.Error -> return ImportResult.Failure(check.message)
            is BackupCheck.Ok -> check.value
        }
        val domain = validated.courses
        // 目标课表与「要删的旧行 id」都必须在事务外取：
        // - `currentTimetableId` 是 Flow（DataStore + Room 合流），在事务里收集会换线程；
        // - 笔记/作业的 DAO 只有单条 delete/upsert（没有 deleteAll/insertAll，见 Daos.kt），
        //   整体替换要先读出本机现有行 id。Room 的 Flow 在事务里 `first()` 会落到别的线程，
        //   有死锁风险——所以先在外面读，进事务只做删/插。
        val ttId = timetableId ?: currentTimetableId.first()
        // `merge` 也要在这里短路：合并导入根本不碰笔记/作业（事务里那两段带 `&& !merge`），
        // 只按「段非空」判断会把全表笔记/作业正文读进内存再丢掉（2026-11-06 交叉复核）。
        val staleNoteIds =
            if (merge || validated.notes.isEmpty()) {
                emptyList()
            } else {
                db.noteDao().observeAll().first().map { it.id }
            }
        val staleHomeworkIds =
            if (merge || validated.homework.isEmpty()) {
                emptyList()
            } else {
                db.homeworkDao().observeAll().first().map { it.id }
            }

        var restoredScores = 0
        var restoredScholar = 0
        var restoredCurriculum = 0
        var restoredTextbooks = 0
        var restoredNotes = 0
        var restoredHomework = 0
        var restoredSemester = false
        var restoredSlots = 0
        var restoredOverrides = 0
        var addedByMerge = 0

        db.withTransaction {
            // ---- 成绩（DESIGN §4.15）：按学期整表替换 ----
            if (validated.scores.isNotEmpty()) {
                db.scoreDao().deleteAll()
                db.scoreDao().insertAll(
                    validated.scores.map { ScoreEntity.fromDomain(it, System.currentTimeMillis()) },
                )
                restoredScores = validated.scores.size
            }
            // ---- 学业完成情况（DESIGN §4.29）----
            if (validated.scholarGroups.isNotEmpty() || validated.scholarCourses.isNotEmpty()) {
                db.scholarProgressDao().deleteGroups()
                db.scholarProgressDao().deleteCourses()
                db.scholarProgressDao().insertGroups(
                    validated.scholarGroups.map { ScholarGroupEntity.fromDomain(it) },
                )
                db.scholarProgressDao().insertCourses(
                    validated.scholarCourses.map { ScholarCourseEntity.fromDomain(it) },
                )
                restoredScholar = validated.scholarCourses.size
            }
            // ---- 培养方案（DESIGN §4.41）----
            if (validated.curriculum.isNotEmpty()) {
                db.curriculumDao().deleteAll()
                db.curriculumDao().insertAll(
                    validated.curriculum.map { CurriculumCourseEntity.fromDomain(it) },
                )
                restoredCurriculum = validated.curriculum.size
            }
            // ---- 教材（DESIGN §4.31）----
            if (validated.textbooks.isNotEmpty()) {
                db.textbookDao().deleteAll()
                db.textbookDao().insertAll(
                    validated.textbooks.map { TextbookEntity.fromDomain(it) },
                )
                restoredTextbooks = validated.textbooks.size
            }
            // ---- 笔记 / 作业（2026-11-06 审计 D2）：用户自写数据，带数据才整体替换 ----
            // 归属键是课程名（不带 timetableId），所以这里是**全库**替换，不分课表——
            // 与成绩同一口径；空段不动，旧备份因此不会删掉本机新写的笔记。
            // **合并导入不碰这两段**：合并的语义是「把文件里的课并进来，别动我现有的东西」，
            // 拿备份里的笔记去替换本机笔记属于静默毁数据；要恢复笔记就用覆盖导入。
            if (validated.notes.isNotEmpty() && !merge) {
                staleNoteIds.forEach { db.noteDao().deleteById(it) }
                validated.notes.forEach { db.noteDao().upsert(NoteEntity.fromDomain(it)) }
                restoredNotes = validated.notes.size
            }
            if (validated.homework.isNotEmpty() && !merge) {
                staleHomeworkIds.forEach { db.homeworkDao().deleteById(it) }
                validated.homework.forEach { db.homeworkDao().upsert(HomeworkEntity.fromDomain(it)) }
                restoredHomework = validated.homework.size
            }
            // ---- 学期配置与作息：恢复到**目标课表**（与课程同落点）----
            // 恢复作息视为用户数据，置位防结构性迁移覆盖
            if (validated.semester != null) {
                db.semesterConfigDao().upsert(
                    SemesterConfigEntity.fromDomain(ttId, validated.semester),
                )
                restoredSemester = true
            }
            if (validated.slots.isNotEmpty()) {
                db.timeSlotDao().clearForTimetable(ttId)
                db.timeSlotDao().upsertAll(
                    validated.slots.map { TimeSlotEntity(ttId, it.number, it.startTime, it.endTime) },
                )
                db.timetableDao().getById(ttId)?.let {
                    db.timetableDao().upsert(it.copy(slotsCustomized = true))
                }
                restoredSlots = validated.slots.size
            }
            // ---- 日期覆盖（§4.40）：文件带了才动 ----
            // 覆盖模式 = 整体替换（先清目标课表的旧覆盖）；合并模式 = 追加。
            // 追加而不是替换是因为 `ScheduleOverrides.plan` 里「后写的覆盖前面的」：
            // 备份里的安排排在已有覆盖之后，语义就是「以这份文件为准」，与合并导入
            // 「文件里的课盖在现有课之上」一致。
            // **旧逻辑在这里无条件 `deleteForTimetable`**（当时备份不带覆盖，删了才叫
            // 「恢复成备份的样子」）；现在文件能带这一段了，无条件删等于把旧备份的
            // 调休安排直接抹掉——那正是审计 D2 要修的数据丢失。
            if (validated.overrides.isNotEmpty()) {
                if (!merge) db.dateOverrideDao().deleteForTimetable(ttId)
                db.dateOverrideDao().insertAll(
                    validated.overrides.map { DateOverrideEntity.of(it, ttId) },
                )
                restoredOverrides = validated.overrides.size
            }
            // 备份顶层 term 是数据的学年学期：恢复时写进目标课表，教材查询才有学期钥匙。
            // 文件没带 term 就不动课表现有值
            if (!export.term.isNullOrBlank()) {
                db.timetableDao().getById(ttId)?.let {
                    db.timetableDao().upsert(it.copy(term = export.term))
                }
            }
            // ---- 课程：最后写 ----
            // 传**已解析的 ttId** 而不是 `timetableId`：后者为 null 时两个方法内部会
            // `currentTimetableId.first()`，那是 Room Flow + DataStore 的合流——
            // 在事务里收集会跑到别的线程上，是死锁面。ttId 在事务外已经解析过了。
            // mergeCourses / replaceAllCourses 内部也开 `withTransaction`；Room 的
            // `withTransaction` 支持嵌套（复用外层的事务上下文），这里不会真起第二个事务。
            if (merge) {
                addedByMerge = mergeCourses(domain, ttId)
            } else {
                replaceAllCourses(domain, ttId)
            }
        }
        // 备份恢复也是一次「写库成功」：基线推进为恢复后的实际内容。**必须排在课程
        // 写完之后**——此前调用点写得太早，基线存的是恢复前的旧课表，恢复完再检查
        // 全是假差异（2026-10-07 复核修）。旧基线与已阅指纹整体作废。
        refreshBaselineFromDb(ttId)
        // 恢复出来的学期重新参与自动链（2026-11-19）：用户删过某学期的课表、又从备份
        // 恢复回来时，那条「已删除」标记必须清掉，否则新学期探测与归档都会跳过它。
        export.term?.takeIf { it.isNotBlank() }?.let { prefs.removeScheduleDismissedTerms(listOf(it)) }
        return ImportResult.Success(
            added = if (merge) addedByMerge else domain.size,
            total = domain.size,
            merge = merge,
            restoredScores = restoredScores,
            restoredScholarCourses = restoredScholar,
            restoredCurriculumCourses = restoredCurriculum,
            restoredTextbooks = restoredTextbooks,
            restoredNotes = restoredNotes,
            restoredHomework = restoredHomework,
            restoredSemester = restoredSemester,
            restoredSlots = restoredSlots,
            restoredOverrides = restoredOverrides,
        )
    }

    /** 解析并校验待导入文件；成功时携带领域模型，供目标课表弹窗按所选目标计算统计。 */
    suspend fun previewImport(text: String): ImportPreview {
        val export = try {
            json.decodeFromString(CourseExport.serializer(), text)
        } catch (e: Exception) {
            return ImportPreview.Error("JSON 解析失败：${e.message ?: "格式不正确"}")
        }
        val validated = when (val check = validateBackup(export)) {
            is BackupCheck.Error -> return ImportPreview.Error(check.message)
            is BackupCheck.Ok -> check.value
        }
        return ImportPreview.Ok(
            courses = validated.courses,
            sample = validated.courses.take(5).joinToString { it.name },
            term = export.term?.takeIf { it.isNotBlank() },
            scores = validated.scores,
            scholarCourseCount = validated.scholarCourses.size,
            curriculumCourseCount = validated.curriculum.size,
            textbookCount = validated.textbooks.size,
            noteCount = validated.notes.size,
            homeworkCount = validated.homework.size,
            semester = validated.semester,
            slotCount = validated.slots.size,
            overrideCount = validated.overrides.size,
        )
    }

    /** 给定目标课表计算覆盖/合并统计（弹窗里随目标切换刷新）。 */
    suspend fun importStatsFor(courses: List<Course>, timetableId: Long): ImportStats {
        val existing = getTimetableCourses(timetableId)
        // 与 mergeCourses 同一判重口径：同课块 + 周次交集，否则弹窗会少算新增块
        val accepted = existing.toMutableList()
        var newCount = 0
        for (c in courses) {
            if (ScheduleDiff.duplicateOf(c, accepted) == null) {
                accepted += c
                newCount++
            }
        }
        return ImportStats(existing = existing.size, newCount = newCount)
    }

}

sealed interface ImportResult {
    data class Success(
        val added: Int,
        val total: Int,
        val merge: Boolean,
        /** 随文件整体替换的成绩条数；0 = 文件没带成绩段。 */
        val restoredScores: Int = 0,
        /** 随文件整体替换的学业完成情况课程条数；0 = 文件没带学业段。 */
        val restoredScholarCourses: Int = 0,
        /** 随文件整体替换的培养方案课程条数；0 = 文件没带培养方案段。 */
        val restoredCurriculumCourses: Int = 0,
        /** 是否随文件恢复了目标课表的学期配置。 */
        val restoredSemester: Boolean = false,
        /** 随文件恢复的作息条数；0 = 文件没带作息段。 */
        val restoredSlots: Int = 0,
        /** 随文件整体替换的教材条数；0 = 文件没带教材段。 */
        val restoredTextbooks: Int = 0,
        /** 随文件整体替换的笔记条数；0 = 文件没带笔记段（旧备份都是 0）。 */
        val restoredNotes: Int = 0,
        /** 随文件整体替换的作业条数；0 = 文件没带作业段。 */
        val restoredHomework: Int = 0,
        /** 随文件恢复的日期覆盖（调休 / 停课）条数；0 = 文件没带这一段。 */
        val restoredOverrides: Int = 0,
    ) : ImportResult
    data class Failure(val message: String) : ImportResult
}

sealed interface ImportPreview {
    /** [courses] 已通过校验，可直接作为写库入参与目标统计的输入。 */
    data class Ok(
        val courses: List<Course>,
        val sample: String,
        /** 文件声明的学年学期，仅用于导入确认弹窗展示；不影响写库。 */
        val term: String? = null,
        /** 文件携带的成绩（DESIGN §4.3）：导入时整体替换，弹窗按它出提示。 */
        val scores: List<ScoreRecord> = emptyList(),
        /** 文件携带的学业完成情况课程条数（DESIGN §4.29）：导入时整体替换；0 = 没带。 */
        val scholarCourseCount: Int = 0,
        /** 文件携带的培养方案课程条数（DESIGN §4.41）：导入时整体替换；0 = 没带。 */
        val curriculumCourseCount: Int = 0,
        /** 文件携带的教材条数（DESIGN §4.31）：导入时整体替换；0 = 没带。 */
        val textbookCount: Int = 0,
        /**
         * 文件携带的笔记条数（2026-11-06 审计 D2）：导入时整体替换；0 = 没带（旧备份）。
         *
         * 必须出现在确认弹窗里——笔记是用户自己写的东西，不告诉他就整体替换，
         * 等于「导入一份课表顺手删掉他的笔记」（DESIGN §4.3 的知情口径）。
         */
        val noteCount: Int = 0,
        /** 文件携带的作业条数（同上）：导入时整体替换；0 = 没带。 */
        val homeworkCount: Int = 0,
        /** 文件带的学期配置（null = 没有）；随预览展示到确认弹窗注记。 */
        val semester: SemesterConfig? = null,
        /** 文件带的作息条数（0 = 没有）。 */
        val slotCount: Int = 0,
        /** 文件带的日期覆盖条数（调休 / 停课；0 = 没有）。 */
        val overrideCount: Int = 0,
    ) : ImportPreview
    data class Error(val message: String) : ImportPreview
}

/**
 * [ScheduleRepository.appShellPrefs] 的载荷：壳层（课表背景图）消费的字段切片。
 * 壳收切片不收整份 [DisplayPrefs]——NavHost 挂在壳里，其他偏好变化
 * （拖滑杆、改触感）不该重组整个壳。
 */
data class AppShellPrefs(
    val themeStyle: ThemeStyle = ThemeStyle.Default,
    val bgImageName: String? = null,
    val bgImageOpacity: Float = 1f,
    val bgImageDim: Float = 0f,
    val bgImageBlur: Float = 0f,
    val bgImageScale: BgScale = BgScale.Fill,
)

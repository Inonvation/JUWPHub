# 通用 UI 组件（卡片 · 弹层 · 提示）

作用域：新增或修改弹层、卡片、区块标题、一次性提示时读。视觉规格见 DESIGN §3.2。

## 配色只从主题取

- 页面颜色只从 `MaterialTheme.colorScheme` 取；禁止写死 `PrimaryLight`、`Color(0xFF...)` 品牌色。
  课程色、语义色（成功/警告/错误）、第三方品牌、地图定位、功能图标类别色与桌面图标除外。
- 默认配色晴空蓝（`ThemePalette.SkyBlue`）；新增界面按晴空蓝出方案。

## 含输入框的弹层一律用 ImeAwareModalBottomSheet

> 外壳统一：`ui/common/AppBottomSheet.kt` 的 `AppModalBottomSheet` + `rememberAppSheetState`。默认主题原样转调 M3；苹果风改走 Glasmio 玻璃弹层（`GlasmioBottomSheet` + `LocalBlurBackdrop`），且**一律按内容贴合**（2026-12-29：`rememberAppSheetState` 苹果分支强制 `skipPartiallyExpanded = true` + `fitContent`，忽略调用方的 skip 参数——Glasmio 的 Medium 档是固定半屏高，短内容会空一大片；内容多高就多高，长内容封顶全屏后内部滚动）。业务代码不要再直接 import M3 `ModalBottomSheet`（各页已别名导入该封装），也不要再直接用 `rememberModalBottomSheetState`（一律 `rememberAppSheetState`）。IME 时序仍只走 `ImeAwareModalBottomSheet`，不要把两者混用。
>
> **点击触感（2026-12-29）**：`appPressable` 自带触感；原生 `clickable` / `selectable` / `toggleable` 要自己补 `val haptics = rememberAppHaptics()`，在回调里 `haptics.tap()`（选中类用 `toggle()`，当前同档）。同一次操作只震一次：底栏 tab 的 `selectable` 已由外层 `onSelect` 震，别再补。
> **触感归属（2027-01-01）**：组件内部已经 `haptics.tap()` 的（`AppCard` / `appPressable` / `AppleButton` / `AppButton` 系列 / `AppFilterChip` / `AppAssistChip` / `AppSwitch` / `SettingSwitchRow` / `SettingChoiceRow` / `SettingItem` / `SheetActionRow` / `MonthNavRow` / `CourseUi` 课块 / `HomeworkCourseCard` / `NoteGroupCard` / `OptionRow` / `RideModeChip` / `RideRecentChip` / `RideModeOption`），调用方传进去的 `onClick` / `onToggle` / `onSelect` / `onCheckedChange` 里**不要再 `haptics.tap()`**；否则同一次点击震两下（已修：课表课块、作业/笔记分组、寝室选项、骑行使用方式 chip 与两个弹层、电费月份导航）。`combinedClickable` 默认自带长按触感，自己发长按触感时显式传 `hapticFeedbackEnabled = false`（见 `AppPressable` / `ShortcutSheet`）。滚轮 `WheelPicker` 只在停稳后 tick 一次，点击项里不要再 tick。
>
> 其余苹果风公共控件统一在 `ui/common/` 转接（业务页面继续用 `FilterChip` / `AssistChip` / `Slider` / `OutlinedTextField` / `Checkbox` / `RadioButton` 原名，但导入已分别是 `AppFilterChip` / `AppAssistChip` / `AppSlider` / `AppOutlinedTextField` / `AppCheckbox` / `AppRadioButton` 的别名）：`AppSlider` 4dp 轨道 + 28dp 白拇指；`AppFilterChip` / `AppAssistChip` 32dp 胶囊，无 M3 对勾与描边；`AppOutlinedTextField` 12dp 圆角 + `fillSecondary` 填充底、未聚焦透明描边、聚焦 `tint` 描边；`AppCheckbox`/`AppRadioButton` 22dp 圆形、44dp 触控。**`onCheckedChange = null` / `onClick = null` 时不能挂禁用 `toggleable`/`selectable`**：禁用 clickable 仍会吞点击，收件箱多选右侧圆圈曾因此只能点卡片才生效；两个封装现已改为只展示时不加任何指针修饰。新增控件若需要 `onXxx = null` 表示只展示，按同一口径处理。
>
> 2026-12-25 起：`AppSwitch` 支持按住拇指左右拖动跟手（按住行程 26dp，松手高速甩动优先、否则行程过半吸附），`AppleSegmentedControl` 支持横向拖动跨段（松手四舍五入吸附，跨段 `dragTick`）。**触感归属**：开关的 `haptics.toggle()` 由 `AppSwitch` 在值真正变化时统一触发；分段行选中触感由 `SettingChoiceRow` 统一触发一次（公告页的 `AppleSegmentedControl` 由调用方 `haptics.tap()`）；调用方不要再在 `onCheckedChange` / `onSelect` 里重复 `haptics.toggle()`。
>
> **液态玻璃控件（2026-12-25 真机反馈）**：返回圆钮 `AppleCircleBackButton` 与开关拇指都用已 vendored 的 Kyant `drawBackdrop`（与玻璃底栏同一套材质：vibrancy + blur + 按压 lens + Highlight/Shadow/InnerShadow），不再用 tint 描边。两者都是**自捕获**——只录控件自身的圆形/胶囊基色层（`layerBackdrop`），玻璃层作为兄弟节点采样它；不要把玻璃层放进捕获层的子树（自采样递归），也不要为每个开关/按钮录整页。开关静置表面纯白，按住/拖动时表面淡出、折射轨道色（上游 `LiquidToggle` 同款思路）。
>
> `Button` / `TextButton` / `OutlinedButton` 已统一别名到 `AppButton` / `AppTextButton` / `AppOutlinedButton`（`ui/common/AppButtons.kt`）：默认主题仍转调 M3，苹果风为胶囊 + 44dp 最小高 + 16sp SemiBold + `appPressable` 无水波；wrapper 的 `shape` / `colors` / `contentPadding` 默认 null 表示不传，调用方显式给 `ButtonColors` 时苹果分支沿用其 container/content/disabled 色，不要为了“看起来统一”丢掉危险/强调按钮语义。`DropdownMenu` / `DatePickerDialog` / `DatePicker` 已别名到 `AppDropdownMenu` / `AppDatePickerDialog` / `AppDatePicker`（18dp/28dp 圆角、`raisedSurface`、无 tonal elevation，日期选中/今天走 `tint`）；新浮层别再直接 import M3 原控件。

- **含输入框的弹层一律用 `ui/common/SheetDismissIme.kt` 的 `ImeAwareModalBottomSheet`**
  （**不要自己拼 `ModalBottomSheet` + `rememberModalBottomSheetState`**：`skipPartiallyExpanded = true`
  与退场时序都收在它里面，2026-09-24 两次修订后的唯一口径）。
  `skipPartiallyExpanded` 的根因（2026-09-24 真机定位「充值弹层下一步被键盘挡住」；**别再往
  insets 方向查**）：键盘弹起后弹层可用高度腰斩，内容高于一半时 M3 会造出
  `PartiallyExpanded = fullHeight/2` 锚点，并在锚点更新时把 target 从 Expanded **改判**成
  PartiallyExpanded → 弹层停在半高，最底部的按钮被键盘盖住。Redmi K70 实测：可用高度
  2400→1604px、内容 986px → 停在 802px 而不是 Expanded 的 618px，差 184px 正好盖住 126px
  高的「下一步」；手动上划 = 拖回 Expanded，所以表现是「划一下才看得见」。跳过该锚点后只剩
  Hidden/Expanded，键盘弹起时 target 保持 Expanded（实测 618px，按钮落在键盘上缘之上）。
  **内容固定不可滚**（用户拍板）：勿加 `verticalScroll` 再滚到底——首次点击时 maxValue
  未更新会滚不到位，滚动方案已弃用。**也不要自己垫键盘高度**：M3 已经把弹层底边
  （`Box(fillMaxSize().imePadding())`）与内容底（`contentWindowInsets = safeDrawing.only(Bottom)`）
  垫到键盘上缘，多垫一份会把内容挤出可视区——旧 `ui/common/ImeSheetGuard.kt` 就是这么错的，
  已删。
  **退场与键盘必须分两段、不能并行收**（2026-09-24 用户二次反馈「点弹窗其余地方 → 先键盘
  收回、弹窗延迟收回、收回动画诡异」）：M3 的退场是一条 `tween(300ms)`，锚点由**容器高度**
  算出（父 Box 是 `imePadding()`，键盘一收 1604→2400px）——并行收键盘时键盘动画每帧改高度
  → 每帧 `updateAnchors()` → 动画中被**取消重启**（foundation `restartable{}`），而 tween
  每次重启都从缓动曲线 0 点重新计时、不吸收初速度，终点每帧又下移 → 弹层每帧只推进剩余距离
  的不到 1%，几乎停在原地，键盘收完才一口气滑完。现在由
  `confirmValueChange`（M3 询问「能不能去 Hidden」的钩子，点遮罩 `animateToDismiss` 与下滑
  `settle` 都走它）在键盘还起着时**否决 Hidden**，宿主先交还焦点收键盘（弹层跟着键盘逐帧
  下移），`WindowInsets.ime` 归零（逐帧回调，收到 0 = 键盘动画结束）后再 `hide()`；超时 450ms
  兜底。宿主**必须组合在弹层内容里**：写在 `ModalBottomSheet { … }` 外面拿到的是 Activity
  窗口的 `LocalFocusManager` / `LocalSoftwareKeyboardController` / insets，收不动弹窗里的
  键盘（第一版实测无效）。校园卡充值、电费充值、快捷方式表单三个弹层已接；新弹层照抄
  `ImeAwareModalBottomSheet`。

## 关弹层一律"先播退场动画、再落状态"

- **任何"关弹层 / 关掉再做一件事"的路径都要走退场动画**：直接改 `showXxx = false` 会把弹层
  从组合里瞬间抽掉，表现是"啪"地消失（2026-09-30 用户报过两次：车号面板的出场，以及
  "只有出码面板有动画、其余弹层没有"）。两个出口，按弹层里有没有输入框选：
  - **含输入框**：`ImeAwareModalBottomSheet(onDismiss = …, pendingDismiss = 关掉之后要跑的动作)`；
    内容里把 `待执行动作` 写进 `pendingDismiss` 即可（同一路径也管"先关面板、再拉起微信"
    这类动作）。**别自己调 `sheetState.hide()`**——键盘还起着时 `confirmValueChange` 会否决它。
  - **不含输入框**：`rememberSheetDismisser(sheetState, onDismiss)`，拿到 `dismiss(after)`。
- **把手用 M3 默认那根**（`ModalBottomSheet` 不传 `dragHandle`）：全项目一致就好。
  嫌那点高度也别改成 `dragHandle = null` + 自己垫顶距——同一页里有的有把手、有的没有，
  比那条空白显眼。真要改就整项目一起改，改前先在真机上对一遍手感。
- **Snackbar 会压住贴底的主操作**：页面底部若有常驻动作条（如骑行页），把它实测的高度垫进
  `AppSnackbarHost` 的 `Modifier.padding(bottom = …)`，否则提示一来就看不见主按钮。

## 二级页一律走 PageScaffold（2026-10-18 起）

- 二级页（SubpageActivity 承载）**不要自己拼** Scaffold + TopAppBar + LazyColumn，
  用 ui/common/PageScaffold.kt：列表型 PageScaffold(...)，表单 / 设置型 PageScaffoldColumn(...)。
- 骨架钉死的口径（此前 14 个页面各写一套，抽查出 2 套顶栏字号、5 套空态、5 种首帧加载、
  3 档卡片间距、2 套提示宿主）：顶栏标题 	itleMedium（16sp）+ Ellipsis、返回键 AutoMirrored、
  提示宿主 AppSnackbarHost、页面边距 16dp、卡片间距 10dp、列表内边距 16/12。
- 三态顺序由骨架保证：**loading > empty > content**，两者都在视口内居中（fillParentMaxSize）。
  loading / empty 是**声明**，不要写进 content 里自己判——那会让两者同时成立，
  又回到「先渲染空态再跳数据」。
- 刷新入口只有下拉：列表型 / 表单型二级页不在顶栏放刷新按钮，统一用骨架的
  `onRefresh`（见下节）；空态里的「重新导入 / 立即刷新」重试按钮保留。
- 迁移时顺手把该页的 DialogWindowFadeEffect() 挪进弹窗内容槽（见下一节）。
  样板：ui/scholar/ScholarScreen.kt（原先是裸 SnackbarHost + 首帧一屏纯空白 + 自造空态）。
- 新页面偏离以上任何一条，要显式传参并在 KDoc 写理由。

## 搜索一律用右下角悬浮搜索（FloatingSearch，2026-12-30 起）

- 列表页的搜索**不再在列表顶部放常驻输入框**，也不在顶栏放搜索开关：用
  `ui/common/FloatingSearch.kt`——右下角 56dp 圆形搜索钮，点开向左展开成整条搜索栏并自动聚焦。
  收起入口：栏尾「收起」、返回键、键盘搜索键（都清焦点 + 收键盘 + 缩回按钮）；滚动列表只收键盘不收栏。
- 收起时**保留关键词**（结果不丢），按钮右上角小圆点提示当前有搜索词；清空是栏里的 ×，只管文字。
- 摆放：`PageScaffold` 用 `overlay` 槽（拿到的 `PaddingValues` 底部 insets 传给 `bottomInset`）；
  `AppleEdgePage` 直接放进内容 Box。展开时列表底部多让 88dp（56dp 栏高 + 上下 16dp），
  否则最后一条被栏压住。根布局自带 `imePadding()`，搜索栏浮在键盘上缘之上。
- 反例（2026-12-30 真机两轮反馈）：常驻输入框点开后「点外面不收、没有收起钮、键盘一直顶着」——
  别再回去加常驻搜索框。

## 下拉刷新一律走 RefreshHold（2026-11-05）

- 下拉刷新页面的 `isRefreshing` **不要直接接 ViewModel 的 loading 标志**，走
  `ui/common/RefreshHold.kt`：

  ```kotlin
  val refreshHold = rememberRefreshHold(busy = state.refreshing)
  PullToRefreshBox(
      isRefreshing = refreshHold.isRefreshing,
      onRefresh = { refreshHold.begin(); haptics.tap(); vm.refresh() },
  ) { … }
  ```

- **根因**（用户报「下拉刷新抽搐回弹」）：M3 1.3.0 把 `isRefreshing` 当**跳变信号**——
  `PullToRefreshElement.update()` 每次变化起一次动画（true → `animateToThreshold()`，
  false → `animateToHidden()`），`Animatable` 的互斥会让后一次把前一次在空中掉头；
  而 `onRelease()` 开头 `if (isRefreshing) return 0f`，标志已经为真时**这次下拉被整个吞掉**
  （不回调、不触感，指示器停在手指离开的位置）。直接接 loading 会漏出三类抽搐：
  刷新太快（缓存命中 / 未登录 / 秒失败）、一次下拉多个请求之间标志归零、
  进页或回层的后台加载撞车。
- **三条口径**：点亮只认 `begin()`（用户真下拉）；不 busy 且距 begin 满
  `RefreshMinDwellMillis`（650ms）才收；busy 只续命、不点亮。`busy` 传各页原来的
  「刷新还在跑」表达式（`state.refreshing` / `loading && loaded` 等），别统一改成 `loading`。
- **容器要吃 Scaffold 的 padding**（否则指示器整条滑入轨迹藏在顶栏后面）；
  **空态 / 加载态若是普通 `Column`，没有可滚动子节点就接不住下拉**——外层得套
  `verticalScroll` 或 `LazyColumn`（天气页空态就是这么做的，今日页那三态还没套）。
- 驻留**只在 UI 层做一处**：不要再往 ViewModel 里写 `delay(650)` 那套（原先天气页写过，
  已搬走）。
- **`PageScaffold` / `PageScaffoldColumn` 均已内置**（传了 `onRefresh` 才包
  `PullToRefreshBox` + 驻留）：这类页面只传 `refreshing` / `onRefresh`，**别在调用方再接
  一遍 hold**（公告中心、U净就是这种）。`PageScaffold` 的空态 / 加载态会自动套至少一屏高
  的可滚动槽，保证静态内容也能接住下拉；未传 `onRefresh` 的页面保持原布局不变。
- **2026-12-28 全 App 补下拉**：教务类（考试安排 / 学业完成情况 / 培养方案 / 学籍信息 /
  教材）、趣智消费记录、宿舍报修、快趣账号走骨架的 `onRefresh`；自建 Scaffold 的
  选课 / 已选课程 / 选课中心 / 预选清单 / 实习基地 / 校历按上面同一套包
  `PullToRefreshBox` + `rememberRefreshHold`，加载 / 空 / 错误态一律放进可滚动
  `LazyColumn`（`fillParentMaxSize`）接手势。**顶栏刷新按钮已全部删除**
  （`PageRefreshAction` 一并删掉），刷新只靠下拉；空态里的重试按钮保留。
  **不做下拉**的：WebView 页面（手势归网页，教务错误态不能 reload——CAS ticket 重放必失败）、
  课表页（顶栏刷新是快速检测，会合并考试到课表，属写操作）、付款码、地图页、设置项。

## 卡片观感只有两处定义（描边卡 / 状态英雄卡）

- 卡片观感**只有两处定义**，按「这张卡在页面里是什么角色」选，别自己另写一套：
  - **描边卡** `ui/common/AppCard.kt` 的 `AppCard` / `AppCardRow`
    （14dp 圆角 + 1dp `outlineVariant` 描边 + surface 底）：**列表里的一行**，
    克制、可并列。新卡片默认走它；**不要**再私写 `RoundedCornerShape` + `border`
    （2026-09-22 之前 12dp/14dp 两套并存）；点击涟漪与触感由 `AppCard` / `AppPressable` 统一给（苹果风下为按压覆盖 + 触感、无涟漪），
    调用方不要在外面再包一层 `clickable`。
    `highlighted` 的三处颜色（底 / 描边色 / 描边宽）**走 180ms 过渡**（2026-10-16）：
    选中 / 取消选中不再突变。改动影响全部 `highlighted` 调用点（今日页开水卡、
    笔记·作业多选行、快趣附近车辆卡、U净 档位卡），改它要冒烟这几处。
    `highlightedFill = false`（2026-10-22）只换描边、不抬底色：给「卡片边缘就是状态」
    的场景用（今日页进行中服务卡），别在卡内再套一层带底色的高亮。
  - **状态英雄卡** `ui/common/StatusHeroCard.kt`（`StatusHeroCard` + `HeroTone` +
    `heroToneAccent`，16dp 圆角 + 实心 tonal 底 + **无描边**）：**页面此刻正在发生的事**
    （U净 在案订单，2026-10-16 起）。**一屏只该有一张**——出现两张就等于没有英雄卡。
    语气底色的映射只有 `heroToneContainer` 一处，强调色只有 `heroToneAccent` 一处；
    内容排版归调用方。语气变化走底色过渡（220ms），不硬切。
- 区块标题同理走 `ui/common/SectionHeader.kt`（「今天还有 N 节」「明天 · 周二」
  与笔记/作业库的「最近更新」「按课程」共用一套规格）。

## 动效口径（2026-11-06 起：`ui/theme/Motion.kt` 是唯一来源）

- **四档时长，别再写字面量**：`Motion.tap()` 90 / `Motion.state()` 180 / `Motion.reveal()` 220 /
  `Motion.page()` 280（`pageExit()` 同长、加速曲线）。曲线 `standard` / `decelerate`（进场）/
  `accelerate`（退场）。**档位数值与归并表只写在 `Motion.kt` 文件头**（改档位只改那一处）；
  规格与理由见 `design/03a-ui-shell.md` 的「动效口径」一节，这里只记怎么用、怎么验。
- **验收命令（2026-11-06 起用脚本，别再手写 grep）**：

  ```powershell
  pwsh -File scripts\check-motion-literals.ps1   # 0 干净 / 1 有命中 / 2 环境不对
  ```

  脚本递归扫 `app/src/main/java`、跳过整行注释、按**包内相对路径**排除五处例外
  （`ui/theme/Motion.kt`、`ui/onboarding/OnboardingScreen.kt`、`ui/common/Skeleton.kt`、
  `ui/common/LoadingHint.kt`、`ui/ujing/UjingScreen.kt`），输出 `文件:行: 内容`。
  新增例外必须**同时**改脚本的排除清单与本节，否则 CI 会红。
  **别用「全仓 0 命中」当验收**：手写 grep 会命中注释里的 `tween(300ms…)`，
  而 `tween(durationMillis = 700)` 这种写法 `tween(\s*\d` 又抓不到——两条一起用才对。
  脚本必须存成 **UTF-8 with BOM**：Windows PowerShell 5.1 读无 BOM 的 `.ps1` 会按 ANSI
  解码，中文注释变乱码后直接语法错误（2026-11-06 实测踩过）。
- **例外只有三类**，且必须在调用点写 `// 例外：<原因>`：① 跟手动画（拖拽、滑杆、预测性返回）；
  ② 无限循环（呼吸/涟漪/骨架微光，周期不是"过渡时长"）；③ 不是动画的超时上限
  （如 `SheetDismissIme` 等键盘收起的 450ms、闹钟分钟刻度）。**区块进入/退出**不再各写常量：
  进入 `fadeIn + expandVertically` 用 `Motion.reveal()`，退出 `shrinkVertically + fadeOut` 用
  `Motion.state()`。
- **高频数值（每秒变）不做 crossfade**：倒计时、计时文案每秒都在变，动画会一直闪
  （今日页流程简报同款结论）。变化感交给**进度条**：进度值 `Motion.page()`，每秒更新接续平滑，
  观感是连续推进。
- **非高频状态文案**才 crossfade（`Motion.state()`），如贴底动作条的所选档位摘要。
- **LazyColumn 滚动锚点是视口首项的 key**（`LazyLayoutItemProviderKt.findIndexByKey`）：列表项跨区换位
  （如侧栏设置页可见区 ↔ 隐藏区共用 `app.id` 当 key）时，首项正好是被移动的那一项，列表会跟着 key
  滚到新位置。要留在原地就先把新下标算成纯函数（`ui/me/SidebarSettingsOrder.kt::pinnedSidebarIndex`），
  在结构变化后的第一帧用 `SideEffect`（早于列表重新测量）调 `LazyListState.requestScrollToItem(index, offset)`
  ——它会清掉 `lastKnownFirstItemKey`；注意下标/偏移与原值不同时内部会 `itemAnimator.reset()` 把位移动画
  一起清掉，所以只在真的需要钉住时才调（侧栏设置：首项不是被开关的卡片时交给 LazyList 自己跟 key）。
- **列表增删**：`LazyColumn` 用 `Modifier.animateItem()`（前提：`items(key = …)` 有业务 id；
  用下标当 key 等于每次重建）；普通 `Column` 里用 `Modifier.animateContentSize()` 收平高度
  （逐项退场动画要 LazyColumn 才撑得住，别为此把整页改成 lazy）。整批换内容的卡片列表
  （骑行页附近车辆 / 还车点，`RidePanels.AnimatedCardList`，2026-10-19）可以走一层
  `AnimatedContent` 整块淡入淡出 + `SizeTransform`：按**卡片身份集合**判是否播，
  只变距离数字不播；它不是逐项退场，别拿它替代 LazyColumn 的 `animateItem()`。
- **自身高度会动画的列表项，别开位移动画**（2026-11-12）：可展开/收起的卡片（`AnimatedVisibility`
  在项内做 `expandVertically` / `shrinkVertically`）写 `Modifier.animateItem(placementSpec = null)`，
  只留进出场淡入淡出。`animateItem()` 的 placement 动画对**下面每一项**都生效：展开时高度每帧
  变一截，它们每帧都被判成「位置变了」并开始/续播一段弹簧位移，于是展开中的卡片与下一张卡
  同时画在屏幕上（文字叠文字）、落定后再滑下来——用户报的「展开折叠卡片时页面文字重组跳动」
  （培养方案 `TermCard` 就是这么来的）。位移动画只属于「列表项增删 / 换序」，高度动画期间
  必须让后面各项跟手。同款已按此处理：培养方案 / 学业完成情况 / 笔记库 / 作业库的展开卡，
  **今日页课程卡**（2026-11-18：焦点态卡内展开状态行 / 进度条，280ms 高度动画）与
  **猜你想用卡**（它上方的卡片在变高度）。
  **今日页只剩服务卡条目保留位移动画**：它靠位移做「有订单时提到课程区之前」的换位
  （2026-10-22 用户口径），是明确需求；别把这一处也改成 null。
- **按压反馈**：苹果风 token 在 `ui/theme/apple/AppleMotion.kt`（`PressScaleIcon=0.92`、`PressScaleButton=0.97`、`PressSpringStiffness/DampingRatio=700/0.7`、`PressInMillis/PressOutMillis=90/160`）。`appPressable` 负责覆盖色（无涟漪，抬手用 decelerate，受 `AppHaptics` 开关控制）；`AppleButton` / `AppButton` 系列 / `AppleCircleBackButton` 在其上叠按压缩放，**缩放层必须放在背景之前的最外层**（否则底色不跟着缩）。列表行与卡片只做底色覆盖、不缩放。全仓已无 `rememberPressScale`，不要再按旧写法引用。
- **无限动画必须跟随系统「关闭动画」**：套 `rememberAnimationsEnabled()`，关掉时给静止态
  （保留元素、去掉循环）。**注意别破坏「绘制期读 State」**：原实现用 `by` 委托在
  `graphicsLayer`/`drawBehind` 的 lambda 里读值，改成组合期 `val x: Float = …` 会把每帧读提到
  组合期，`SkeletonBox`/`LoadingHint` 会变成每帧重组——用 `State<Float>?` + lambda 里 `?.value`。
- **进页错峰入场**用 `ui/common/StaggeredReveal.kt`（每块 +60ms、6dp、220ms，
  **只在首次组合播一次**）：只包「一直存在的主区块」，别包由 `AnimatedVisibility`
  管出现/消失的块——两套动画叠加会打架。
- **卡片里放列表用平铺行，不许再套卡**（2026-10-09，用户反馈笔记/作业库「气泡套气泡」）：
  组卡展开区的条目走 `HomeworkItemBlock` / `NoteItemBlock` 这类平铺详情块——无卡底、无描边、
  整块涟漪，行间与头行下用 `AppCardDivider` 分隔（同口径的既有实现：流水 `TurnoverRow`、
  电费明细 `BillRow`，卡内直排 + 细线）。平铺块自己 `clickable` + `rememberAppHaptics`，
  不要再包 `AppCard` / `AppCardRow`。

## 「标签 + 值」详情行只有一处定义（2026-11-19 起）

- 详情 / 账单 / 订单里的「标签 + 值」行走 `ui/common/LabelValueRow.kt` 的 `LabelValueRow`。
  此前 10 个页面各抄一份 `private fun DetailRow`，其中 6 份逐字相同，差异只在标签宽度、
  透明度、行内边距、字号——这些差异现在是**参数**：`labelWidth` / `labelAlpha` /
  `verticalPadding` / `textStyle` / `skipBlank`。默认值对应「卡内详情列表」那一族
  （84dp / 0.6 / 6dp / 跳过空值）。
- 值一律 `weight(1f)` 换行、标签顶对齐。要右对齐的值、固定标签盒、带复制按钮的行**不在**
  这里，各自保留（侧栏余额卡、课程详情、开水页、问渠活动详情）——它们不是同一种版式。
- 新增页面别再写 `Row { Text(标签, width=…); Text(值, weight(1f)) }`。

## 展开长卡片时的「只滚最小必要距离」只有一处定义（2026-11-19 起）

- `ui/common/RevealScroll.kt`：`rememberRevealSpacePx()` 取「卡片下方希望露出的空间」，
  `LazyListState.scrollToReveal(key, revealSpacePx, scope)` 做「补足缺的那点距离」。
  此前培养方案 / 学业完成 / 笔记库 / 作业库 / 作业待办各抄一份。
- **必须用 `animateScrollBy` 滚固定距离**，不要换回 `animateScrollToItem`：展开动画期间
  卡片还在变高，后者会追着它抖（真机表现为「先跳上去再刷出内容」）。

## 金额大字只有一处定义

- 钱类弹窗 / 结果步的「主角金额」**只有一处实现**：`ui/common/AmountText.kt` 的
  `AmountHeroText`（`displaySmall` + SemiBold，2026-10-07 起）。已接：一卡通「支付成功 /
  充值成功 / 正在确认充值结果」三张弹窗与电费充值结果步（`AcceptedStep`）。
  层级口径：金额大字 → 次要信息（商户 · 时间、余额）`bodyMedium` + 0.75 透明度 →
  说明句 `bodySmall` + 0.55。改金额样式只动那一处，**别再给金额另写一种字号**。

## 金额格式化只有一处定义

- 所有「分 / 厘 / 元 → 文案」走 `domain/MoneyFormat.kt`：`fromFen` / `fromLi` /
  `fromYuan` 带 `¥`，`*Text` 不带符号（调用方已经拼了 `¥` 或小组件用）。
  单位写进函数名，**调用方不再自己 `/ 100.0` 或 `/ 1000.0`**（厘与分只差一个 0，
  抄错一处就是十倍金额）。
- 口径：`Locale.ROOT` + 两位小数 + `HALF_UP` + 不加千分位。别用默认 Locale 的
  `"%.2f".format()`——阿拉伯语 / 德语环境会换数字或小数点，同一屏两处金额显示不一致。
- 服务端已经返回格式化字符串的（`balance.text`、`consumeMoney`、`originPrice` 字符串）
  保持原样拼接，不要再过一遍 `MoneyFormat`——重复舍入会改值。

## 等数据的地方先给骨架，不许先渲染空态

- **排队等数据的区域先渲染骨架，不要先渲染空态文案再跳**（2026-09-26 两处都是这个毛病：
  付款码页取码完成时整页上收一截、生活页流水卡先显示「还没有流水」再跳成真数据）。骨架的
  几何必须与成品一致，否则等于把跳动换了个位置。
- 占位块统一用 `ui/common/Skeleton.kt` 的 `SkeletonBox`（流光 shimmer：淡色底 + 高光带
  1200ms 左→右扫，动画值在 `drawBehind` 里读、只重绘不重组；别在各页再写一份
  `rememberInfiniteTransition`）。
- 多行并排的文字骨架条**不占满行盒**（2026-09-26 用户反馈「骨架矩形都粘在一起了」）：
  条高 = 行高 × 62%、在各自行盒里垂直居中——实心条按整行行高画，上下两条贴死成一块，
  而一行文字的字形本来就只占行盒中间约六成。行盒高度仍取 `lineHeightDp`，总几何与成品
  一致、零位移不变（实现散在天气 / 问渠页，待收口到 `ui/common/Skeleton.kt`）。
- 占位块要顶掉一行真实文字时，行高一律走 `ui/common/TextMetrics.kt` 的 `lineHeightDp`
  （从样式的 `lineHeight` 换算，跟随系统字体缩放），**不要写死 dp**。写死的话用户把系统
  字体调大，成品那行会比骨架高一截，跳动又回来了。
- 图片位按码图/图源的**真实比例**用 `aspectRatio` 占死（付款码 QR 1:1、Code128 6:1），
  不要按"看起来差不多"估一个高度。
- 按钮行**常显、不可用置灰**，不做条件渲染——行出现或消失会把下方内容顶动。

## 一次性消息只有一条通道

- 一次性消息**只有一条通道**：页面 Scaffold 的 `snackbarHost = { AppSnackbarHost(snackbar) }`
  （`ui/common/AppNotice.kt`）。语气用 `NoticeTone` 四档，视觉规格见 DESIGN §3.2；
  **禁止**新增 `android.widget.Toast`（系统黑框，与 App 其余浮层两套观感）。
- **发送一律用 `snackbar.showNotice(...)`，不要用 M3 的 `showSnackbar`**（2026-10-08，全 App 已换完）：
  `showSnackbar` 是**排队**语义（内部一把 `Mutex`，先到的那条不返回，后来的挂在锁上），
  用户报的「连着切电脑版 / 手机版，第二条要等第一条过期才出来」就是它。`showNotice` 先把当前
  那条 `dismiss()` 掉再上新的——提示是「刚刚发生了什么」的一次性播报，新的盖掉旧的才对。
  **只有带 `actionLabel` 的那条不让位**（撤销 / 去设置：顶掉它等于把出口静默收走），
  它自己最长 `SnackbarDuration.Long` 就会过期，等待有界。判据是 `AppNotice.kt` 里那两个
  `showNotice` 重载，`AppNoticeTest` 钉住（含「M3 原样排队」的对照用例）。
- **事件流（`collect { }`）里发提示用 `postNotice`，别直接写 `showNotice`**（2026-10-09）：`showNotice`
  是挂起调用，要挂到这条提示收场（超时 / 被顶掉 / 点动作）才返回——直接写在收集协程里，
  下一条事件还没轮到发送，顶替逻辑没机会执行，又回到「新提醒要等旧提醒的提醒时间过」
  （用户再报的就是它）。`postNotice`（`ui/common/AppNotice.kt`）给每条提示单开协程；
  用户点击触发、本来就在自己 `scope.launch { }` 里的提示照旧直接 `showNotice`；
  带 `actionLabel` 的提示不走 `postNotice`（要读返回的 `SnackbarResult`）。判据是
  `AppNoticeTest` 的正反两条新用例（`postNotice` 连发当场顶替 / 收集协程里直接 await 会串行）。
- **StateFlow / ViewModel 的一次性提示用 `OneShotNoticeEffect`**（2026-12-28，`ui/common/OneShotNotice.kt`）：
  先消费状态、再在 composition scope 里 `showNotice`。别写
  `LaunchedEffect(message) { showNotice(message); consume() }`——`showNotice` 要等提示退场才返回，
  期间切 Tab / 离开页面会取消 `LaunchedEffect`，消费那行走不到，消息留在状态里，回来或切到另一个
  消费页就重弹。`OneShotNoticeEffect` 让消费触发的重组不再取消展示；页面真离开时提示随 scope 消失，
  但状态已清，不会回来重弹。带撤销 / 查看的 `SnackbarResult` 处理放在 `show` lambda 里。
- 「一条一条播」的队列要自己搭（如 `OutcomeQueue`）：**别指望提示宿主排队**——它现在只画当前
  那一条，节奏由发送侧「上一条返回后再发下一条」决定。`JwImportResultBus` 的队列用
  `claim` / `finish`：同一时刻只允许一个消费者展示同一条，切页取消时 `finally` 里也要推进，
  防止消息留在队列里反复弹（2026-12-28 修复切 Tab 重复弹出）。

## 确认型弹窗的既有规格

- 所有页面级 `AlertDialog` 已别名导入 `ui/common/AppDialog.kt` 的 `AppAlertDialog`：默认主题转调 M3，苹果风只换外壳（34dp 圆角、不透明 `raisedSurface`、0 tonal elevation）。纯确认/提示仍优先 `AppConfirmDialog` / `AppInfoDialog`；不要为新页面直接引 M3 `AlertDialog`。
- 选择型控件用 `ui/common/AppSelectionControls.kt` 的 `AppCheckbox` / `AppRadioButton`：默认主题转调 M3，苹果风为 22dp 圆形 + 44dp 触控、无涟漪；`onCheckedChange/onClick = null` 时只展示、不抢整行点击。两文件在仓内均以原名别名导入，业务继续写 `Checkbox(...)` / `RadioButton(...)`。

- **通用确认/提示弹窗只有两个实现（2026-11-06 起）**：`ui/common/ConfirmDialog.kt` 的
  `AppConfirmDialog`（两键）与 `AppInfoDialog`（单键「知道了」）。两者都自带窗口淡入、
  `heightIn(max = 400.dp)` + 纵向滚动兜底、48dp 按钮命中区；`AppConfirmDialog` 另有
  `danger`（危险动作确认键用 error 色）、`confirmEnabled` / `dismissEnabled`（进行中的
  写操作要真的按不动，禁用时连返回键/点遮罩一起挡）、`onTapOutside`。
  **不要再各页抄一份 `AlertDialog` 骨架**——每份自建都会漏上面三条里的一条。
  - `onTapOutside` 只在「关窗」与「取消这件事」不是同一件事时传：校园卡到账确认点空白
    只该收窗（轮询继续跑），点「我没有付款」才停轮询并清落盘记录；共用一个出口会静默
    改掉其中一条语义。
  - 正文要编号要点 / 勾选框 / 列表时用 content 版，**内部不要再套 `verticalScroll`**
    （外层已经套好，嵌套滚动会让长内容只滚一小段就停）。
  - 单按钮的详情/错误提示用 `AppInfoDialog`：套 `AppConfirmDialog` 会凭空多出一个
    什么也不做的「取消」。开水页与开水入口弹层里那两份逐行相同的详情弹窗即此例。
  - **覆盖范围（2026-11-06 第三轮收尾后）**：页面级手写 `AlertDialog` 已清零，
    `ui/{campus,water,qzxy,life,ebike,ujing,me,notes,homework,inbox,tweak,wenqu,timetable,week,today,ai,selection,score}` 的纯文案确认/提示框全部走这两个实现。
    **保留手写的只有四类**，改动前先确认自己不是这四类：
    ① 正文里含输入框（`TimetableManageScreen.NameDialog`、`SelectionWishesScreen` 预选编辑、
    免扰时段的时间滚轮）——公共件正文槽会套 `verticalScroll`，输入框进滚动容器后聚焦时
    键盘与光标定位不可靠；
    ② 双出口语义不同（笔记/作业的「放弃未保存的修改」＝放弃/保存/点外部三种去向，
    `AiChatScreen` 的图片提示＝取消位其实是「去开启图片识别」）；
    ③ 声明类（`NoticeDialog` 那一套，见下）；
    ④ 取消键位不是单个按钮（问渠「蹲到了」是两个并排按钮、蹲点主面板的主键按状态三态切换）。
    这四类如果只是「少了窗口淡入」，补 `DialogWindowFadeEffect()` 即可，不用迁骨架。
- 声明类弹窗（用户须知 / 免责声明 / 充值风险）仍走 `NoticeDialog` 那一套（见下），
  不套 `AppConfirmDialog`：它们有锁秒数、同意落盘、不同意出口这些额外语义。
- 纯确认/声明类弹窗（无输入）不走 `ImeAwareModalBottomSheet`（那是含输入框弹层的专属
  口径）。正文长时由上面的共享实现给 `heightIn(max=…)` + `verticalScroll`，调用方不用自己补。
- **长文声明弹窗只有 `ui/common/LegalDialogs.kt` 的 `NoticeDialog` 一个实现**
  （标题 / 开场句 / 逐条正文都由调用方从 `domain/` 取，弹窗只排版）。`DisclaimerDialog`
  是它的免责声明薄封装；加新的声明类弹窗就再包一层，**不要另写一个 AlertDialog**。
- **声明正文标重点用 `**...**`**：`NoticeDialog`、`RechargeDisclaimerDialog`、U净 使用须知、
  `FooterDisclaimer` 都走 `ui/common/EmphasisText.kt` 的 `emphasizedText`；只支持成对标记，
  未闭合的 `**` 原样保留，别当成完整 Markdown。
- **「给人读」的声明 / 信息类弹窗正文比常规 +1 档**（2026-10-14）：更新日志
  （`UpdateDetailsSheet`）、充值免责声明（`RechargeDisclaimerDialog`）、免责声明 /
  用户须知 / 充值风险只读（`NoticeDialog`）、开源许可（`LicensesDialog`）、U净 使用须知
  （`UjingScreen.UjingNoticeDialog`）这几处的正文——`bodySmall` 处写 `bodyMedium`、
  `bodyMedium` 处写 `bodyLarge`、脚注 `labelSmall` 处写 `bodySmall`。字号仍取
  `ui/theme/Type.kt` 现有角色，**不动全局档位**（那是「字体缩放锁定」的领地）。
  确认 / 操作类弹窗（清缓存、清空课程、删除退出等）按常规档，不跟这条。
- **关闭锁一律走 `rememberCloseLock(totalMs)`**（同文件）：锁住期间确认键置灰、返回与
  点遮罩无效。两个硬性口径：
  1. **用 `SystemClock.elapsedRealtime()`，不要用 `System.currentTimeMillis()`** ——
     后者跟着系统时间走，用户把时间往前调就能把锁瞬间走完；
  2. 计时起点是**组合第一次进入时**，不是宿主算锁的那一刻 —— 弹窗还没上屏就把秒数走掉，
     锁就白设了。
- **弹窗的进出场动画统一走 `ui/common/DialogWindowFade.kt` 的 `DialogWindowFadeEffect`**
  （2026-10-03）：material3 1.3.0 的 `AlertDialog` 内部没有 compose 侧动画、compose 的
  `DialogWindowTheme` 也没配 `windowAnimationStyle`——弹窗开与关都是瞬间出现 / 抽掉
  （用户在快趣开锁 / 还车弹窗上报过「突变跳动」）。**调用点必须放在弹窗窗口自己的组合里
  ——即 `AlertDialog` 某个内容槽（如 `text = { }`）的第一行**；它把 `DialogWindowFade`
  样式（`res/values/dialog_motion.xml`：淡入 + 0.86→1 放大 240ms / 淡出 190ms）挂到
  dialog window 上由 WindowManager 播，内容与背后的压暗一起过渡；退场时窗口表面停在
  最后一帧直到播完，不会"内容先没了、窗再抽掉"。**进、出两段都能播的原因**：副作用落在
  首帧 traversal 里（`SideEffect`），而 enter 动画取样式发生在首帧 HAS_DRAWN 之后；
  弹窗内容里的 `LocalView` 就是 `DialogLayout`（实现 `DialogWindowProvider`）。
  **⚠️ 放 `AlertDialog` 调用外面是死代码（2026-10-08 实测）**：那时 `LocalView` 是页面
  窗口、取不到 dialog window，不会挂上本应用样式——与不调用完全等价（A/B：内容槽内
  `wanim=0x7f…` 本应用样式；外面 = 框架默认 `0x103030a`，与无调用弹窗一致）。
  **快趣出行那 5 处已挪进内容槽（2026-10-14）**；**其余 16 处外置旧写法已于 2026-10-18
  全量移正**（AiChat / WheelPicker / WaterScreen / QzxyScreen / WeekScreen / InboxScreen 等），
  并补齐 8 处从未调用过的（笔记与作业详情的删除/放弃、清空成绩、删除预选、免扰时段）。
  校验方式：DialogWindowFadeEffect() 的下一行若是 AlertDialog( 即为死代码，当前剩余 **0 处**
  （2026-11-06 又抓到一处：`MainActivity.kt` 的 `OnboardingSyncResultDialog` 写在
  composable 体里、`AlertDialog` 之前，已挪进 `text` 槽）。
  **`ui/common` 里那几个自己就是 `AlertDialog` 的实现也要挂**（2026-11-06 补齐
  `CasLoginDialog` / `ImportConfirmDialog` / `LegalDialogs` 两份 / `MonthPicker` /
  `RechargeDisclaimerDialog`）：它们与业务弹窗是同一个窗口，不挂一样是瞬间出现。
  新弹窗一律按「内容槽第一行」写。首启「全部跳过」确认弹窗（`OnboardingScreen`）
  已是正确写法可参照。
  material3 升到 1.4.0（弹窗自带进出场动画）后，调用点可整体删掉。
- **锁时长由宿主算好传入，弹窗不做「是否首次」的判断**：
  - 首启的两份声明（用户须知 / 免责声明）：队列只装「没同意过」的那几份
    （`domain/NoticeConsent.pendingNotices`），所以进队列的必然锁满，锁时长直接取
    `domain/FirstRunNotices.closeLockMs`；
  - **充值免责声明**（`ui/common/RechargeDisclaimerDialog`）：每个充值入口开弹层前都过它，
    首次弹出锁 5 秒（宿主按 `domain/RechargeDisclaimer.closeLockMs` 算），
    「已确认」落库在宿主侧（`DisplayPrefsStore.markRechargeDisclaimerSeen`）。
- **同意/已读要落盘**（`DisplayPrefsStore.markNoticeConsented` / `markRechargeDisclaimerSeen`）：
  落的是**版本号 + 时刻**。只锁秒数不留记录，事后什么都核不出来；版本号则是「改了文案
  要让用户重看」的唯一判据（改文案必须 bump `FirstRunNotices.VERSION`）。
- **「不接受」要有明示出口，且关于页是老安装的确认口**（2026-09-30）：
  1. `NoticeDialog` 的 `declineLabel` / `onDecline` 给「不同意」第二枚按钮（首启队列 =
     「不同意并退出」，宿主 `finishAffinity` 整应用退场，不写同意记录也不写
     `onboarding_seen`——进主界面的唯一路径是同意；锁住期间同样置灰）。不给参数 =
     纯声明查看，不渲染这枚按钮。
  2. 「我的 → 关于」的用户须知弹窗：**关掉（确认键/返回/遮罩都算）即写当前版本同意记录**。
     队列只在引导里弹，引导键已写过的老安装永远见不到队列——不补这个口，关于页的
     「未确认」就永远是死的（2026-09-30 用户报的就是这个）。
  3. `RechargeDisclaimerDialog` 的取消键文案是**「不同意并取消支付」**：明示不接受协议 =
     本次充值作罢、不进充值流程；仍落「已确认」时刻（看过 ≠ 同意，下次充值还会再弹，
     只是不再锁 5 秒）。

## 弹层是比页面高一层的独立窗口

- `ModalBottomSheet` / `AlertDialog` 是**比页面高一层的独立窗口**：页面级提示在它打开时必然被盖住。
  提示要落在弹层里就用 `InlineNoticeRow`（或先关弹层再提示），**不要**指望 Snackbar 穿透；
  加弹层内的异步流程前先确认结果会显示在哪个窗口。

## 字体缩放锁定（「固定字体大小」，默认开）

- 2026-10-09 起全 App 文字按固定倍率 **0.9×** 渲染，不随系统「字体大小」缩放：
  不同机器的字号档位差异会把组件文字挤占（换行、裁切、按钮溢出），锁定保证
  「谁在什么手机上，看到的都是同一套排版」。**0.9× 是观感基准**（真机核定：1.0× 偏大），
  定义在 `domain/FontScalePolicy.LockedScale`，`FontScalePolicyTest` 钉住它；要改想清楚——
  它一动，全 App 字号一起动。
- 落点唯一：`MainActivity.JuwRoot` 的 `ProvideFixedFontScale` 覆盖 `LocalDensity.fontScale`。
  **只覆盖 fontScale**——密度（dp/px）原样透传，图标、间距、命中区、自适应行高不受影响。
  弹层 / 底部弹层 / 下拉菜单同属一棵合成树，自动继承，**不要各自再包一层**。
- 写「取字号」的代码时读组合的 `LocalDensity`（= 当前生效值，与真实渲染同源）；
  **不要读 `resources.configuration.fontScale`**——锁定开启时它与真实渲染脱节。
- 排版表（字号/行高/字重）全角色钉死在 `ui/theme/Type.kt`（数值 = material3 1.3.0
  生效值，含各角色字距）；换 material3 版本前后对一遍现值。改任何一档字号属于观感
  重调——全套布局几何（行高 56dp、骨架行高、网格）按现值调校，别顺手改。
- 开关在「我的 → 通用设置 → 观感与布局」，**即时生效**；关掉 = 完全回到旧行为（跟随系统）。
  网格字号面板的「跟随」槽随锁定态换措辞（锁定「默认」/ 解锁「跟随系统」），
  见 DESIGN §3.2「课表字号」行。
- 边界：桌面小组件 / 系统通知 / 教务等 WebView 内容不归它管（系统渲染或 WebView
  自己的口径，WebView 现状 `textZoom = 100` 保留）。

## 设置页说明的层级口径

- 设置说明分四级，**不许出现第五种写法**：
  1. **分区标题**（`SettingsSection.title`）：名词短语，≤ 6 字；
  2. **分区副标题**（`SettingsSection.subtitle`）：一句话说这组是什么，≤ 20 字，可省；
  3. **行副标题**（`SettingItem` / `SettingSwitchRow` / `SettingChoiceRow` 的 `subtitle`）：
     一句话说「打开或点击后会发生什么」，约 18 个汉字以内；**渲染强制单行**（`SettingsUi` 已统一
     `maxLines = 1` + `Ellipsis`，2026-12-25 用户口径：设置说明控制在一行以内、不得折成两行），
     放不下先精简文案，不要靠省略号藏关键信息；
  4. **分区注记**（`SettingsNote`，`ui/common/SettingsUi.kt`）：每区最多一条，≤ 30 字，
     只放跨行的前提或边界。
- **不再有「说明」型分区**（2026-12-29）：整块只有注记的分区删掉，真正需要保留的边界并进
  所属分区的一条 `SettingsNote`；带项目符号的 `Bullet` 列表与页面私有副本一并删除
  （桌面小组件页原 8 分区 13 条 Bullet → 5 分区 0 条）。长说明只在首次使用的弹层里出现一次。
- **禁止**：行副标题重复标题、写日期 / 历史 / 「别…」、写括注补充；分区副标题写实现细节
  （「两个精确闹钟，不写系统日历」这类）；同一件事在两级里说两遍；实现细节（刷新频率、
  失败保留上次数据、倒计时跳秒）与防御性措辞（「不开也能用」「失败时…」「注意…」）进设置页。
- 免责 / 计费 / 第三方口径不进副标题，走 `FooterDisclaimer`（`ui/common/AppNotice.kt`）。
- 注记的颜色与行距只有 `SettingsNote` 一处定义（0.55 透明度），页面别再手写
  `Text(...)` 自己调透明度——旧代码里有 `0.5f` / `onSurfaceVariant` 两套。
- **设置页外壳只有一处**（2026-12-29）：`ui/common/SettingsScaffold.kt` 的 `SettingsScaffold`
  （滚动 Column）与 `SettingsLazyScaffold`（LazyColumn，如侧栏排序）。内部已含 `AppleEdgePage`、
  16dp 左右边距、12dp 顶距与分区间距、24dp 底距、`spacedBy(12.dp)`、`windowInsets` 与
  `snackbarHost` 透传。新设置页不再自己拼 `AppleEdgePage + Column + appleEdge*Padding`，
  也不用裸 `Scaffold` / `AppTopBar`。
- **行组件只有一套**：`SettingItem`（跳转 / 动作 / 纯展示，可带 `value`、`titleTag`、
  `trailing`）、`SettingSwitchRow`（**整行可点**，role=Switch；开关本体触感由 `AppSwitch` 触发，
  行点击由行自己触发一次）、`SettingChoiceRow`（分段选择）、`SettingsNote`（注记）、
  `PermissionRow`（权限引导）。不再在页面里手写 `AddRow` / `Bullet` / `HideBalanceSwitch` /
  `SidebarSectionHeader` 一类私有副本；需要拖拽手柄等特殊行时保留差异部分，其余沿用
  `settingsRow(leadingInsetDp)` 标记与同一行高网格。
- **苹果风设置项分隔线由 `SettingsSection` / `SettingsRows` 负责**（2026-12-18，2026-12-19 修正）：只有相邻两个「设置行」之间才画 0.5dp `separator`。设置行必须用 `@Composable Modifier.settingsRow(leadingInsetDp)` 标记（`SettingItem` / `SettingSwitchRow` / `SettingChoiceRow` / `PermissionRow` 以及 `ShortcutRow`、`TimeSlotRow`、`SettingValueRow` 已标）；`leadingInsetDp` = 行首文字缩进（有 30dp 图标 + 12dp 间距 = 42dp，无图标 0），线从文字左缘画到内容右缘。说明、注释（`SettingsNote`）、`Spacer`、表单、按钮、预览网格**不标记**，因此不会出线，也会断开相邻关系（夹在说明两侧的行各自不出线）。不要用 `ParentDataModifier` 传标记——Row/Column 会用 `DensityWithConverter` 覆盖 parentData；现行实现是 `SettingsRows` 提供 `LocalSettingsRowRegistry`，行用 `onGloballyPositioned` 上报根坐标，容器按「顶边 + 高度」与直接子项对号后绘制。独立行组（如快趣筛选弹层）用 `SettingsRows(verticalSpacing = …)`；`SettingsSection` 的 `content` 仍不能当 `ColumnScope` 用 `weight`。默认主题未启用该装饰，仍走原无分隔线样式。
- 已按此口径收敛（2026-12-29 设置统一改造）：设置根页（6 节：账号 / 外观与功能 / 课表 /
  提醒与桌面 / 数据与权限 / 关于）、外观与交互、侧栏、课表（合并课表管理）、提醒（合并免扰时段）、
  桌面小组件、日历同步、课表数据、权限与存储、关于与更新（合并条款与声明，支持开发为页内
  卡片入口 → 独立页）、成绩设置、考试设置、通知设置、问渠设置、AI 服务、校园卡设置。
  天气设置页已删（开关并入外观与交互页「今日页」分区）；快捷方式设置已并入「侧栏」设置页
  （开关 + 条目 + 添加 + 重置四个分区，独立页已删）；免扰时段的时段行也用 `SettingItem`
  （时钟图标 + 尾部开关），别再用嵌套 `AppCard`——那样拿不到行间分割线。
  快捷方式条目行 `ShortcutRow` 的缩进与行高已对齐同区设置行（`settingsRow(42)`：30dp 图标槽
  + 12dp 间距；行高 = 48dp 按钮触达区 + 上下 4dp = 56dp），改它时别退回 38 / 6dp。

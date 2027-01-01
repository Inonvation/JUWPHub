# 苹果风液态玻璃底栏 · 参考仓库与实现方案（2026-12-18 定稿）

> 目的：把「像酷安 / iOS 26」这件事沉淀成可复查的资料，后续调参或升级依赖先看这里。
> 当前生效的规格与坑位以 `.agents/rules/nav-window.md` 和代码为准；本文件记录**参考来源、拆解数据、取舍与已否决路线**。

## 1. 设计基准

- **风格母本：Apple iOS 26 的 Liquid Glass**（系统级半透明玻璃材质、悬浮胶囊底栏、选中态像一块可折射的玻璃透镜）。Apple 没有开源实现，Android 端采用社区还原库。
- **直接观感基准：手机上的酷安 16.6.5（`com.coolapk.market`）**。它的底栏就是 iOS 26 风格，而且用户明确要求对照它；选型前先在实际设备上录屏逐帧看、再反查 APK，不再凭 FlClash 或想象自绘。
- **最终落点**：三 Tab（今日 / 课表 / 教务）的苹果风主题底栏，宽度、按下纵向高度、变色范围均按真机观感多轮微调后定稿。

## 2. 参考仓库 / 来源

| 来源 | 版本 / 位置 | 许可 | 用途与备注 |
|------|-------------|------|------------|
| [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) | 默认分支 `kmp`；本仓库移植的是 Maven `io.github.kyant0:backdrop:1.0.6` 的 sources jar：<https://repo1.maven.org/maven2/io/github/kyant0/backdrop/1.0.6/backdrop-1.0.6-sources.jar> | Apache-2.0 | **代码来源**。`backdrop` 负责捕获、RenderEffect 链、AGSL 透镜/色散、高光/阴影；示例 `app/.../catalog/components/LiquidBottomTabs.kt`、`LiquidBottomTab.kt`、`catalog/utils/DampedDragAnimation.kt`、`InteractiveHighlight.kt`、`DragGestureInspector.kt`、`catalog/destinations/BottomTabsContent.kt`、`androidMain/.../BackdropDemoScaffold.kt` 是底栏形态与弹簧参数的蓝本。源码已裁剪移植到 `app/src/main/java/com/kyant/backdrop/`，改动清单见 `third_party/kyant-backdrop/README.md`。 |
| Maven `io.github.kyant0:backdrop` | 1.0.6（vendored 仍在用）/ 2.0.2（新） | Apache-2.0 | 2.0.2 要求 Compose 1.13 / Kotlin 2.4；本项目现为 Compose BOM 2026.12.00（1.13.1）/ Kotlin 2.5.0（见 `AGENTS.md`「工程实况」），但未评估升级 2.0.2，**不要直接升**；新的仿 iOS 主题走 Glasmio 0.1.8。上游示例里的 `io.github.kyant0:shapes`（`Capsule`）也没引，统一用 Compose `RoundedCornerShape(percent = 50)`。 |
| 酷安 16.6.5 `com.coolapk.market`（真机，versionCode 2610162，targetSdk 34） | 本地分析副本 `.tmp/coolapk-base.apk`（未入库）；录屏 `.tmp/coolapk-cap.mp4` | 商业闭源，仅研究交互/视觉，不复制代码 | **观感基准**。dex 字符串显示 `com.coolapk.market.widget.compose.liquid.LiquidBottomNavigationBar` 等类，并在常量里直接写了 `https://github.com/Kyant0/AndroidLiquidGlass`——它是把上游 `backdrop` + catalog 底栏改造成 5 格（首页/数码/中心加号/发现/我的）的官方风格实现。 |
| [concord-net/FlClash](https://github.com/concord-net/FlClash)（子模块 `chen08209/prism_ui` 的 `lib/navigation_dock.dart`、`liquid_glass.dart`、`shaders/liquid_glass.frag`） | 2026-12-18 之前拆过，commit `56c7cded544e94a50071433107fa3757db9b00b3` | 仅参考视觉/交互，**未复制代码**（许可以仓库为准） | 历史参考：62dp 窄胶囊 + 托片 + Flutter AGSL 透镜。它做的是紧凑形态，不是酷安的三格宽形态；本项目已放弃照它自绘。 |
| `base(3).apk` = Lsp-Root 1.1.0 `com.kernelelevate.app.debug` | 本地 `~/Downloads/base(3).apk`，反编译在 `.tmp/ref-apk` | 仅研究，未复制 | 历史参考：miuix Backdrop + Lens/Vibrancy/InnerShadow/CombinedBackdrop 的 Android 实现与 DampedDragAnimation 口径；用来确认 Kyant 这套思路在 Android 可行。 |

> 网络提示：GitHub 受校园网防护/代理状态影响；Maven Central 可直接下 sources jar。需要原文时也可查本地 `.tmp/kyant-maven/src-106`、`.tmp/kyant/`（均为忽略的临时目录，不随仓库交付）。

## 3. 酷安 16.6.5 实测拆解（真机 1080×2400，override density 420 → 2.625 px/dp，411.4dp 宽）

> 下列是**对酷安的对照观测**，不是本项目参数；本项目按三 Tab 与用户手感做了收窄/调高，见 §4。

- 玻璃胶囊：x≈55..1025 → 宽 970px ≈ **369.5dp**（左右各 ≈21dp），高 ≈56dp 本体（含口沿亮线约 153px / 58dp）；内层再缩 4dp → 内容高 **48dp**。
- 五格布局：图标约 **28dp**、标签约 **10sp**、图标与标签间距约 2dp；选中格图标/文字染成强调色（青绿），未选纯白或系统 onSurface。
- 选中托片：静置是一块 **48dp 高、约一格宽的圆角胶囊**，深色下比底栏略亮（半透明）；不显示时不会在透镜外残留旧选中蓝。
- 按下浮起：整块托片变成更高的清透「水滴 / 玻璃泡」——**宽约 295px（≈112dp）、高约 171px（≈65dp）**，上下明显探出胶囊；内部是放大（约 1.2×）并染成强调色的被遮住图标/文字；边缘有折射弯折与彩色色散，顶/底露出导航栏上下边被透镜透射的轮廓；松手弹簧滑到目标并落回托片。
- 玻璃胶囊底色（上游示例口径，酷安观感一致）：深色 `#121212` @40%、浅色 `#FAFAFA` @40%，叠在 `vibrancy + blur(8dp) + lens(24dp, 24dp)` 的玻璃层上。
- 交互：踩在底栏上的手势由上层接管；点另一格/拖动时透镜先浮起滑行，到位才落回；每过一格有轻微触感（`TextHandleMove`）；提交路由后页面才切换。

## 4. 本项目最终方案（已落地，2026-12-18 定稿）

### 4.1 几何与关键常量（`ui/theme/apple/AppleDockGeometry.kt`）

| 项 | 值 | 说明 |
|----|----|------|
| 外边距 `AppleDockOuterHorizontalPaddingDp` | **54dp** | 从酷安 21dp → 36dp → 42dp → 48dp → 54dp（2026-12-19 用户两次要求「长度减小一点 / 再稍微减小一点」）；411dp 手机实际宽 **303.4dp（796.5px）** |
| 最大宽 `AppleDockMaxWidthDp` | **310dp** | 大屏/横屏封顶，`MainActivity` 给 `AppleTabBar` 加 `widthIn(max = 310.dp)` |
| 胶囊高 / 内边距 / 内容高 | **56dp / 4dp / 48dp** | 与酷安本体一致；底部净空 = 56 + 8 + navBarInset |
| 图标 / 标签 / 间距 | **28dp / 10sp / 2dp** | 行高 12sp Medium |
| 选中玻璃静置 | 高 **48dp**、宽 = 一格 `(栏宽−8dp)/3`（411dp 手机上 106.5dp） | 圆角 Capsule（`RoundedCornerShape(percent=50)`）；不是 52/56dp 的整格高 |
| 按下放大 | 宽 ×`AppleDockPressedScale = 78/56 ≈ 1.393`；高 ×`AppleDockPressedHeightScale = 1.46` | 静置 48dp → 按下 **70.08dp**，比 56dp 胶囊上下各探出约 7.04dp。先按同倍 1.393（66.9dp）用户说「可以但高度可调高」；1.65（79.2dp）嫌高收到 1.56（74.88dp）；2026-12-19 用户反馈「悬浮拖动时放大的高度适当降低一点」，收到 **1.46**（仍高于同倍 66.86dp）。宽度仍只乘 1.393 |
| 果冻形变 | `appleDockJellyScaleX/Y(velocity)`：X 1/(1−clamp(v·0.75,±0.2))，Y 1−clamp(v·0.25,±0.2) | v = 位置动画速度 / 10；两轴反向，X ∈ [0.833,1.25]、Y ∈ [0.8,1.2] |
| 拖动时整条底栏轻移 | `AppleDockPanelShiftDp = 4dp` | 按位移占栏宽比例取绝对值经 `EaseOut`，方向随拖动；松手回中 spring(1,300,.5) |

### 4.2 渲染结构（`AppleTabBar.kt`，三层，缺一不可）

1. **玻璃胶囊 + 可见图标行**：`Row` 上 `drawBackdrop(backdrop, Capsule, effects = { vibrancy(); blur(8dp); lens(24dp,24dp) }, layerBlock = { pressProgress 时整体同比放大 1 + 16dp/宽 }, onDrawSurface = { drawRect(containerColor) })`，`height(56.dp).fillMaxWidth().padding(4.dp)`；里面三格 `AppleTabCell`，选中 accent（系统蓝 `AppleStyle.accent`）未选 `onSurface`，160ms `animateColorAsState`。
2. **隐藏的强调色副本（tabsBackdrop）**：同一排图标文字全部 accent 色（`AppleTabCell(animated = false)`，不建三组颜色动画），`Row` `.clearAndSetSemantics{}.alpha(0f).layerBackdrop(tabsBackdrop)` + 自己的 `drawBackdrop`（同 blur/vibrancy，`lens(24dp×pressProgress)`，高光 alpha=pressProgress）；高度仍是**内层 48dp**。它只被 `layerBackdrop(tabsBackdrop)` 录下来给透镜采样——**透镜盖到哪里，哪里的图标文字才在透镜里呈 accent 色并放大 1.2×**（`LocalAppleTabScale` 由 pressProgress 驱动）。
3. **选中玻璃透镜**：最后画（压在真实图标文字之上）。`Box`：`padding(horizontal=4dp)` → `graphicsLayer { translationX = value×tabWidth + panelOffset }` → `drawBackdrop(rememberCombinedBackdrop(page, tabsBackdrop), Capsule, effects = { lens(10dp×p, 14dp×p, chromaticAberration=true) }, highlight = Highlight.Default α=p, shadow = Shadow α=p, innerShadow = InnerShadow(radius=8dp×p, α=p), layerBlock = { scaleX=scaleX·jellyX; scaleY=scaleY·jellyY }, onDrawSurface = { 深色白/浅色黑 10%×(1−p) + 黑 3%×p })` → `.height(48.dp).fillMaxWidth(1f/count)`。`p = dragAnimation.pressProgress`。**按压缩放走 `layerBlock` 的 graphicsLayer，不改布局尺寸**——历史上改成动态 requiredWidth/Height 导致重启/卡死/双高亮，已回滚，别重试没有充分真机验证的改法。
4. **可见图标何时变蓝**：`lensPressed = dragAnimation.pressProgress >= 0.2f`（`derivedStateOf` 只在布尔翻转时触发重组）。按住期间可见三格 `active = index == currentIndex && !lensPressed` → **全部中性色**；只有透镜里的 accent 副本在胶囊范围内透出蓝色。松手 `commitTarget` 把 `currentIndex` 设为目标格，pressProgress 落下后该整格重新亮成 accent。酷安实测同理（按在数码上时首页仍是白色）。

### 4.3 状态与手势（`AppleTabBar.kt` + `AppleDockDrag.kt`）

- `AppleDockDragAnimation` 是无手势的弹簧控制器（源自上游 `DampedDragAnimation`）：
  - 位置 `spring(1, 1000, .001)`；速度 `spring(.5, 300, .01)`；按压进度 `spring(1, 1000, .001)`；按压缩放 X `spring(.6, 250, .001)`、Y `spring(.7, 250, .001)`；release 回到 1f。
  - `press()` 一个协程里并行起 pressProgress/scaleX/scaleY；`release()` 先 `withFrameNanos{}` 再等 `value` 距 `targetValue` 小于全行程 2.5% 才把按压与缩放收回（滑到位才落回，不半路缩）。
  - `updateValue(target)` 按住期间改目标（跟手给连续位置）；`animateToValue(target)` 用 `MutatorMutex` 串行 press→滑→release，只给外部切页与无障碍点击用。
- 指针层是**整条底栏最上层**的透明 `Box(Modifier.matchParentSize().pointerInput(...))`，`awaitEachGesture` + `awaitFirstDown(requireUnconsumed=false, pass=PointerEventPass.Initial)` 后立即 `down.consume()`，后续每个 change 都 `consume()`。**不能只挂在选中玻璃上**：底栏外是层叠抽屉的横向 draggable，不抢消费会拉开侧栏；挂整条也才能从任意格起拖。
  - 按下 x → `appleDockPositionAtX(x, paddingPx, tabWidthPx, count)` → `appleDockTargetIndex` → `dragAnimation.press(); dragAnimation.updateValue(格子)` → 透镜立即浮起并滑向按下的格（点其它格也在按下瞬间起飞，不等松手）。
  - 移动超过 `touchSlop` 后按触点**绝对位置** `updateValue(position)` 连续跟手；圆整目标变化时 `TextHandleMove` 触感；同时 `nudgePanel(deltaX)`（`CoroutineStart.UNDISPATCHED` 的 `offsetAnimation.snapTo`，当帧生效）让整条底栏跟着轻移。
  - 松手/取消：`target=appleDockTargetIndex(dragAnimation.targetValue)` → `updateValue(target)` → `commitTarget(target)`（更新 `currentIndex`、必要时 `latestOnSelect(tabs[target])`）→ `release()` → `settlePanel()`（offset 已为 0 时跳过回中弹簧）。
  - 外部切页（返回栈、通知、侧栏入口）：`LaunchedEffect(selectedIndex)` 若 `currentIndex != selectedIndex` → 更新并 `animateToValue`；自己点按/松手已设过 currentIndex，不重复起动画。
  - 无障碍语义：可见格 `.selectable(selected=…, interactionSource=null, indication=null, role=Role.Tab, onClick={onTabClick(index)})`；`onTabClick` 走 `settlePanel + animateToValue + commitTarget`。隐藏 accent 副本 `clearAndSetSemantics{}` 且无点击节点。
  - `MainActivity.onSelect` 做 `haptics.tap()` + `navController.navigate(...)`；回调一律 `rememberUpdatedState`。
- 禁止退回的旧路线：手写 `AppleLensRenderer`/`AppleLensShader.kt`、FlClash 的 62dp×274dp 窄胶囊 + 托片、`Haze` 负责底栏模糊 + MainActivity `drawWithContent` 手录 `appleLensLayer`/`barBackdropLayer`/capture 开关；这些文件/字段已删除，提到它们的旧注释都是历史。

### 4.4 页面接入（`MainActivity.kt`）

- MainActivity 在 JuwApp 给 Today / Week / JwHub **各建一份** `rememberLayerBackdrop()`，按路由用 `CompositionLocalProvider(LocalAppleBackdrop provides …)` 下发给对应顶层页；底栏 `AppBottomBar` 按当前路由取同一份传给 `AppleTabBar`。**2026-12-18 P3 修正 / 2026-12-19 审查修正**：`Modifier.layerBackdrop` 不挂在 MainActivity 根 Box，而是挂在每个顶层页自己的**正文区**（Today 的 pullToRefresh Box、JwHub 的 LazyColumn、WeekScreen 的正文+背景 Box）；顶栏作为该页捕获层外的兄弟层做 `drawBackdrop`，避免自采样祖先引起 RenderNode 递归栈溢出。三页不能共用同一份：转场时新旧两页同时组合会并发录制，旧页 `onDetach` 还会清空共享的 `layerCoordinates`，底栏/顶栏会丢失模糊捕获。苹果风课表背景图在 WeekScreen 正文捕获层内，默认主题仍由 MainActivity 的 `WeekBackgroundLayer` 绘制。
- 苹果分支 `AppBottomBar`：外层 `Box(fillMaxWidth().navigationBarsPadding().padding(horizontal = AppleDockOuterHorizontalPaddingDp.dp).padding(bottom = AppleDockBottomMarginDp.dp), contentAlignment = Center)`，`AppleTabBar(modifier = Modifier.widthIn(max = AppleDockMaxWidthDp.dp).fillMaxWidth())`。
- `bottomBarClearance` / `bottomReserveDp` 苹果分支 = `AppleDockBarHeightDp(56) + AppleDockBottomMarginDp(8) + navBarInset`。
- 默认主题完全不走这套；`AppBottomBar` 的默认 floating/plain 分支保持原样。

## 5. 性能口径与已做的精简（2026-12-18 收尾）

- 热路径只读状态在最靠近绘制的地方：pressProgress / scale / velocity / panelOffset 都在 `graphicsLayer`、`drawBackdrop`、`derivedStateOf` 的绘制 lambda 里读；不在 `AppleTabBar` 组合体逐帧读动画值。
- `lensPressed` 用 `derivedStateOf` 布尔，只在下压/落下各触发一次可见行重组。
- 隐藏 accent 副本 `AppleTabCell(animated = false)`：三格都不创建 `animateColorAsState` / `LaunchedEffect`，可见行才需要 160ms 颜色过渡。
- `nudgePanel` 用 `CoroutineStart.UNDISPATCHED`：当前触摸事件内同步 `snapTo` 一个 float，不排队到下一轮调度；`settlePanel` offset 已为 0 时不启动回中弹簧（点已选格/静止时少一次协程）。
- `AppleDockDragAnimation` 构造参数只留必要项（`initialValue`/`valueRange`/`pressedScale`/`pressedScaleY`），去掉恒为 1f 的 `initialScale` 与恒为 0.001f 的 `visibilityThreshold`。
- 移植库裁剪死 API：`CanvasBackdrop` / `EmptyBackdrop` / `rememberBackdrop` 删除，`CombinedBackdrop` 只留两层，`ColorFilter` 只留 `vibrancy()`，`RenderEffect` 只留 android 重载，`Highlight` 只留 Default，`Shaders` 去掉 Ambient/Gamma；26 文件约 2298 行 → **23 文件 1963 行（-335 行，约 -15%）**，详见 `third_party/kyant-backdrop/README.md`。
- 不要为「省几行」合并/改写 core 的 `DrawBackdropModifier`/`Lens` 着色器除非重做真机验证；之前的性能事故都来自并发 Animatable 争用和布局尺寸逐帧变化，不是常量/协程数量。

### 5.1 2026-12-18 P0 追加：材质分档与触感接线

- `AppleMaterialTier`（`ui/theme/apple/AppleTokens.kt`）按 SDK、省电模式与低内存把底栏分三档：`Full`（API 33+，保留本节全部玻璃/透镜参数）/ `BlurOnly`（API 31–32，只保留 RenderEffect 模糊与高光，不建隐藏 accent 副本、不跑 lens）/ `Opaque`（API 26–30 或省电/低内存，不录页面背景，96% 不透明胶囊 + 边线 + 实心选中托片，`MainActivity` 不挂页面 `layerBackdrop`）。原因是库本身在 API <31 / <33 会跳过 RenderEffect / lens，不能再裸出 40% 透明底。
- 跨格拖动触感从 `AppleTabBar` 里直接取 `LocalHapticFeedback` 改为 `AppHaptics.dragTick()`（`ui/common/Haptics.kt`，常量仍是 `TEXT_HANDLE_MOVE`），从而受全局「触感反馈」开关控制；单次点击仍只由底栏外层 `onSelect` 触发一次。

### 5.2 2026-12-18 P3 追加：顶层玻璃顶栏共用捕获

- `AppleGlassTopBar`（`ui/theme/apple/AppleTopGlass.kt`）只服务 Today / JwHub 两个顶层页（Week 课表页 2026-12-19 按用户要求恢复原来的 `WeekTopBar`，不再套玻璃顶栏）：未滚动 blur 6dp、tint 20%，滚动后 blur 16dp、tint 84%；不画底部线，`drawBackdrop` 显式传 `highlight = null`、`shadow = null`（默认高光是 0.5dp 白边、默认阴影是下缘暗带，都会像分割线；2026-12-19 用户口径），也没有滚动后的 `collapsedTitle` 小标题，大标题常显；A/B 档 `drawBackdrop + vibrancy + blur`，C 档或 `LocalAppleBackdrop == null` 回退到 `groupedBackground → glassFallback` 不透明底。二级静态页不启用。
- 正文必须滚到顶栏后方：Today 的 `Box.padding(top)` 改为 `LazyColumn(contentPadding.top = topInset)`（只有 Loading/Empty 状态仍在 `TodayCenteredShell` 顶部加 padding）；JwHub 去掉外层 `padding(padding)`，把 top 放进 `LazyColumn.contentPadding`；WeekScreen 恢复 Scaffold topBar 后照原样吃 Scaffold 的 `padding`，不再自算 `topInset`。
- WeekScreen 苹果分支 2026-12-19 按用户要求恢复原来的 `WeekTopBar`（Scaffold topBar，普通布局，不调用 `drawBackdrop`）；为底栏玻璃保留正文+背景的 `Modifier.layerBackdrop(appleBackdrop)`，课表背景图仍画在这层捕获里（MainActivity 的 `WeekBackgroundLayer` 只在默认主题用）。**不要**在该捕获层的子树里放任何 `drawBackdrop`：`LayerBackdropNode` 先 `drawContent()` 再整块录制，子树里再 `drawBackdrop` 会采样到上一帧包含自己的层，模拟器启动即 `Fatal signal 11 / stack overflow`。
- 今日页手绘渐变菜单圆钮已删除，改为 36dp `fillSecondary` 圆底 + 18dp `labelPrimary` 图标，`IconButton` 44dp 触控；保持原文字左缘（padding start 12 + 44 + spacer 6 = 62dp）。

## 6. 真机验证方法与踩过的坑

- 手机在线直接用无线 adb 装 debug 包（`adb install -r app/build/outputs/apk/debug/app-debug.apk`，启动用全限定名 `edu.jxslu.schedule.debug/edu.jxslu.schedule.MainActivity`），不启模拟器。
- 静态验证：`screencap` + 读像素/放大。
- 按住态验证（推荐、确定性高）：在同一条 `adb shell` 里后台起 `input swipe x y x y 4000 & pid=$!; sleep 1.5; screencap -p /sdcard/p.png; wait $pid` 再拉图。`screenrecord` 在 MIUI 上有 ~5s 启动缓冲与透明帧，容易把启动瞬间/桌面透出误判成 bug，别只信它。
- 踩坑记录（详见 `docs/devlog.md` 2026-12-18（一）～（八），本地不入库）：
  1. 自绘 AGSL 透镜与并发 Animatable 互相取消 → 切页后透镜不收回；已用 Mutex 串行 + release 等待阈值解决，最后整库改用 Kyant 后旧类删除。
  2. 透镜 110dp 宽在端格被图形层裁成直边；新库端格靠 `AppleTabBar` 外层不限宽自然溢出，不再手动裁；仍要确认最左/最右气泡不贴边（411dp 下按下宽约 137.2dp、比一格 98.5dp 每侧探出约 19.3dp，仍在 54dp 外边距内、不会出屏）。
  3. 只挂选中玻璃的 pointerInput 不消费 → 拖动拉出侧栏；必须整条底栏最上层 Initial 消费。
  4. `DrawBackdropModifier.onAttach` 在 Compose 1.7 量尺寸前 apply effects → `Size is unspecified` 崩溃；我们在 `updateEffects` 加了 size 守卫（已记入移植改动）。
  5. 按下高度：同倍 1.393=66.86dp 用户嫌矮 → 1.65=79.2dp 嫌高 → 1.56=74.88dp → 2026-12-19 略降为 **1.46=70.08dp** 定稿；宽度：21dp 外边距(369.5dp) 用户嫌长 → 36dp(339.4dp) → 42dp(327.4dp) → 48dp(315.4dp) → 2026-12-19 再收 **54dp(303.4dp)** 定稿。
  6. 曾试图把隐藏 accent 副本改成 56dp、把透镜改为 `requiredWidth/Height` 动态长大以「透出导航栏上下边」→ 真机出现页面透出桌面、透镜停在旧位置、同时两格高亮等严重异常，被用户打回并**全部回滚**；本条只记录为已否决，不要在没有新方案与真机验证前重做。
  7. 隐藏 accent 副本高度 / lens layer 缩放方式 / 按下高度 / 宽度是四个敏感点，改任一项都按第 6 节方法在真机录下静置、按下、拖动、松手四态再交付。

## 7. 文件索引

- 实现：`app/src/main/java/edu/jxslu/schedule/ui/theme/apple/AppleTabBar.kt`、`AppleDockGeometry.kt`、`AppleDockDrag.kt`、`AppleTheme.kt`、`AppleChrome.kt`、`AppleTabFilledIcons.kt`
- 移植库：`app/src/main/java/com/kyant/backdrop/**`（包名保持上游），说明/许可：`third_party/kyant-backdrop/README.md`、`LICENSE`（Apache-2.0）
- 单测：`app/src/test/java/edu/jxslu/schedule/ui/theme/apple/AppleDockGeometryTest.kt`、`ApplePaletteTest.kt`
- 规则与索引：`.agents/rules/nav-window.md`（苹果风底栏章节，含每条硬规则）、`design/03a-ui-shell.md`（苹果风主题行）、本文件、`design/05-meta.md §9`
- 本地分析素材（`.gitignore` 忽略、不交付）：`.tmp/coolapk-base.apk`、`.tmp/coolapk-frames/`、`.tmp/coolapk-cap.mp4`、`.tmp/kyant-maven/src-106/`、`.tmp/kyant/`、`.tmp/v8-*.png`、`.tmp/v9-*.png` 等

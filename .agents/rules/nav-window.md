# 导航 · 窗口 · 二级页

作用域：改 `MainActivity` / `SubpageActivity` 的启动姿势、二级页过渡、悬浮导航栏、课表页背景图的层级时读。规格见 DESIGN §3.1 / §4.21 / §4.22。

**全局约束：`MainActivity` 保持 `standard` + `alwaysRetainTaskState="true"`（manifest 实况），不要改回 `singleTask`。** 历史上存在过 `singleTask` 版本，clearTop 会销毁二级页，2026-09-23 已改回。

## 课表页背景图铺在外层 Scaffold 之下

存储：全局显示偏好 `TimetablePrefs.bgImage*` 五字段，存在 `view_prefs_json` 里（DESIGN §4.21）。

- 课表页背景图（DESIGN §4.21/§4.22）由 **JuwApp 铺在外层 Scaffold 之下**，按
  `currentRoute == Routes.WEEK` 只画课表 Tab，WeekScreen 的 Scaffold 底色设透明让它透出来。
  **不要**把它挪回课表页内部：Scaffold 的 Surface 会 clip 内容，图铺不到状态栏与底栏后面
  （2026-09-22 实测踩过一次）。状态栏与底栏的 inset 归属同样别改回去：外层 Scaffold 的
  `contentWindowInsets` 必须是 0，顶部由各页顶栏自取 `WindowInsets.statusBars`。
  背景图**不进** `notes_img/`（附件清扫会把它当孤儿删掉），只进 `filesDir/schedule_bg/`，
  同时只留一张；选图后的顺序固定为「写新文件 → 写偏好 → 删旧文件」。

## 悬浮导航栏是真悬浮

- 悬浮导航栏（DESIGN §4.22）是**真悬浮**：`NavHost` 不吃 Scaffold 的底栏 padding，页面内容铺到
  窗口底、被胶囊压住；页面靠 `ui/common/BottomBarClearance.kt` 的 `LocalBottomBarClearance`
  把滚动内容的最后一项顶出胶囊。新页面加底部内容时**要带上这个净空**，否则最后一项会被胶囊压住；
  已经带上的有课表网格、今日页列表、左侧栏内容、设置页列表、课表页显示设置面板，
  提示通道 `AppSnackbarHost` 在组件内部统一带（调用点不用管）。
  胶囊底色用 `surfaceContainer`（`surface` 与页面底色同色，会读成一条白底栏）；
  选中态只改图标与文字颜色，不加底色块。
  以上是默认主题的悬浮胶囊；苹果风走 `ui/theme/apple/AppleTabBar.kt` 的宽幅悬浮玻璃底栏
  （对齐酷安 16.6.5 的 iOS 26 风格：整条底栏是 backdrop 玻璃，选中项是一块可按压折射的透镜），不走这条。

## 苹果风底栏：酷安同款 backdrop 液体玻璃（2026-12-18 重写，第三次）

> 参考仓库、酷安 16.6.5 实测拆解、最终参数与已否决路线：见 `design/apple-liquid-dock.md`。

- **参考基准是用户手机上的酷安 16.6.5**（`com.coolapk.market`，包在 `.tmp/coolapk-base.apk`，录屏实测）。其底栏源码线索：`com.coolapk.market.widget.compose.liquid.LiquidBottomNavigationBar`，dex 字符串直接写了上游 `https://github.com/Kyant0/AndroidLiquidGlass`。上游 `backdrop` 库与示例 `LiquidBottomTabs.kt` / `DampedDragAnimation.kt` 已拆解在 `.tmp/kyant-maven/src-106` 与 `.tmp/kyant`。**不要再改回** FlClash 口径的「62dp 窄胶囊 + 托片 + 手写 AppleLensRenderer」旧实现（2026-12-18 前两版，用户明确说“还是屎样全是 bug”）；`AppleLensShader.kt`、旧 `AppleDockGeometry` 的透镜矩形函数、MainActivity 的 `appleHazeState / appleLensLayer / appleLensCapture / appleLensOrigin / barBackdropLayer` 都已删除。若某处编译报这些符号，是别的分支/文档残留，删引用，不要复活旧路径。
- **酷安实测（手机 1080×2400，override density 420 → 2.625 px/dp，411.4dp 宽）**：玻璃胶囊 x=55..1025（宽 970px = 屏宽 − 2×21dp，左右各让 21dp），高约 147px = 56dp；内层标签行再缩 4dp，内容高 48dp；选中玻璃静置宽 = 一格（3 格时 316.25px = 120.3dp，即 `(栏宽 − 8dp)/3`）、高 48dp、圆角胶囊；按下放大 78/56 ≈ 1.393 倍 → 约 167.5×66.9dp，比 56dp 胶囊上下各探出约 5.4dp；图标 28dp、标签约 10sp、图标与标签间距 2dp。**本项目按用户 2026-12-18 多次反馈收窄并调高水滴，2026-12-19 又按「长度减小一点、放大高度降低一点」「长度再稍微减小一点」再收**：`AppleDockOuterHorizontalPaddingDp = 54dp`、`AppleDockMaxWidthDp = 310dp`（`MainActivity` 给 `AppleTabBar` 的 modifier 加 `widthIn(max = 310dp)`）；411dp 手机实际宽 ≈303.4dp（796.5px），三格各 98.5dp。按下时宽度仍 ×`AppleDockPressedScale`（78/56≈1.393），高度单独 ×`AppleDockPressedHeightScale = 1.46`（48dp→70.08dp，比 56dp 胶囊上下各探出约 7.04dp；同倍放大 66.86dp，曾用 1.56=74.88dp 后按用户要求降低）。注意 `pressedScaleY` 只影响纵向 `scaleY`，`pressedScale` 仍管横向宽度与果冻形变。按住期间 `lensPressed = pressProgress >= 0.2f` 时可见行的选中色统一关掉（`active = index == currentIndex && !lensPressed`），旧选中格不再在透镜外保持蓝色；只有透镜采样 `tabsBackdrop` 的强调色副本在胶囊内透出蓝色（酷安实测：按在数码上时首页仍白）。松手落定后 `currentIndex` 整格恢复 accent。上面酷安 21dp / 369.5dp 的实测只作对照留档，不要再照抄回 21dp。参数全在 `AppleDockGeometry.kt`，改前先看 `AppleDockGeometryTest`。
- **库来源与移植口径**：`io.github.kyant0:backdrop:1.0.6` 的 sources jar（Apache-2.0）整包放在 `app/src/main/java/com/kyant/backdrop/`，许可证在 `third_party/kyant-backdrop/LICENSE`。Maven 上的 2.0.2 要 Compose 1.13 / Kotlin 2.4；本项目现已升级到 Compose BOM 2026.12.00（1.13.1）/ Kotlin 2.5.0 / AGP 9.4.1，新的仿 iOS 主题改走 Glasmio 0.1.7（见 AGENTS 工程实况与 `THIRD_PARTY_NOTICES.md`），Kyant Backdrop 1.0.6 vendored 仍保留给未迁移的旧 Apple 组件。对 1.0.6 源码的本地改动只有 5 处（升级/重拷源码时必须重做）：① `LayerRecorder.kt` 的 `context(node)` 改普通参数 `recordLayer(node, layer, …)`（Kotlin 2.1 普通模块不启用 context receivers），`DrawBackdropModifier.kt` / `LayerBackdropModifier.kt` 调用点传 `this@DrawBackdropNode` / `this@LayerBackdropNode`；② `InverseLayerScope.kt` 去掉 Compose 1.7 `GraphicsLayerScope` 没有的 `blendMode` / `colorFilter` override；③ `effects/Lens.kt` 去掉 `com.kyant.shapes.RoundedRectangularShape` 分支（不引 shapes 库，形状统一用 `RoundedCornerShape(percent = 50)`，属于 `CornerBasedShape`）；④ `DrawBackdropModifier.updateEffects()` 开头加 `effectScope.size == Size.Unspecified || width/height <= 0 → return`——Compose 1.7 在 `onAttach` 就 `observeReads { updateEffects() }`，此时 size 未指定，透镜 `cornerRadii` 读 `size.minDimension` 会崩 `IllegalStateException: Size is unspecified`，首次 `draw` 时 `effectScope.update(this)` 尺寸变化会再进一次；⑥ **裁掉未使用的公共 API**（2026-12-18 收尾清理，升级重拷上游源码时要重做）：删 `backdrops/CanvasBackdrop.kt`、`backdrops/EmptyBackdrop.kt`、`backdrops/Backdrop.kt`（rememberBackdrop）；`CombinedBackdrop` 只留两层版本；`ColorFilter.kt` 只留 `vibrancy()`；`RenderEffect.kt` 只留 `android.graphics.RenderEffect` 重载；`HighlightStyle` / `Highlight` 只留 `Default`；`Shaders.kt` 去掉 Ambient / Gamma 着色器。库从 26 个文件约 2298 行降到 23 个文件 1963 行（-335 行，约 -15%），详见 `third_party/kyant-backdrop/README.md`。同轮底栏自身的无损精简：隐藏 accent 副本的 `AppleTabCell(animated = false)` 不再为三格各建 `animateColorAsState`；拖动时 `nudgePanel` 用 `CoroutineStart.UNDISPATCHED` 让面板平移当帧生效，`settlePanel` 在 offset 已为 0 时跳过回中弹簧；`AppleDockDragAnimation` 去掉恒为 1f 的 `initialScale` 与恒为 0.001f 的 `visibilityThreshold` 参数；`appleDockLensCenterX` 只被单测用、已删除。
- **三层结构（`AppleTabBar.kt`，缺一不可）**：
  1. **玻璃胶囊**：`Row` 上 `drawBackdrop(backdrop, shape = Capsule, effects = { vibrancy(); blur(8dp); lens(24dp, 24dp) }, layerBlock = { pressProgress 时整体放大 1 + 16dp/宽 }, onDrawSurface = { drawRect(containerColor) })`，`height(56.dp).fillMaxWidth().padding(4.dp)`；`containerColor` 深色 `#121212@40%`、浅色 `#FAFAFA@40%`（酷安同款）；里面是按权重均分的三格 `AppleTabCell`（图标 28dp + 文字 10sp/12sp Medium，选中 `AppleStyle.accent`、未选中 `onSurface`，颜色 160ms `animateColorAsState`）。
  2. **隐藏的强调色副本**：同一个 `visibleContent` 换成 `accentContent`（全部 active = true，直接是 accent 色），`Row` 上 `.clearAndSetSemantics{}.alpha(0f).layerBackdrop(tabsBackdrop)` 再 `drawBackdrop(backdrop, Capsule, effects = { vibrancy(); blur(8dp); lens(24dp×p, 24dp×p) }, highlight = Highlight.Default.copy(alpha = p), onDrawSurface = containerColor)`，尺寸同玻璃胶囊的内层（高 48dp、横向 padding 4dp）；`LocalAppleTabScale` 让这排内容随 pressProgress 从 1→1.2×。它只被录进 `tabsBackdrop` 给透镜采样：**透镜扫过哪一格，那格在透镜里就是放大的选中色**。注意 `.alpha(0f)` 只是不显示，不能省掉它。
  3. **选中玻璃透镜**：最后画（压在真实图标文字之上）。`Box` 先 `.padding(horizontal = 4.dp)` 再按 `translationX = value × tabWidth + panelOffset` 摆放，尺寸 `height(48.dp).fillMaxWidth(1f / count)`（宽 = 一格）。`drawBackdrop(backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop), shape = Capsule, effects = { lens(10dp×p, 14dp×p, chromaticAberration = true) }, highlight = Highlight.Default.copy(alpha = p), shadow = Shadow(alpha = p), innerShadow = InnerShadow(radius = 8dp×p, alpha = p), layerBlock = { scaleX = dragAnimation.scaleX × jellyX(velocity); scaleY = dragAnimation.scaleY × jellyY(velocity) }, onDrawSurface = { rest 白/黑 10% × (1−p) + 黑 3% × p })`。`p = pressProgress`；`dragAnimation.scaleX` 弹簧目标 `pressedScale`，`dragAnimation.scaleY` 弹簧目标 `pressedScaleY`。这里 `rememberCombinedBackdrop(page, tabsBackdrop)` 是折射能透出导航栏图标与「选中预览」的关键；没有它只会折射页面。
- **页面接入（`MainActivity`）**：`val appleBackdrop = rememberLayerBackdrop()` 在 MainActivity 创建，经 `LocalAppleBackdrop` 下发给顶层页；**捕获只能挂在正文区**（Today 的 pullToRefresh Box / JwHub 的 LazyColumn / WeekScreen 的正文+背景 Box），顶栏必须画在捕获层外的兄弟层里用同一 `appleBackdrop` 做 `drawBackdrop`；三个顶层页各有一份 `LayerBackdrop`（MainActivity 按路由用 `LocalAppleBackdrop` 下发），底栏 `AppBottomBar` 按当前路由取同一份传给 `AppleTabBar`；**不要三页共用一份**（NavHost 淡入淡出时新旧两页同时组合会并发录制，旧页 `onDetach` 还会清空共享的 `layerCoordinates`，玻璃失去捕获）。2026-12-18 模拟器实测：若顶栏放在 `layerBackdrop` 的子树里又 `drawBackdrop` 同一层，会自采样 RenderNode 递归、启动即 `SIGSEGV stack overflow`，不要再搬回根 Box。苹果风 Week 背景图因此移入 WeekScreen 正文捕获层内；默认主题仍由 MainActivity 的 `WeekBackgroundLayer` 绘制。2026-12-19 起 WeekScreen 顶栏恢复普通 `WeekTopBar`（不调用 `drawBackdrop`），可以留在捕获层内；不要在该子树里重新引入任何 `drawBackdrop`。不再用 Haze，不再手动 `GraphicsLayer.record`，不再有 capture 开关 / 坐标对齐 / release 计数。底部净空 `AppleDockBarHeightDp(56) + AppleDockBottomMarginDp(8) + navBarInset`；`AppleDockLayoutHeightDp` / `AppleDockLensOverhangDp` 已不存在，`AppleDockMaxWidthDp = 310dp` 仍在（`widthIn` 封顶用）。外层 `AppBottomBar` 苹果分支：`fillMaxWidth().navigationBarsPadding().padding(horizontal = AppleDockOuterHorizontalPaddingDp.dp).padding(bottom = AppleDockBottomMarginDp.dp)`，`AppleTabBar` 外层用 `Modifier.widthIn(max = AppleDockMaxWidthDp.dp).fillMaxWidth()`：411dp 手机上宽 = min(屏宽 − 2×54dp, 310dp) ≈ 303.4dp；大屏 / 横屏封顶 310dp，避免三格拉得过长。酷安原版左右各 21dp 几乎铺满屏，别放宽回去。
- **手势（2026-12-18 真机踩坑）**：指针层必须挂在**整条底栏最上层**的透明 `Box(Modifier.matchParentSize().pointerInput(...))`，并在 `PointerEventPass.Initial` `awaitFirstDown` 后立即 `down.consume()`、循环里每个 change 都 `consume()`。① 最初把 `pointerInput` 只挂在选中玻璃上且不消费：按住底栏往右慢拖，外层层叠抽屉的横向 draggable 抢走手势，直接拉开侧栏（真机复现）。② 不改回每格 `selectable` 直接响应触摸的写法：选中玻璃盖在图标上，点选中格会先到透镜；统一由这块覆盖层处理最稳，`selectable(interactionSource = null, indication = null, role = Role.Tab, onClick = …)` 只留作无障碍语义（TalkBack 走 `onTabClick`）。
  - 流程：按下 x → `appleDockPositionAtX(x, padding, tabWidth, count)` → `appleDockTargetIndex` 得格子 → `press()` + `updateValue(格子)`（透镜立刻浮起并滑向按下的格，`Animatable` 的目标值切换是幂等的）；移动超过 `viewConfiguration.touchSlop` 后按触点**绝对位置** `updateValue(position)` 连续跟手；圆整目标变化时经 `AppHaptics.dragTick()`（受全局「触感反馈」开关；常量仍为 `TEXT_HANDLE_MOVE`，2026-12-18 P0 从 `LocalHapticFeedback` 迁入），同时 `offsetAnimation.snapTo(offset + deltaX)` 让整条底栏跟着轻移（`panelOffset` 用 `EaseOut`，上限 4dp）。松手/取消：`target = appleDockTargetIndex(dragAnimation.targetValue)` → `updateValue(target)` → `commitTarget(target)`（更新 `currentIndex`、必要时 `latestOnSelect(tabs[target])`）→ `dragAnimation.release()` → `offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))`。
  - `AppleDockDragAnimation`（`AppleDockDrag.kt`）是 Kyant `DampedDragAnimation` 的无手势版：位置 `spring(1, 1000, .001)`、速度 `spring(.5, 300, .01)`、按压进度 `spring(1, 1000, .001)`、缩放 X `spring(.6, 250, .001)` / Y `spring(.7, 250, .001)`；`press()` 起三个并行动画，`release()` 先 `withFrameNanos{}` 再等 `value` 距 `targetValue` 小于全行程 2.5% 才把 pressProgress/scale 收回静置（所以滑行到位后才落下，不会半路缩）。`animateToValue()` 用 `MutatorMutex` 串行 press→滑→release，只给外部切页（`LaunchedEffect(selectedIndex)`）与无障碍点击用；自己触摸路径不要调用它以免和 `updateValue` 抢同一个 `Animatable`。
- **已验证（2026-12-18 真机 Redmi K70，debug 包）**：顶部三格正常显示；点未选中格→玻璃泡飞过去、落下后路由切换；从选中格起拖→透镜放大折射带彩色边、透镜内图标放大并呈 accent 色、整条底栏随拖动轻移；每过一格会触发 `TextHandleMove` 触感（代码已接，手感待用户点验）；从**未选中格**起拖→不再打开侧栏，拖动/落定正常；点已选/未选格、拖动后松手均能收回。录屏帧在 `.tmp/newbar*-cap.mp4`、`.tmp/coolapk-cap.mp4`（酷安对照）。真机仍待用户点验的项目：浅色主题观感、Android 12 及以下无 RuntimeShader 的退化（1.0.6 库在 S 以下不应用 RenderEffect，玻璃只剩页面+表面色，未真机验证）、连续快速乱点后的落点。

### 材质档位与触感（2026-12-18 P0）

- **A/B/C 三档由 `AppleMaterialTier` 决定**（`ui/theme/apple/AppleTokens.kt`）：API 33+ 非省电/低内存为 `Full`（现有 backdrop + blur + lens + 色散，参数不动）；API 31–32 为 `BlurOnly`（RenderEffect 模糊 + 高光，**不执行 AGSL lens**，不建第二层 `tabsBackdrop`）；API 26–30、省电或低内存为 `Opaque`（不挂页面 `layerBackdrop`，底栏用 96% 不透明胶囊 + 1dp 边线 + 实心选中托片，不能继续裸出 40% 透明底）。Kyant 1.0.6 的 `effects/Blur.kt` 在 API <31、`effects/Lens.kt` 在 API <33 本来就直接 return。
- **拖拽刻度触感只走 `AppHaptics.dragTick()`**（`ui/common/Haptics.kt`，TEXT_HANDLE_MOVE），经 `hapticsEnabled` 闸门；不要再在 `AppleTabBar` 里直接取 `LocalHapticFeedback`，否则关掉「触感反馈」后仍会震。`MainActivity` 只在 A/B 档下发 `LocalAppleBackdrop`；三个顶层页的正文区据此挂 `Modifier.layerBackdrop(appleBackdrop)`，C 档不挂捕获。
- **顶层玻璃顶栏（P3）**：`ui/theme/apple/AppleTopGlass.kt::AppleGlassTopBar` 用于 Today / JwHub；颜色/进度动画在绘制层读取。正文顶 padding 必须移到列表 `contentPadding`（Today 的 `LazyColumn(contentPadding.top = topInset)` 等），否则内容无法滚到顶栏下方，或会被顶栏永久盖住。Today/JwHub 的顶栏留在各自 Scaffold 的 topBar 槽位（Scaffold 会把它们画在内容之上），但捕获只挂在内容容器。静态二级页不启用玻璃顶栏。**Week 课表页不使用本组件（2026-12-19 用户要求恢复原来的 WeekTopBar）**：Scaffold topBar 照旧、照原样吃 Scaffold padding，不计算 `topInset`；为底栏捕获仍保留 WeekScreen 正文+背景的 `layerBackdrop`，但该子树里不能放 `drawBackdrop`。顶栏不画底部线，并显式传 `highlight = null` / `shadow = null`：Kyant 默认高光是 0.5dp 白边、默认阴影会在下缘形成暗带，浅色底上看起来就是分割线（2026-12-19 用户口径：今日页顶栏不要分割线）。
- **大标题不收起（2026-12-19 用户口径，撤销 P3 的 inline 标题）**：`AppleGlassTopBar` 不再有 `collapsedTitle`；Today / JwHub 的大标题始终常显、不淡出、不拦截指针。滚动只改变玻璃材质（blur/tint），不要再加回 inline 小标题或标题 alpha 动画。
- **二级页滚动边缘（2026-12-18 细节 6）**：`AppTopBar(scrolled = …)` / `ApplePageTopBar(scrolled = …)` 仅在滚动后于底边画 0.5dp `separator` 细线，不创建 backdrop 捕获；`PageScaffold` 内部自动从 `LazyListState` 的 `firstVisibleItemIndex/firstVisibleItemScrollOffset` 推导并传入；`PageScaffoldColumn` 是静态设置/表单页面，不传 `scrolled`。自行写 Scaffold 的长列表页（收件箱、笔记库、作业库、成绩）已传 `scrolled`。

## 启动页

- **启动页**（2026-09-24，DESIGN §3.3）：左侧栏 → 设置 → 通用 → 启动页，默认今日，
  选项 = 底栏 Tab 集（今日 / 课表 / 教务），存 `DisplayPrefs.startPage`（键 `start_page`）。
  三条别改坏：① 旧版本存下的「生活 / 我的」落回今日页（`domain/StartPage.kt` 的
  `effectivePage`，设置页选中态与 `MainActivity.resolveStartRouteBlocking` 共用同一口径；
  不把存储值改写成今日——以后若恢复入口，旧选择还在）；② **重启生效**，调用点
  `remember { resolveStartRouteBlocking() }` 按窗口读死一次（比悬浮导航栏的进程级
  `floatingNavBarEffective` 细一档），**不要**让 `startDestination` 跟 Flow 变——
  Compose Navigation 会按 `remember(route, startDestination, builder)` 重建整张导航图，
  用户被弹回起点；③ `StartPage` 只带显示名，`StartPage → Routes.*` 的映射留在
  `MainActivity`（路由字符串的唯一来源仍是 `Routes`，别在 domain 里复制字面量）。

## 左侧栏（层叠抽屉，2026-10-20）

- 结构在 `MainActivity` 的 `JuwApp` 里，内容在 `ui/life/SideDrawer.kt`，手势状态在
  `ui/common/StackedDrawerState.kt`。**层级是「主页面在前、侧栏在后」**：
  - 侧栏是 `Box` 里的**静态后层**（300dp 宽、`surfaceContainerLow`、不位移）；
  - 主页面是前层 `Surface`：`translationX = 300dp·p − (1−scale)·宽/2`、`scale = 1 − 0.06·p`、
    圆角与阴影随 `p` 渐显。**位移补的是缩放绕中心少走的那一半**——少了它页面左缘会离侧栏
    差一截；改缩放比例时这条式子要一起改；
  - 根 `Box` 的底色 = 侧栏底色，否则页面缩小后上下露出的留白会是另一种颜色。
- 手势：`Modifier.draggable`（**不要**换回 `detectHorizontalDragGestures`，会和纵向滚动抢手势）
  + 20dp 方向锁 + 32dp 落定阈值 + 临界阻尼弹簧（`StiffnessMediumLow`、无回弹、速度按
  `ω·剩余距离` 封顶）。**`isOpen` 与触感都在动画播完之后才发生**——在松手瞬间翻状态
  会让用户在页面还没动时先震一下（2026-10-20 用户报）。
- 左边缘 ~24dp 是系统返回手势区，从那里起手会直接退出应用（模拟器实测）。应用层绕不开，
  不要把「从屏幕最左起手」写进任何引导文案。
- 侧栏里的 U净 / 胖乖生活 / 趣智校园三张卡是**双命中区**（2026-10-21 用户口径）：
  **行本体直接进对应二级页**（`SubpageScreen.UJING / WATER / QZXY`），**右侧状态 / 余额
  才开入口弹窗**（`UjingEntrySheet` / `WaterEntrySheet` / `QzxyEntrySheet`）；弹窗挂在外壳层
  （侧栏只有 300dp 宽，挂里面会被裁）。U净 无登录 / 无收藏店时右侧不显示状态，
  弹窗入口随之隐藏。侧栏展开时余额静默刷新一轮（60 秒节流，MainActivity），
  U净 空闲摘要单独拉（30 秒节流，SideDrawer）。
- **服务进行中行描边高亮**（2026-10-21）：快趣 / 胖乖 / 趣智 / U净 四行在对应服务进行中
  （骑行或免费计时 / 开水 Working / 用水记账 / 洗烘在案）时，`DrawerRow` 的 `active` 参数
  点亮——主色描边 + 6% 主色底，180ms 过渡（`AppCardDefaults.HighlightTransitionMillis`，
  与 `AppCard.highlighted` 同族）。标记由 `ServiceActiveFlags` 从壳层（MainActivity）传入：
  各真相源与今日页「进行中服务卡」同源（快趣单例 state + 免费计时落盘 / WaterViewModel
  Working / `QzxyWateringStore` / `UjingOrderStore`），**两处展示不另立判据**；侧栏只消费
  布尔，零网络请求。
- **第三方应用的顺序与显示在「设置 → 外观与功能 → 侧栏」**（2026-12-29）：
  `SubpageScreen.SIDEBAR_SETTINGS` → `ui/me/SidebarSettingsScreen.kt`。五张品牌卡
  （快趣 / 胖乖 / 趣智 / U净 / 问渠）的顺序与显隐读 `DisplayPrefsStore.sidebarLayout`
  （`data/prefs/DisplayPrefsStoreSidebar.kt`，键 `sidebar_app_order` / `sidebar_app_hidden`；
  缺省全开、默认顺序）。`SideDrawer` 按 `visible` 循环渲染、隐藏项整行不渲染；一卡通账号
  固定在段首、不参与。拖动排序用 `sh.calvin.reorderable:reorderable:3.1.0`：只有可见卡片包
  `ReorderableItem`，**两区卡片共用 `app.id` 当 item key**（同一张卡跨区移动才播 `animateItem` 位移动画），左侧拖动柄 `draggableHandle`；
  `onMove` 只改本地顺序，松手才 `setSidebarOrder` 落盘一次（一次拖动一个事务）。开关走
  `setSidebarAppVisible`：关 → 隐藏区；开 → 追加到可见区最底部，**不自动滚动**——视口首项就是被开关的卡片时由 `ui/me/SidebarSettingsOrder.kt` 的 `pinnedSidebarIndex` 算新下标、`SideEffect` 里 `requestScrollToItem` 钉回（见 ui-common.md 的 LazyColumn 锚点条目）。默认主题拖动中卡片底色 `surfaceContainerHigh` + 3dp 投影，别改回主色 10% 半透明（在白底上像坏卡）。百宝箱开关也从
  设置根页挪进本页「其他」——侧栏显示开关只有这一个入口，别在根页加回来。
  **快捷方式设置也在这页**（2026-12-29 由独立设置页并入，不再嵌套入口）：`其他` 之后是
  「快捷方式」分区（**在侧栏显示**开关 + 预设 / 自定义条目 + 添加快捷方式）与「重置」分区
  （恢复全部默认），编辑弹层 / 删除 / 重置确认弹窗挂在 `SidebarSettingsScreen` 外层；
  编辑件（`ShortcutRow` / `ShortcutEditSheet` / `ShortcutSettingsViewModel`）在
  `ui/me/ShortcutSettingsUi.kt`。`SubpageScreen.SHORTCUTS` 旧路由指到本页并传 `focusItemId`
  （进页即展开该条目的编辑弹层）。
  **「在侧栏显示」开关（2026-12-30 改名，原「在今日页显示」）真正管侧栏「生活」段的「取快递」行**：
  关掉整行不渲染，两行都关时「生活」段标题也不留（此前该开关没有任何消费方，关掉不生效）。
  两个直达本页的入口：取快递弹窗标题右侧的设置齿轮（`ShortcutSheet.onOpenSettings`）、
  侧栏「江水生活」段头右侧的「编辑」（`DrawerSection(actionLabel/onAction)` ← `onOpenSidebarSettings`）。
- **点普通入口不收侧栏**（2026-10-21 用户口径）：二级页 / 设置是独立窗口，直接盖在侧栏上，
  返回后侧栏仍展开（与设置同一姿势）。`openFromDrawer` 里**不要再调用 `drawer.close()`**：
  先收侧栏再推窗口的叠层动画观感别扭。只有「动作」类出口仍先收：扫一扫、
  充值（选择完由壳层 `RechargeHost` 直接弹对应充值弹层，不再导航到页面）。
- **侧栏身份区（头像 + 姓名 + 班级）可点，进 `STUDENT_INFO`**（2026-10-21）：该入口从
  教务 Tab 的服务列表挪过来；扫一扫是组内独立按钮，不包进这块点击区。
- 充值：选择弹层选完 → `pendingRecharge` → 壳层 `RechargeHost` 直接弹对应充值弹层；
  生活页已删，不再有 `Routes.LIFE` 或页面级充值宿主。

## 设置是独立窗口（2026-10-20）

- `SettingsActivity`（manifest 已注册，竖屏、`adjustResize`），入口是左侧栏左下角齿轮。
  主窗口**没有**「我的」路由了（`Routes.ME` 已删）——此前它作为隐藏路由时，返回栈 /
  状态恢复会和侧栏、底栏互相干扰。
- 设置页里的所有二级入口仍走 `SubpageActivity`，与主窗口同一套。
- 登录失效通知原本落「我的」，现在 `ROUTE_ME` 直接开 `SubpageScreen.ACCOUNTS`
  （那才是这类通知要人处理的地方）。

## 从桌面图标回到 App 要落在离开时那一页

- **从桌面图标回到 App 要落在离开时那一页**（2026-09-23，DESIGN §3.1）：`MainActivity` 保持
  standard + `alwaysRetainTaskState="true"`，**不要**改回 `singleTask`（它 clearTop，会把二级页
  销毁，用户只能落到今日页）。桌面点击时系统会多压一个实例，由 `MainActivity.onCreate` 那条
  「`!isTaskRoot()` + `action=MAIN` + `category=LAUNCHER` → `finish()`」让它不上屏就退出，
  下面那套窗口原样露出——二级页**不重建**，这才是窗口保活。
  `SubpageStack` 只是兜底（某 ROM 真走 clearTop、页面已被销毁时才按链重建），别把它当主路径，
  也**别把记账挂到 `onDestroy`**：clearTop 不走 `finish()`，挂上去记录会被一起清掉。
  通知的 `PendingIntent` 必须指向 MainActivity 跳板（`subpageLaunchIntent`）而不是
  `SubpageActivity`，且带 `NEW_TASK|CLEAR_TASK`；小组件点击同理——`SINGLE_TOP|CLEAR_TOP`
  在 standard 上匹配不上显式 intent，清不掉二级页。
- **通知落点要在 `onCreate` 里同步开二级页，不能走 `pendingSubpages` 队列**（2026-11-06 修）：
  队列由 `JuwApp` 的 `LaunchedEffect` 消费，而它要等首帧组合跑完才执行——用户先看到一帧
  今日页、再滑出二级页。现在 `onCreate` 在 `setContent` 之后直接 `openSubpage(this, request)`，
  主窗口还没走到首帧就被盖住，观感是「点通知直接进目标页」。注意三条：
  ① 同步开了就**不要再写 `pendingSubpages`**（否则会被开两次，靠 `LaunchGate` 兜也不该靠它）；
  ② 刚起引导窗口（`startedOnboarding`）时不叠，那会儿课表还没导入；
  ③ `onNewIntent` 那条路径保持走队列——它是进程活着时的补投，窗口已经可见，动画是对的。
- **走 `EXTRA_ROUTE` 的落点（桌面小组件 / 快捷磁贴 / 登录失效通知）同一套处理**：
  `subpageForRoute(route)` 是 route → 二级页的**唯一映射**，`onCreate`（冷启动同步启动）与
  `JuwApp`（热启动 / 课表 Tab 那条）共用。落二级页的 route 在 `onCreate` 里启动后必须把
  `pendingRoute` 置空，否则 `JuwApp` 会再开一次。加新落点时**只改 `subpageForRoute`**——
  在两处各写一遍 `when` 的话，漏改一处就表现成「冷启动进得去、热启动进不去」。
  `ROUTE_WEEK` / `ROUTE_LIFE` 不是二级页，仍由 `JuwApp` 切 Tab（冷启动会先停在今日页再切过去，
  这是既有行为，未改）。

## 二级页过渡分两套

- **2026-12-25 起是 iOS 式视差转场**（`WindowTransitions.kt` + `res/anim/`，参数依据见 `design/ios27-glass-theme-plan.md` §11）：打开 = 新窗口 `slide_in_right`（100%→0，**240ms**）+ 下方主窗口 `slide_out_left`（0→−30%，240ms）；关闭 = 顶层 `slide_out_right`（0→100%，**200ms**）+ 下方主窗口 `slide_in_from_left`（−30%→0，200ms）。两侧统一用 `res/interpolator/ios_nav_ease.xml`（cubic-bezier(0.32,0.72,0,1)，近似 iOS 非交互临界阻尼弹簧）。**2026-12-25 真机反馈“太慢”后由 340/300ms 收紧到 240/200ms，别再调慢**。API ≤33 的 `overridePendingTransition` 也传两侧资源；`SettingsActivity.start` 已补 `applySubpageOpenTransition`。只做窗口级平移，不改页面组合状态；`stay_still` 现在只用于拉起外部应用期间抑制本窗口过渡（`suppressTransitionsForExternalLaunch`），不要再把它当正常打开/关闭过渡传回去。
- **二级页过渡分两套**（2026-09-23，DESIGN §3.1，实现在 `WindowTransitions.kt`）：
  API 34+ 由窗口自己 `overrideActivityTransition` 声明，API 33 及以下才用 `overridePendingTransition`。
  **34+ 上调旧 API 会把跟手预览关掉**：它是已废弃 API，调了等于声明「未适配」，
  manifest 的 `enableOnBackInvokedCallback` 别改成 `false`（同一件事的声明）。
- **「34+ 窗口声明了就有跟手预览」是错的（2026-11-06 真机推翻）**：Redmi K70 / HyperOS 3 /
  Android 16 上，开发者选项「预测性返回动画」开着、应用侧声明齐全（`enableOnBackInvokedCallback`
  + `OVERRIDE_TRANSITION_CLOSE` + 可 seek 的 `<translate>` + 无任何 `BackHandler` 抢手势），
  **二级页返回仍然既不预览也不跟手**。同机对照课表页显示设置面板（`DisplaySettingsOverlay`
  用 `PredictiveBackHandler`）跟手正常 —— 说明系统**会送 `OnBackProgressed`，只是自己不做
  跨窗口动画**。所以不要再指望 ROM 实现窗口级跟手。
- **二级页的跟手试过 App 自驱，当天回退（2026-11-06）**：`PredictiveBackExitHost` 曾用同一份
  手势进度驱动整页平移（0.28）/缩放/淡出，窗口关闭侧同步静止避免叠两次动画。真机反馈是
  「只往右挪了一点、左边空着」+ 掉帧。**根因是架构性的，不是参数没调好**：二级页在独立的
  **不透明窗口**里，看不到下面那一页，平移只能读成「错位」；整屏 `alpha` 又强制每帧离屏合成。
  **已回退**：`ui/common/PredictiveBackExit.kt` 删除，`SubpageActivity` 与 `WindowTransitions`
  回到纯窗口动画（`slide_out_right`），`enablePredictiveBackTransitions` 恢复无参签名。
  要真跟手只有两条路，都不便宜：窗口 `windowIsTranslucent`（每帧离屏合成，WebView / 输入法 /
  状态栏都要重验），或把二级页并进 MainActivity 的 NavHost（72 个 `SubpageScreen` 分支 +
  9 个 Activity 的返回栈重写）。**再动之前先定这两条之一，别重复做自驱平移。**
- **不动的那一侧要给 `R.anim.stay_still`，不能传 0**（2026-09-26 修）：0 = 「这一侧没有
  动画资源」；静止动画是 0→0 位移，观感与传 0 一致。
- **App 接管了返回的页面没有系统跟手预览**：AndroidX activity 1.9.3 在 API 34+ 会把
  `OnBackPressedDispatcher` 的回调注册成 `OnBackAnimationCallback`（只要该窗口有启用中的
  回调），系统就不再代播跟手动画。所以：页内浮层想要跟手就自己用 `PredictiveBackHandler`
  驱动（`DisplaySettingsOverlay` 已改）；笔记·作业详情（未保存时）、教务导入·成绩单
  （WebView 能后退时）、学工表单、首启引导这些接管返回的页面在接管生效期间没有跟手预览，
  这是平台行为。
- **底栏 Tab 的 NavHost 自带预测性返回，必须显式传 `predictivePopEnterTransition` /
  `predictivePopExitTransition`（2026-12-29 真机修）**：navigation-compose 2.10.2 的 `NavHost`
  用 `SeekableTransitionState` 接系统返回手势的进度，驱动的**不是** `popEnter/popExit`，而是
  这一对；不传就取 `DefaultNavTransitions` 的默认值——进入 `fadeIn(spring(1600))`、
  **退出 `scaleOut(targetScale = 0.7)`（绕屏幕中心缩小、不淡出）**。真机现象：在教务 / 课表页
  按住或滑一下返回，当前页被缩成 0.7 的「悬浮卡」叠在今日页上，底栏还亮着原 Tab
  （`keyevent 4` 不走手势，所以只有手势路径能复现）。`MainActivity` 的 NavHost 现在四个
  参数 + 这一对共六个都传 `tabEnter()` / `tabExit()`，手势进度驱动的就是同一套 180ms 交叉
  淡入淡出。**以后升级 navigation-compose 或新增 NavHost 时先查这两个参数还在不在默认值上。**

## 二级页里拉起外部应用一律走 startActivityOutsideApp

- **二级页里拉起 App 之外的界面（微信扫一扫 / 微信支付 / 浏览器 / 快趣出行 /
  系统设置页…）一律走 `WindowTransitions.startActivityOutsideApp`**，别直接
  `startActivity`（2026-09-26 修「打开微信后页面跳动」）。根因：二级页声明的
  OPEN 过渡 enterAnim（右推入）在**从外部应用回到本窗口**时会被系统当作「被打开」
  的一侧整个重放，页面凭空再滑一次。只有跨 task 的往返才重放，而微信是
  singleTask、永远开不进调用方的 task——此前「Activity context 不设 NEW_TASK 让
  外部应用留在本 task」只救了浏览器，救不了微信，别再把那条注释当修复加回来。
  该出口在拉起前把本窗口的开/关过渡全部临时换成 `stay_still`，返回过渡放完
  （`SubpageActivity.onWindowFocusChanged(true)`）再还原推入/滑出；启动失败
  （未装微信等）会立刻还原，异常原样抛出，调用方的 `ActivityNotFoundException`
  兜底链不受影响。只有 SubpageActivity 参与抑制——MainActivity 没有过渡覆盖，
  **不能**顺手加（会凭空多一套覆盖、哑掉主窗口自己的预测性返回）。
  已收口的调用点：出码页微信扫一扫/快趣出行、一卡通与侧栏充值的
  `launchExternal`、侧栏电费深链、作业详情链接、快捷方式执行（设置页测试
  与今日页共用）、`AppPermissions` 两个系统设置跳转。新增外部拉起前先 grep
  `startActivity(` 确认没绕过这个出口。

- **会拉起外部应用的页面，顶栏 insets 用钉住版 `pinnedStatusBars()`**
  （`ui/common/StableInsets.kt`，2026-09-26 补）：同一报障的另一半根因——跨 task 过渡
  期间系统临时改变状态栏可见状态（HyperOS 过渡、微信扫一扫页沉浸式），本窗口收到
  statusBars 高度**瞬时归零**的 insets，贴实时值让位的顶栏跟着上跳再回落。钉住版只认
  更大的值（状态栏高度在窗口活着期间不会真变小），瞬时归零与回落都不落地；对静态
  派发与 `WindowInsetsAnimation` 动画帧都免疫（它在消费端钉，不是在派发端拦）。
  已接入：出码页、一卡通、缴费账单、作业详情、快捷方式、权限设置、附近单车、
  今日页、侧栏。**新页面顶栏写 `windowInsets` 前先想清楚它会不会拉起外部应用**：
  会就必须传钉住版；M3 `TopAppBar` 的默认 insets 是实时 systemBars，等于没防。
  代价：横屏这类状态栏高度真变小的形态，顶栏保留竖屏让位高度——宁可多让，
  不跟系统栏的瞬时变化跳舞。

## 二级页防连点按目标分槽（LaunchGate，2026-11-05）

- **`ui/common/LaunchGate` 的窗口期是「同一目标」的，不是全局的**：`openSubpage` 用
  `request.screen.name` 当 key，`SettingsActivity.start` 用 `"settings"`。同一个 key 在
  500ms 内只放行第一次（挡双击开出两个相同窗口），**不同 key 连续开窗一律放行**。
- **别把 key 去掉改回全局时刻**：U净「侧栏扫一扫 → 进 U净 页 → 识别成功即跳下单页」是
  **同一秒内的两次不同窗口启动**（进页那次已经把窗口期用掉了），全局时刻会把下单页导航
  静默吞掉——用户看到的是「跳到 U净 页但没识别」，而草稿其实已经开好
  （`UjingScanHandoff` 的交接本身没问题，见 `ujing.md`）。2026-10-22 引入全局时刻，
  2026-11-05 按目标分槽。
- 页面内的业务按钮仍走各自的 busy / 防抖状态，**不要**拿 LaunchGate 替代。

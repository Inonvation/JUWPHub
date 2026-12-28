# 仿 iOS 27 Liquid Glass 主题调研与 JUWPHub 优化方案

> **2026-12-28 更新**：已改走「升级工具链 + 接入 Glasmio 0.1.7」路线（minSdk 31 / compileSdk 37.1 / AGP 9.4.1 / Kotlin 2.5.0 / Compose BOM 2026.12.00）。本文 §1 起的旧结论（minSdk 26 不变、只读参考不接依赖）已被取代，当前口径以 `AGENTS.md`「工程实况」与 `THIRD_PARTY_NOTICES.md` 为准。

> 状态：**已落地（P0–P3）+ 2026-12-25 深化（§11）+ 真机反馈修正（§12）**。2026-12-18 完成；2026-12-25 调整返回钮几何、补交互与转场细节，并按真机反馈提速转场、补液态玻璃与主题风格重启生效；点验项见 §10 末尾、§11、§12。
> 调研日期：2026-12-18。Apple 规范以官方 HIG / WWDC / 支持文档为准；开源项目的版本、LICENSE、Star 数是当日 GitHub 页面或 API 的读数，会变化。
> 边界：保留默认主题；保留现有苹果风底栏已经调好的几何与交互参数；不引入高版本依赖硬升级；`minSdk 26` 不变。

## 1. 结论

JUWPHub 现在有苹果风的**配色和少数组件外壳**，还没有形成一套完整的 iOS 控件语言。最明显的缺口不是颜色，而是：

1. **只有底栏是真正的 Liquid Glass**：顶栏仍是整条不透明底色 + 左对齐标题；内容卡片、按钮、弹层仍是 Material3 的骨架，只换了部分颜色。
2. **控件覆盖不完整**：全 App 直接使用大量 Material3 `Button`、`TextButton`、`ModalBottomSheet`、`AlertDialog`、`Slider`、`Checkbox`、`FilterChip`、`SegmentedButton`；现有苹果风只认真处理了设置分组、卡片、开关配色、公共顶栏和底栏。
3. **交互仍是 Material 的反馈语言**：卡片与设置行还用默认涟漪；玻璃只有底栏的拖拽透镜有弹簧，其余还是全局 Material 的 90/180/220/280ms 缓动。
4. **旧系统上的玻璃没有兜底**：Kyant Backdrop 在 API 31 以下不应用 RenderEffect，在 API 33 以下不应用 AGSL 透镜；底栏却始终使用 40% 底色。API 26–30 上它不是“毛玻璃”，而是一条没有模糊的半透明胶囊。
5. **细节像 iOS 的地方还不够一致**：设置图标底座全是同一种灰；二级页标题左对齐且返回箭头是黑色；大标题只有 24sp 常规字重。这些比“再加一层玻璃”更影响第一眼判断。

**建议方向**：先补齐语义色、排版、按压反馈和核心控件，再把玻璃严格限制在“悬浮的导航与临时控制层”。不要把卡片、设置行、开关都做成玻璃；iOS 27 的重点是可读性、层级和可调清晰度，不是全屏玻璃化。

## 2. Apple 官方口径：iOS 26 到 iOS 27

| 来源 | 官方结论 | 对本项目的含义 |
|---|---|---|
| [Materials · HIG](https://developer.apple.com/design/human-interface-guidelines/materials) | Liquid Glass 是**功能层**材质，用来区分导航/控件与内容层；不要用于内容层。内容层使用标准材质。常规 `regular` 负责可读性；`clear` 只适合与媒体背景叠加且需要压暗层；避免 glass-on-glass。 | 导航栏、底栏可用玻璃；卡片、列表、设置分组保持不透明 grouped surface。弹层不能再叠一层玻璃效果。 |
| [Applying Liquid Glass to custom views](https://developer.apple.com/documentation/swiftui/applying-liquid-glass-to-custom-views) | 自定义玻璃可以交互、合并、形变；但特效容器和效果数量要克制，否则影响渲染性能。 | 一个屏幕只保留一份页面捕获；只有底栏和至多一个顶部玻璃区共享，不能每个开关各自捕获背景。 |
| [WWDC26 Keynote](https://developer.apple.com/videos/play/wwdc2026/101/)、[Meet with Apple · WWDC26](https://developer.apple.com/videos/play/meet-with-apple/277/)；[iOS 27 新功能](https://support.apple.com/guide/iphone/whats-new-in-ios-27-iphfed2c4091/ios) | iOS 27 继续打磨 Liquid Glass：更有效地扩散复杂背景，增强深度与层次，加入更深的边缘和更亮的高光；设置里提供从“极清透”到“完全着色”的滑条；图标更清晰。 | 不能把 iOS 27 理解成“更透明”。默认应更可读；清晰度是用户可调项，不是全局追求透明。 |
| [Toolbars · HIG](https://developer.apple.com/design/human-interface-guidelines/toolbars)、[UINavigationBar](https://developer.apple.com/documentation/uikit/uinavigationbar) | iOS 导航栏优先用大标题，滚动后收成标准标题；导航栏本身透明，按钮由 Liquid Glass 承载；使用标准返回符号，不要自己造返回控件；不要给导航栏涂整块背景。 | 二级页改为 inline 标题、标准返回符号；大标题随滚动收起。玻璃顶栏只在内容确实从其下方滚过时启用。 |
| [Tab bars · HIG](https://developer.apple.com/design/human-interface-guidelines/tab-bars)、[Color · HIG](https://developer.apple.com/design/human-interface-guidelines/color) | Tab bar 悬浮在内容之上，带 Liquid Glass；选中/文案要保证对比度；玻璃本身无色、承接背景颜色，着色只用在对的动作/状态。 | 保留已经做好的三 Tab 玻璃底栏；蓝色只用于选中、返回、链接、主操作等可交互角色，不做全局染色。 |
| [Buttons · HIG](https://developer.apple.com/design/human-interface-guidelines/buttons)、[Toggles · HIG](https://developer.apple.com/design/human-interface-guidelines/toggles) | 按钮命中区至少 44×44pt，必须有按压态；一个页面只保留一两个 prominent 按钮。iOS 的 Switch 默认开启为绿色，且应放在列表行里；不要仅用颜色区分状态。 | 统一 `AppButton`/`AppSwitch`；主操作不超过每组一个；开关保留绿色，不跟蓝色主题漂移；状态要有位置变化或文字/符号辅助。 |
| [Segmented controls · HIG](https://developer.apple.com/design/human-interface-guidelines/segmented-controls)、[Sheets · HIG](https://developer.apple.com/design/human-interface-guidelines/sheets) | 分段控件是一组相关选项，选项数克制；sheet 支持 medium/large detent、grabber、下滑关闭，大任务应改用全屏流程。 | 分段控件改为单一灰底轨道 + 选中白块；底部弹层补 grabber/拖拽/大圆角；长表单不硬塞进小弹窗。 |
| [Typography · HIG](https://developer.apple.com/design/human-interface-guidelines/typography)、[Accessibility · HIG](https://developer.apple.com/design/human-interface-guidelines/accessibility) | iOS 默认正文 17pt、最小 11pt；SF Pro 是系统字体；可用字号、字重、字距和颜色建立层级。触控目标默认 44×44pt；减少动态效果时应收紧弹簧、避免深度/缩放动画；必须有高对比替代。 | 不把 SF Pro 打进 APK；用现有系统无衬线栈，通过字重、对齐、层级和字距接近 iOS。新增组件必须支持大字号、触感关闭和低透明度降级。 |

## 3. 开源项目与仓库横评

| 项目 | 技术 / 许可 | 事实与可用性（2026-12-18 核对） | 本项目怎么用 |
|---|---|---|---|
| [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) | Compose Multiplatform / Apache-2.0 | 约 5.2k Star；`backdrop` 提供背景录制、RenderEffect、AGSL 透镜、色散、高光、阴影。最新 2.0.x 要 Compose 1.13 / Kotlin 2.4；本仓库已移植 1.0.6（23 文件约 1963 行）。 | **继续使用本地 1.0.6**。底栏几何是用户多轮真机调出来的，不动；只补 API 降级和触感接线。升级要等整条工具链升级，不为主题单项硬升。 |
| [NEORUAA/Glasmio](https://github.com/NEORUAA/Glasmio) | Compose / Apache-2.0 | 约 288 Star、0.1.7；主打 iOS 27 Liquid Glass 还原。源码要求 JDK 21、AGP 9.4.1、Kotlin 2.4.21、compileSdk 37.1、minSdk 31；当前项目是 Kotlin 2.1.21 / AGP 8.9.1 / compileSdk 36 / minSdk 26。 | **只读参考，不接依赖**。重点看它的组件几何表、材质分层、sheet 手势和降级策略。它的“1:1”是第三方逆向/采样结果，不是 Apple 官方数值；不能未经真机对照直接抄成项目承诺值。 |
| [ienground/compose-hig](https://github.com/ienground/compose-hig) | Compose Multiplatform / Apache-2.0 | 当前说明要求 Kotlin 2.5.0、Compose 1.13、AGP 9.4.1，Android minSdk 29；覆盖 Button、Switch、Segmented、Grouped List、Sheet 等，并接 backdrop。 | **只读参考**。适合核对组件清单与交互覆盖，例如分段选择拖动、swipe actions、grouped section 的层次；依赖门槛不匹配。 |
| [compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix) | Compose / Apache-2.0 | 约 2k Star；main 当前已用 Kotlin 2.5.0 / AGP 9.5.3；是澎湃/MIUIX 风格，不是 iOS 风格。 | **不作视觉基准**。只参考其 `miuix-glass`、`miuix-blur`、`miuix-squircle` 的模块拆分和 API 组织。 |
| [QWEA0/Liquid-Glass-Android](https://github.com/QWEA0/Liquid-Glass-Android) | Android View / MIT | 约 415 Star、API 24+；AGSL 完整折射需 API 33+，低版本有 C++/NEON 或降级。主要为 XML/View 体系，无 Compose。 | **只读参考降级思路**：高对比用不透明材质、尊重移除动画、省电模式降级。不能塞进当前 Compose 树。 |
| [chen08209/prism_ui](https://github.com/chen08209/prism_ui) | Flutter / GPL-3.0 | 约 147 Star、0.1.3；提供 iOS 风格组件、LiquidGlass、页面过渡等。 | **不复制代码，不引依赖**：栈不同，且 GPL-3.0 与本项目许可边界要避开。视觉术语可在确认许可后另行评估，当前不进入实现。 |

### 3.1 从这些项目里值得吸收的做法

- **Glasmio 的分层与组件覆盖**：它把 material、controls、lists、navigation、motion 分开处理，而不是只换 ColorScheme；本项目的 P1/P2 应按控件职责推进。
- **Compose-HIG 的交互清单**：Segmented 支持跟随手指的弹簧选中；Grouped section 支持 inset/plain；Sheet 支持 detent；这些是“像 iOS”的重要来源。
- **QWEA0 的可访问性兜底**：高对比或省电时自动切换不透明材质；这比在旧 Android 设备上硬算模糊可靠。
- **Kyant 的薄底座**：保留只有 5 处适配的 vendored 库，材料层不要继续膨胀；组件表现自己实现。

## 4. JUWPHub 现状审计

| 区域 | 代码证据 | 现有观感 | 差距 / 风险 |
|---|---|---|---|
| 主题与颜色 | `ui/theme/apple/AppleTheme.kt:31-68` | 中性石墨 `primary`、系统蓝 `AppleStyle.accent`、开关绿；22dp 卡片圆角；沿用 `JuwTypography`。 | 只有 `accent/positive/CardShape` 三个语义，其他颜色散落在组件里；`primary` 保持中性本身没错，但不能拿它代替交互 tint。 |
| 顶栏 | `AppleChrome.kt:45-62`；`TodayScreen.kt:616-685` | 二级页 44dp 整条底色、标题左对齐、返回箭头黑色；今日页 24sp 常规字重；菜单圆钮手绘渐变。 | 与 iOS 26/27 的 inline 居中标题、蓝色标准返回、大标题滚动收起差异大；今日页手绘渐变不是真材质，且只在局部出现。 |
| 底栏 | `AppleTabBar.kt` | 已有真实 backdrop、vibrancy、blur、lens、拖拽、高光/内阴影；参数为本机多轮调定。 | 是当前唯一真正用 `drawBackdrop` 的组件；API <33 没有透镜、<31 没有 RenderEffect，但容器仍是 40% 透明。拖拽触感走 `LocalHapticFeedback`（约 423–426 行），绕过全局“触感反馈”开关。 |
| 卡片 | `AppCard.kt:93-163`；`SettingsUi.kt:96-129`；`InboxTodayCard.kt:111-116` | 苹果风改为无描边、无阴影 22dp grouped surface；高亮时蓝描边。 | 点击仍用 `combinedClickable` 默认涟漪；`TimetableManageScreen`、`OnboardingScreen`、`PayCodeScreen`、`RidePanels` 等仍硬编码 14dp 圆角，只有部分页面被苹果风接管。 |
| 设置分组与行 | `SettingsUi.kt:84-130`、`283-308`、`409-436` | 标题移到卡外，白卡 22dp，行高 56dp；图标底座统一灰色；分段控件仍是 M3。 | 分组结构对了；行按压和分段控件还是 Material；全部灰色图标底座削弱了 iOS 设置页的识别度。 |
| 开关 | `AppSwitch.kt:35-61` | 仅重设 M3 `Switch` 的颜色：开绿、关灰、白拇指。 | 仍是 M3 尺寸与状态层/涟漪，没有跟手拖拽、按压延展或 iOS 27 的轻玻璃动态；只是“iOS 配色开关”。 |
| 其余控件 | 全仓检索可见大量直接调用 M3 控件 | 多数页面仍是 M3 形态。 | `AlertDialog`、`ModalBottomSheet`、`Checkbox`、`RadioButton`、`Slider`、`FilterChip`、`SegmentedButton`、`Button/OutlinedButton/TextButton` 没有统一苹果分支；这是“局部换皮感”的主要原因。 |
| 动效 | `ui/theme/Motion.kt`、`AppleTabBar.kt` | 全局为 Material 的 90/180/220/280ms 四档缓动；底栏和拖动透镜使用弹簧。 | 除底栏外，控件没有苹果风的选择/按压弹性；也没有对接 `Motion` 之外的 iOS 类动效 token。 |
| 字体 | `ui/theme/Type.kt` | 全 App 系统无衬线、显式钉住全部角色；不内置字体；默认 0.9× 字号锁定。 | iOS 的层级差距来自标题字重/对齐与截断处理，不能靠全局放大字号弥补；2026-12-17 已因文字发胀回退过 AppleTypography，不能重演。 |

### 4.1 审计结论

- **可保留**：中性色体系、系统蓝/绿角色、22dp grouped card、inset grouped 设置结构、现有玻璃底栏全部参数、现有 `Motion` 四档（默认主题不动）。
- **先修**：旧系统材质降级、拖拽触感开关、颜色/圆角散落、无统一按压反馈。
- **重点改**：顶栏、开关、分段控件、按钮、设置图标、底部弹层与弹窗。
- **最后加**：顶层页面玻璃导航与滚动边缘效果；如果性能或可读性不过关，宁可只保留底栏玻璃。

## 5. 目标设计规格

> 以下尺寸是本项目的**实现目标与起步值**，不是 Apple 公布的硬规格。除颜色与命中区外，都需要真机点验后收口。

### 5.1 颜色语义

| Token | 浅色 | 深色 | 用途 |
|---|---|---|---|
| `groupedBackground` | `#F2F2F7` | `#000000` | 页面底色 |
| `secondaryGroupedBackground` | `#FFFFFF` | `#1C1C1E` | 设置分组、普通内容卡片 |
| `raisedSurface` | `#FFFFFF` | `#2C2C2E` | 卡片内浮层、弹出菜单、抬高一层的容器 |
| `fillPrimary` | `#787880` @16% | `#787880` @32% | 分段控件轨道、输入底色、次要控件底 |
| `fillSecondary` | `#787880` @12% | `#787880` @24% | 图标底座、chip 未选底 |
| `labelPrimary` | `#000000` | `#FFFFFF` | 正文、标题 |
| `labelSecondary` | `#3C3C43` @60% | `#EBEBF5` @60% | 说明、组标题、箭头 |
| `labelTertiary` | `#3C3C43` @30% | `#EBEBF5` @30% | 仅装饰性信息，不承载关键动作 |
| `separator` | `#3C3C43` @29% | `#545458` @65% | 列表/卡片内细线 |
| `tint` | `#007AFF` | `#0A84FF` | 返回箭头、链接、主按钮、选中/焦点；可交互角色的蓝 |
| `switchOn` | `#34C759` | `#30D158` | 开关开启，固定语义绿 |
| `warning` | `#FF9500` | `#FF9F0A` | 警告 |
| `destructive` | `#FF3B30` | `#FF453A` | 删除、破坏性动作 |
| `pressedOverlay` | `#000000` @6% | `#FFFFFF` @8% | 行/按钮按下一刻的覆盖层 |

规则：

1. **不把 `MaterialTheme.colorScheme.primary` 改成蓝**。当前 `ApplePaletteTest` 钉住 primary 为中性色；全仓大量业务文字/图标读 primary，改它会大面积染色。新增明确的 `tint` token，只给交互角色。旧页面未迁移前继续读中性 primary，迁移一个页面改一个页面。
2. **蓝色只用于可操作与选中**：返回箭头、文本链接、主按钮、选中 chip、焦点描边。标题、正文、内容图标保持黑白灰。当前返回箭头是黑色、开关行仍是灰，这会让交互层级偏弱。
3. **设置图标恢复语义彩色**：iOS 设置页的识别度很大来自行首彩色图标。把 `SettingsIconBadge` 扩展到 30dp、8dp 圆角、白色符号、系统色底；只用于设置/工具入口，每个功能选一个语义色（如外观蓝、提醒橙、电量绿、数据操作红、关于灰），不对所有图标随机上色，也不染内容卡片。
4. **课程色继续只做身份标识**：课表/今日页用课程色左缘条或小面积色标，不对整卡铺彩色；当前焦点态 `primary` 12% 在苹果风下只是灰混白，建议换成 `tint` 6–8% 或 `raisedSurface`。
5. **对比度**：正文与关键图标按 WCAG AA 至少 4.5:1（大号字/粗体 3:1）；`labelSecondary` 只能做辅助说明，`labelTertiary` 不承载唯一信息。增加高对比档时再算对应色值。

### 5.2 字体、间距与形状

| 角色 | 目标 | 说明 |
|---|---|---|
| 顶层大标题 | 30sp / Bold / 行高 36 | 中文两字标题的折中值；不要照搬 34pt 导致「今日」在状态栏下过大。滚动后收成 inline 标题。 |
| 二级页 inline 标题 | 17sp / SemiBold / 行高 22 / 居中 | 当前 16sp 左对齐；先检查 7–9 字长标题在 360dp 屏不截断。 |
| 分组小标题 | 12sp / SemiBold / `labelSecondary` | 保留现有 12sp 字号，只改位置、字重与颜色，避免增加行高。 |
| 行标题 / 说明 | 保持 16sp / 12sp | 不全局放大；之前放大已被用户反馈“文字发胀”并回退。 |
| 按钮 | 16sp / SemiBold | 与正文同级，不靠超大字号做层级。 |
| Tab 标签 | 10sp / Medium | 保持现有底栏参数。 |
| 中文字距 | 0；不使用 M3 label 的 0.5sp | 当前 `labelMedium.labelSpacing=0.5sp` 对中文偏松；只在苹果风排版样式里重置为 0。 |

- 字体仍用 `FontFamily.SansSerif` 系统栈，不打包 SF Pro：Apple 字体许可面向 Apple 平台设计使用，APK 内置还会增加包体；用字重、居中/左对齐和行高接近 iOS 的层级。
- 间距：页面左右 16dp；卡片内 16dp；设置单行保持 56dp 下限（不要为了照搬 52dp 压掉中文两行说明）；卡片间隔 10–12dp；设置大组之间 24dp（新组件采用；旧页面不强制一次性改）。
- 形状：内容卡片 22dp；弹层顶角 38dp；弹窗 34dp；分段内块/输入框 10–12dp；按钮胶囊。连续曲率可作后续优化，但当前不为此新增形状库；先把层级、间距、对齐做对。

### 5.3 关键组件

| 组件 | 现在 | 目标苹果风样式 | 备注 |
|---|---|---|---|
| **玻璃底栏** | 真 backdrop + 透镜，已调好 | 保留现有宽 303.4dp、高 56dp、按下纵向 1.46、拖拽果冻感；只补降级和触感接线 | 不在本次重调参数。 |
| **二级页顶栏** | 44dp 实色整条，左对齐，黑返回 | 透明/分组底；标题 17sp SemiBold 居中；返回用标准左 chevron 并染 `tint`，不额外写「返回」二字；右侧动作保持符号，主操作才 prominent | 静态页先做到位置/颜色/字号正确；玻璃滚动边缘放 P3。 |
| **顶层大标题** | 24sp 常规，顶栏整条实色 | 30sp Bold 左对齐；向下滚动收成居中 inline 标题；大标题下日期/天气行与标题左缘对齐 | 今日/课表/教务三页统一；不要改页面内容信息。 |
| **内容卡片** | 22dp grouped，点击有 M3 涟漪；部分页硬编码 14dp | 保持不透明白/深灰卡，22dp；按压时叠 `pressedOverlay` 不播涟漪；高亮时 1.5dp `tint` 描边 + 轻微 tint 底 | 绝不做玻璃卡片；全仓通过 token 消除 14dp 例外。 |
| **设置分组/行** | 分组正确；图标全灰；行点击涟漪 | 保留卡在灰底上的 inset grouped；组标题在卡外；行高 56dp；图标 30dp 彩色语义底座；行内分隔线仅长组使用且从文字左缘起；整行按压缩放/变色不涟漪 | 少于 5 行的组可不用分隔线；右侧箭头小而浅。 |
| **开关** | M3 Switch 换颜色 | 自绘轨道约 60×30dp、白色拇指约 26dp、可视内缩 2dp；开启 `switchOn`、关闭 `fillSecondary`；拖动中拇指跟手并轻微放大，松手弹簧归位；外扩到 ≥48dp 触控区 | 内容卡里的开关**不接 backdrop**，用实心/轻阴影近似 iOS 27 的轻量动感；否则每个开关都录背景会掉帧。 |
| **分段控件** | M3 SegmentedButton 行，隐藏对勾但仍有边框/分段块 | 单一 `fillPrimary` 胶囊轨道高 36dp，内缩 2dp；选中块白底/深色 `raisedSurface`、高约 30dp、10dp 圆角、极轻阴影；未选透明；无竖线、无对勾；标签 13sp，选中 Medium | P1 先做外观和弹簧选中；P2 再加拖动跨段。 |
| **按钮** | M3 默认 pill，主色变成石墨灰 | 三类：primary 实心 `tint` 胶囊白字 44–50dp；secondary `tint` 12% 底 + `tint` 字，无描边；tertiary 仅 `tint` 文字。按压叠 `pressedOverlay`，主按钮可 0.98 缩放。每组最多一个 primary。破坏性动作用 `destructive` 红字，不用红色实心大按钮。 | 多数场景不要玻璃主按钮；只有位于导航浮层内才考虑。 |
| **底部弹层** | M3 ModalBottomSheet 默认 28dp 顶角/样式 | 顶角 38dp；可拉伸时显示 36×5dp 小 grabber；背景用不透明 `secondaryGroupedBackground`，**不叠玻璃**；默认仅大高度，确需半屏才加 medium（起步按可用高度约 56%）；拖动跟手、带速度吸附和橡皮筋边界 | 保留 IME 处理与现有 `ImeAwareModalBottomSheet` 的键盘关闭时序；不要动输入法行为。 |
| **弹窗** | M3 AlertDialog，宽且材质重 | 简单确认用 300dp 级宽度、34dp 圆角、居中；按钮上下排列，破坏性红色、取消 SemiBold 蓝；背景高不透明度加遮罩 | 复杂表单/长文案不要硬套 alert，改走全高 sheet 或二级页；只迁移短确认框。 |
| **Checkbox / Radio** | M3 方形/圆点窄 | 自绘 22dp 圆形；未选 1.5dp `separator` 描边，选中 `tint` 填充 + 白色勾/点；≥44dp 命中区；无涟漪 | 保留语义与整行点击；不要只染 M3 图标色。 |
| **Slider** | M3 大圆点 + 刻度/色块 | 轨道 4dp 圆角；已选 `tint`；未选 `fillPrimary`；滑钮 28dp 白色带轻阴影，按下轻放大；≥44dp 触控区 | 金额/阈值类数字显示保留。 |
| **Chip / 筛选** | M3 FilterChip/AssistChip | 首选把互斥筛选项改成 `AppleSegmentedControl`；多选/快捷筛选改胶囊按钮：高 32dp，未选 `fillSecondary` + `labelPrimary`，选中 `tint` 12% 底 + `tint` 字；不使用玻璃 | 不要保留 M3 对勾 + 边框那套。 |
| **提示卡 Snackbar** | 14dp 描边卡，Info 图标读中性 primary | 苹果风分支改 20–24dp 圆角、无描边、`raisedSurface` + 轻阴影；正文保持可读；操作文字用 `tint`；保留现有的替换旧提示/不顶掉带动作提示规则 | 不把提示卡变玻璃，避免和底栏叠层。 |

### 5.4 动效

默认主题继续用 `Motion` 的 90/180/220/280ms 四档；只给苹果风组件增加一组 `AppleMotion`，不要粗暴改全局 `Motion`。

| 场景 | 起步参数 | 要求 |
|---|---|---|
| 按压/高亮进入 | 90ms 线性/标准缓动 | 触指落下当帧出现，不等抬手；只变底色/描边，不涟漪。 |
| 按压释放 | 160ms decelerate | 无回弹；避免列表快速滚动时整行抖动。 |
| 开关/分段选择 | spring response ≈ 0.28s，ζ≈0.85 | 小幅过冲；拖动中跟手时用位置追踪，松手才估速度吸附。 |
| 底栏透镜 | 保留 `AppleDockDragAnimation` 现有 1000/300 等弹簧 | 已真机验证；本次不调整。 |
| Sheet 打开/收起 | 起始 response ≈ 0.40–0.45s、ζ≈0.95–1.0；交互关闭跟手，高速甩动用更低阻尼 | 手指未松开时不能等固定时长；不能在动画中阻塞点击。 |
| 页面跳转 | 保持现有 `tabEnter/tabExit` 与 Android 预测式返回 | 不伪造 iOS 边缘滑动返回：会与抽屉手势、系统返回冲突。 |
| 减少动画 | 系统动画缩放为 0 时所有 `AppleMotion` 直接到终态；无透镜缩放、无果冻形变 | `rememberAnimationsEnabled()` 目前只用于无限循环动画，新组件需显式接入。 |

### 5.5 材质分级与降级

| 档位 | 条件 | 呈现 | 启用范围 |
|---|---|---|---|
| A：完整玻璃 | API 33+，非省电/低内存，非“降低透明度” | backdrop + vibrancy + blur 8dp + lens 24dp；底栏继续现有参数；允许高光/内阴影 | 底栏必须；顶部玻璃栏最多再加 1 处，共享同一页面 backdrop。 |
| B：模糊无折射 | API 31–32 | RenderEffect blur + vibrancy + 高光/描边；无 AGSL 透镜/色散；选中块用实色 10% 浅色或黑半透明 | 底栏与顶部玻璃；交互滑条/弹簧保留，但不做折射。 |
| C：不透明磨砂替代 | API 26–30、省电模式、低内存、高对比或用户开启降低透明度 | 不创建页面捕获；底色用 94–96% 不透明 `#FAFAFA/#1C1C1E` + 1px 边线 + 轻阴影；选中块实心滑动 | 任何玻璃位置都退到这一档；不能再出现“40% 透明但无模糊”。 |

- **当前库的行为**：`effects/Blur.kt:14` 在 API <31 直接返回；`effects/Lens.kt:21` 在 API <33 直接返回；因此 C 档必须由我们给 `containerColor` 换高强度不透明值，不能交给库。
- 每屏只允许一个 `Modifier.layerBackdrop` 捕获；用 `AppleGlassScope` 或等价状态标记“本屏是否有玻璃”，无玻璃页面不录图层。避免在列表每项上挂 `drawBackdrop`。

### 5.6 交互、触感与无障碍

- **按压**：卡片、设置行、按钮按 `InteractiveLayer` 实现，统一“当帧高亮 + 轻触感”；Apple 模式下关闭默认 ripple。不能因为去掉涟漪就没有反馈。
- **触感**：保留 `AppHaptics` 作为唯一入口。拖动 tab 的刻度感继续用合适档位，但**必须先检查 `hapticsEnabled`**，改掉 `AppleTabBar.kt:423-426` 直接调 `LocalHapticFeedback` 的绕过；同一次点击不重复震。失败动作不震的现有口径保留。
- **Sheet 手势**：grabber/头部区域下滑关闭；内容滚动到顶部时才允许继续拖 sheet；释放按当前位置与速度吸附到最近 detent；不改变 IME 弹起时“先收键盘再关弹层”的规则。
- **可访问性**：所有自绘控件保留 `Role`、`selected/checked`、`contentDescription` 和至少 44dp 行/48dp 触控；开关/滑块必须支持 TalkBack 的 set progress/click；不含仅靠颜色的状态；大字号未锁定时行高随内容增长，不强制单行截断说明文字。
- **降低透明度**：Android 没有与 iOS 等价的系统开关。第一版不冒充跟随系统；材质 C 档由 API/省电自动触发，若需要用户控制，再在「外观与交互」加单一“降低透明度”项，默认关。

## 6. 分阶段优化方案

### P0 · 基础修复与令牌层（先做，仍以不改变默认主题为前提）

1. 在 `ui/theme/apple/` 建立 `AppleTokens`（颜色角色、字号角色、圆角、材质档位、触感/动效入口），由 `AppleTheme` 通过 CompositionLocal 提供。先把 `AppleStyle` 里散落的 accent/positive/CardShape 和 Today 菜单、Switch、TabBar 中硬编码的颜色迁入；**不改 `MaterialTheme.colorScheme.primary` 的中性合同**。
2. 增加 `AppleMaterialTier`：按 SDK、省电/低内存、降低透明度解析；AppleTabBar 在 C 档使用 94–96% 不透明底并跳过非必要的镜片绘制，B 档无透镜；A 档保持现状。确认没有任何页面只因为 SDK 低就崩溃或失去可读性。
3. 将 AppleTabBar 拖动触感接入 `AppHaptics` 总开关；清理同一操作的重复触感。
4. 把现有单测 `ApplePaletteTest`、`AppleDockGeometryTest` 作为回归线；新增 token 角色/材质档位测试（如 C 档不透明 alpha、tint/neutral 不互相污染）。本轮不动已验收的底栏几何参数。

**验收**：默认主题视觉与行为不变；苹果风颜色/圆角来源可追溯；API 26/30/31/33 模拟或真机的底栏文字都清晰；触感总开关能关掉拖拽触感；`testDebugUnitTest` 与 `assembleDebug` 通过。

### P1 · 第一眼就成立的页面骨架与高频控件

1. **TopBar**：二级页改居中 17sp SemiBold；返回 chevron 用 `tint`；顶层三页统一 30sp Bold 大标题与日期/天气行；先把背景保持不透明分组底，避免一上来就做整屏捕获。
2. **设置分组/行**：`SettingsIconBadge` 支持语义色；行高保持 56dp；行/卡片按压缩放去涟漪；长组加上从文字左缘起的内缩分隔线；组间距/标题样式走 token。
3. **控件**：实现并接入 `AppleSwitch`、`AppleSegmentedControl`、`AppleButton`（primary/secondary/tertiary）、`AppPressable`。优先迁移：外观与交互、设置首页、常用确认/设置区域。
4. **卡片统一**：将 `TimetableManageScreen`、`OnboardingScreen`、`PayCodeScreen`、`RidePanels` 等硬编码 14dp 的卡片改读 token；苹果风下 22dp，默认主题保持 14dp。对卡片内容过密、22dp 会挤压的页面允许显式例外，但要有注释。
5. **Snackbar**：给 `AppNoticeCard` 加苹果风分支（20–24dp 圆角/无描边/轻投影/蓝操作字），保持现有提示替换队列逻辑不动。

**验收**：仅切换主题，今日页/设置首页/二级页在 360dp 与 411dp 下都呈现同一套“居中标题、蓝返回、灰底分组、彩色设置图标、无涟漪按压”；开关与分段不再有 M3 形状；默认主题截图不受影响；无文本截断新增。

### P2 · 浮层、次级控件与动效

1. **浮层**：`AppBottomSheet`（统一包装 `ModalBottomSheet` / `ImeAwareModalBottomSheet`）与 `AppAlertDialog`；先迁移公共 `ConfirmDialog`、常用选择弹层、`CourseDetailSheet` 等高频入口，再逐步替换全仓；复杂表单保留原结构，只换外观。
2. **控件补齐**：`AppleCheckbox`、`AppleRadio`、`AppleSlider`、胶囊化 Chip；把互斥的 `SegmentedButton` 批量替换为 `AppleSegmentedControl`；输入框外壳改 12dp 填充底 + `tint` 焦点描边，不重写输入法。
3. **动效**：加入 `AppleMotion` token 与开关/分段/Sheet 的弹簧/跟手行为；关闭动画时直接终态。不要做 iOS 边缘返回。
4. **可访问性**：为自绘控件补齐 semantics 与 44dp 命中区；未锁定字体时大字号检查；新增“降低透明度”只有在自动降级仍不够时再做。

**验收**：底部弹层拖动、键盘/IME 收起、返回键关闭与无障碍点击都正常；按钮/弹层/选择控件在浅色、深色、字号 1.0/1.3× 下无裁切；默认主题无波及；全量单测通过。

### P3 · 顶层玻璃导航与收尾

1. 为 Today / Week / JwHub 的顶层顶栏引入共享 `layerBackdrop`：内容可滚到栏后，栏在未滚动时低存在感，滚动后以 regular material 出现；今日页的手绘菜单圆钮换成同一个真实材质或直接简化为标准按钮。
2. 二级页仅在确有内容从下方滚过的页面启用 scroll edge 效果；静态设置页不做玻璃，避免整页都是特效。
3. 性能与视觉验收：只保留 1 份页面捕获；连续滚动、快速切 Tab、拖动底栏、开关/弹层齐开时与改动前做帧时间对比；在 API 31–32、C 档设备上做同样走查。若对比度或帧率变差，回退为不透明顶栏，只保留现有底栏玻璃。
4. 文档同步：将最终规格回填 `design/03a-ui-shell.md` 的苹果风主题行、`.agents/rules/nav-window.md` 的底栏章节；若底栏之外的导航玻璃参数落地，再在 `design/` 下补一页；更新本文件状态。移除外观页“实验”标签只有在浅/深色和旧系统降级都验证后。

**验收**：浅/深色、360/411dp、系统动画关闭、C 档设备、触感关闭均通过；没有因为新增玻璃导致可读性下降；最终给出“未验 / 风险”一行。

## 7. 验证矩阵与性能红线

| 维度 | 最小组 |
|---|---|
| 主题 | 默认主题（必须完全无回归）、苹果风浅色、苹果风深色 |
| 屏幕 | 360dp 小屏、411dp 主基准；长标题/长副标题；字体锁定 0.9× 与解锁后 1.3× |
| 系统 | API 26–30（C 档）、API 31–32（B 档）、API 33+（A 档）；优先覆盖用户真机与一台较旧设备 |
| 交互 | 点按/长按/横向拖动 tab；开关拖动；分段选择；弹层拖动、IME、返回键；触感总开关开/关；系统动画缩放 0 |
| 可读性 | 内容滚动到玻璃下方、最亮/最杂背景、高对比模式；检查正文对比度与遮挡 |
| 性能 | 滚动/拖动无新增明显掉帧；每屏 backdrop 捕获 ≤1；不应在列表项、开关、卡片上创建捕获 |

## 8. 明确不做

- 不把 SF Pro 打进 APK；不为了仿 iOS 全局放大字号（已有回退教训）。
- 不把 `MaterialTheme.colorScheme.primary` 改成蓝色，不把全 App 图标/按钮统一染蓝；tint 只给交互语义。
- 不把 AppCard、设置分组、Switch、弹层做成玻璃；不做玻璃叠玻璃；当前业务背景没有大量媒体图，`clear` 材质没有合理落点，不启用。
- 不直接上 Glasmio / compose-hig / Miuix / prism_ui：前三者当前工具链门槛高于本仓库，prism_ui 是 Flutter + GPL-3.0；只吸收公开设计信息与交互模式。
- 不重做已验收的底栏宽高/按压缩放/透镜参数；只补降级与触感开关。
- 不伪造 iOS 边缘滑动返回；保留 Android 预测式返回和现有抽屉手势。
- 第一版不做“Liquid Glass 透明度滑条”；先做自动材质分档，避免把系统滑条变成额外视觉和测试负担。

## 9. 来源

- Apple HIG：[Materials](https://developer.apple.com/design/human-interface-guidelines/materials)、[Color](https://developer.apple.com/design/human-interface-guidelines/color)、[Toolbars](https://developer.apple.com/design/human-interface-guidelines/toolbars)、[Tab bars](https://developer.apple.com/design/human-interface-guidelines/tab-bars)、[Buttons](https://developer.apple.com/design/human-interface-guidelines/buttons)、[Toggles](https://developer.apple.com/design/human-interface-guidelines/toggles)、[Segmented controls](https://developer.apple.com/design/human-interface-guidelines/segmented-controls)、[Sheets](https://developer.apple.com/design/human-interface-guidelines/sheets)、[Typography](https://developer.apple.com/design/human-interface-guidelines/typography)、[Accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility)、[Motion](https://developer.apple.com/design/human-interface-guidelines/motion)
- Apple 开发文档/视频：[Applying Liquid Glass to custom views](https://developer.apple.com/documentation/swiftui/applying-liquid-glass-to-custom-views)、[UINavigationBar](https://developer.apple.com/documentation/uikit/uinavigationbar)、[Meet Liquid Glass · WWDC25](https://developer.apple.com/videos/play/wwdc2025/219/)、[Keynote · WWDC26](https://developer.apple.com/videos/play/wwdc2026/101/)、[Meet with Apple · WWDC26](https://developer.apple.com/videos/play/meet-with-apple/277/)；[What’s new in iOS 27](https://support.apple.com/guide/iphone/whats-new-in-ios-27-iphfed2c4091/ios)
- 开源参考：[Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)、[NEORUAA/Glasmio](https://github.com/NEORUAA/Glasmio) 及其 [设计参考](https://github.com/NEORUAA/Glasmio/blob/main/docs/design-reference.md) / [原生材质记录](https://github.com/NEORUAA/Glasmio/blob/main/docs/native-materials.md) / [Sheet 动效参考](https://github.com/NEORUAA/Glasmio/blob/main/docs/ios-sheet-motion.md)、[ienground/compose-hig](https://github.com/ienground/compose-hig)、[compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix)、[QWEA0/Liquid-Glass-Android](https://github.com/QWEA0/Liquid-Glass-Android)、[chen08209/prism_ui](https://github.com/chen08209/prism_ui)
- 项目内已有实现与记录：[apple-liquid-dock.md](apple-liquid-dock.md)、[03a-ui-shell.md](03a-ui-shell.md)、[Kyant Backdrop 本地裁剪说明](../third_party/kyant-backdrop/README.md)

## 10. 实施进度（2026-12-18，本轮先交付 P0 + P1）

- **P0 已完成**：`AppleTokens.kt`（`AppleColors` / `AppleMaterialTier` / 省电广播监听）成为颜色与档位来源；`AppleTabBar` A/B/C 三档分别为“完整玻璃 / 仅模糊 / 不透明胶囊 + 实心选中块”，C 档不再录整页；拖拽跨格触感改走 `AppHaptics.dragTick`，受全局“触感反馈”开关控制。
- **P1 核心已完成**：`ApplePageTopBar` 居中 17sp SemiBold + `tint` 返回；今日页大标题 30sp Bold、教务页 30sp Bold；设置图标改 30dp 语义色底座（设置根页 / 外观与交互）；`AppPressable` 统一卡片与设置行按压（苹果风无涟漪）；`AppSwitch` 自绘 60×30dp 轨道/26dp 拇指/48dp 触控；`AppleSegmentedControl` 单一灰底轨道 + 白色托片；`AppleButton`（确认/提示弹层已接）；Snackbar 苹果分支 22dp 无描边轻阴影。TimetableManage / PayCode 的主要卡片已改用 22dp。
- **待继续**：P2 的 `AppModalBottomSheet` / `AppAlertDialog` / `AppCheckbox` / `AppRadioButton` 与苹果风外壳已落地（所有 `ModalBottomSheet` / `AlertDialog` / `Checkbox` / `RadioButton` 导入已统一别名转接，默认主题原样走 M3），Slider / Chip 与少量页面私有控件待继续；P3 顶层玻璃导航、滚动边缘与性能验收。剩余硬编码 14dp 卡片随页面迁移收口；周课表页的四图标日期顶栏未在 P1 扩成大标题，避免挤占 360dp 宽度。
- **本轮验证**：`app:testDebugUnitTest` 2522 用例全过（含新增 `AppleThemeTokensTest`），`assembleDebug` 通过，`scripts/check-motion-literals.ps1` 0 命中；已装 debug 包等待用户点验。
- **2026-12-18 真机点验修正**：今日页菜单圆钮改为与「主标题 + 副标题」整块垂直居中；收件箱卡苹果风内边距由 12dp 收到 8dp、标题行 40→32dp、列表行上下 6→4dp；苹果风「悬浮导航栏」固定显示开启且不可关闭（仅有效值强制为 on，不改写持久偏好，切回默认主题保留原值）。
- **P2 核心已完成（上一轮）**：`AppModalBottomSheet`（苹果风 38dp 顶角 / 不透明分组底 / 36×5dp grabber；所有 `ModalBottomSheet` 已别名转接）、`AppAlertDialog`（34dp 圆角 / `raisedSurface` / 0 tonal elevation；所有 `AlertDialog` 已别名转接）、`AppCheckbox` / `AppRadioButton`（22dp 圆形、44dp 触控、无涟漪；所有 Checkbox / RadioButton 已别名转接）。默认主题全部仍原样转调 M3。
- **P2 后续已完成**：`AppSlider`（4dp 圆角轨道 / 28dp 白拇指 / 按下轻放大；全仓 Slider 导入已别名转接）、`AppFilterChip` / `AppAssistChip`（胶囊；选中 tint 12% 底 + tint 字，未选 fillSecondary + labelPrimary；全仓 FilterChip/AssistChip 已转接）、`AppOutlinedTextField`（12dp 圆角 + fillSecondary 填充底，未聚焦无描边、聚焦 tint 描边、错误 destructive；全仓 OutlinedTextField 已别名转接）、`UpdateTodayCard` / `SheetActionRow` / `MarkdownEditor` / `RidePanels` / 侧栏充值卡 / 课表 hub 等剩余 14dp 主卡片改读苹果 22dp token。默认主题仍全部原样转调 M3。
- **设置项分隔线（2026-12-18 用户要求，2026-12-19 细化为 `SettingsRows`）**：`SettingsSection` 苹果分支在相邻两个设置行之间画 0.5dp `separator` 细线，左缘对齐行首文字（有图标 42dp / 无图标 0）；卡片上下沿和组标题外不画线，说明 / 注释 / 表单 / 预览等非行内容也不画（只认 `settingsRow` 标记，见文末 12-19 修正）；默认主题仍沿用无分隔线的原样式。全仓 100+ 个设置分组自动生效，不再逐页手插。
- **P3 顶层玻璃导航已完成**：`AppleGlassTopBar` 用于今日 / 教务两个顶层页（课表页 2026-12-19 按用户要求恢复原来的 `WeekTopBar`，不再套玻璃顶栏）；正文滚动后顶栏从低存在感过渡到 regular 材质（blur 16dp、tint 84%）（底部 0.5dp 线与 `collapsedTitle` 小标题已于 2026-12-19 按用户要求移除，见文末）；A/B 档走同一份 `LocalAppleBackdrop`（`drawBackdrop` + vibrancy + blur），C 档/无捕获回退为不透明 grouped/磨砂底。正文通过 `contentPadding` 让出顶栏高度并允许滚动到顶栏后方；静态二级页不启用玻璃顶栏。今日页手绘渐变菜单圆钮简化为标准 36dp 圆底按钮（44dp 触控、fillSecondary + labelPrimary）。
- **玻璃捕获结构调整（模拟器实测）**：原先把 `layerBackdrop` 挂在 MainActivity 根 Box、顶栏作为其子树做 `drawBackdrop`，会形成自采样 RenderNode 递归并在模拟器启动时栈溢出崩溃。现改为每个顶层页**只在正文（+ 课表背景）**挂同一个 `appleBackdrop`，顶栏画在捕获层外、作为兄弟层采样；底栏与顶栏共用这一份捕获。课表页苹果分支的背景图移入 WeekScreen 正文层内（默认主题仍由 MainActivity 的 `WeekBackgroundLayer` 绘制）。后续不要把 `drawBackdrop` 放回自己采样的 `layerBackdrop` 子树。
- **2026-12-18 两个点验 bug**：收件箱多选时 `AppCheckbox(onCheckedChange = null)` 不再挂禁用 `toggleable`（禁用 clickable 仍会吞点击），点右侧圆圈会落到整卡点击并正常勾选；`AppRadioButton(onClick = null)` 同样修正。AppleTab 底栏外显 `currentRouteOrNull()` 用同步 `currentBackStackEntry` 兜底（navigation-compose 2.8.4 的 `collectAsState(initial=null)` 重新订阅首帧会回 null），关闭显示设置再重进底栏时首帧已是课表，不再重播今日→课表切换。
- **验证（2026-12-18）**：`app:testDebugUnitTest`（2522 用例）全过、`assembleDebug` 通过；模拟器（API 35，浅色 Apple）验证：教务页顶栏低存在感→滚动后的玻璃 regular 材质与分隔线稳定、不崩溃；设置首页 / 外观与交互分隔线、外观页分段控件、显示设置 Slider、底部玻璃栏显示正常。真机及深色/API31-32/API26-30、帧率对比未验（用户手机在游戏，未操控手机）。
- **细节体验 1–7（用户确认后追加，2026-12-18）**：① 新增 `ui/common/AppButtons.kt`（`AppButton` / `AppTextButton` / `AppOutlinedButton`），全仓 90 个导入文件的 `Button`/`TextButton`/`OutlinedButton` 全部别名转接；苹果风胶囊、44dp 最小高、16sp SemiBold、无涟漪按压覆盖，显式传入的 `ButtonColors` 仍沿用其 container/content/disabled 色；默认主题原样转调 M3。② `AppSwitch` 增加 `dimWhenDisabled`；`SettingSwitchRow` 的禁用透明度统一由外层 Row 施加，调用 `AppSwitch` 时固定传 `dimWhenDisabled = false` 免得叠成 0.45×0.45（2026-12-19 审查修正）；外观页固定开启的「悬浮导航栏」`dimWhenDisabled=false` 保持完整绿色与白拇指。③ 收件箱多选取消最后一条不再退出多选，保持 `selection = emptySet()`，标题动态显示「已选择 N 项」，底部动作在 0 项时禁用。④（**2026-12-19 已撤销**）`AppleGlassTopBar` 曾增加 `collapsedTitle`：滚动后用 `AnimatedVisibility` 在大标题区域淡入屏幕居中的 17sp SemiBold 小标题；今日大标题区用 `alpha` 淡出并保持测量高度（防顶栏跳动），同时 `Initial` 消费隐藏区的指针避免误触日期/天气入口；教务大标题同样淡出、显示「教务」。⑤ 新增 `AppDropdownMenu`（18dp 圆角 / `raisedSurface` / 0 tonal elevation / 8dp 轻阴影）与 `AppDatePickerDialog` / `AppDatePicker`（28dp 圆角、透明面板底、选中/今天用 tint、文字走 label 语义色），全部 8 处 DropdownMenu 与 3 处日期选择器已转接；`BasicTextField` 的光标在苹果风改 `tint`，骑行车身号输入改 `fillSecondary` 底 + 无常态描边 + 标签 secondary。⑥ 二级页滚动边缘：`AppTopBar` / `ApplePageTopBar` 增 `scrolled`，滚动后底边出 0.5dp 细线；`PageScaffold` 自动从 `LazyListState` 推导，另接入收件箱、笔记库、作业库、成绩页。静态 `PageScaffoldColumn` 设置页不启用。⑦ 触感/动效：新组件全部走 `appPressable`（受 `AppHaptics` 开关控制）与 `AppleMotion`/`Motion`；有限动画由 Compose 的系统动画缩放自动处理，未新增直接 `LocalHapticFeedback` 调用。
- **2026-12-19 真机反馈修正**：① 设置分区行间线改由 `SettingsRows` + `@Composable Modifier.settingsRow` 行标记驱动（`SettingsRowRegistry` 用 `onGloballyPositioned` 回填坐标；不用 `ParentDataModifier`，Row/Column 的 `DensityWithConverter` 会覆盖它）：只在相邻两个设置行之间画 0.5dp `separator`，线左缘对齐行首文字（有图标 42dp / 无图标 0），说明、注释（`Bullet` / `SettingsNote`）、`Spacer`、表单、按钮、预览网格不再出线；`AppCardDivider` / `SettingsDivider` / `WidgetEntryDivider` 苹果风统一 `separator` 0.5dp。② 快趣出行底部面板在苹果风给停车点卡 / 按车辆卡 / 还车点卡补 `RideListDivider`（卡底色与面板同为 surface，原本分不出行），`RideFilterSheet` 改用 `SettingsRows(verticalSpacing = 8.dp)`，开关行之间出线、标题与注记不出线。③ `AppleGlassTopBar` 移除底部 0.5dp 线与 `collapsedTitle` 小标题，并传 `highlight = null` / `shadow = null`（Kyant 默认高光 = 0.5dp 白边、默认阴影 = 下缘暗带）；Today / JwHub 大标题始终常显，去掉标题 alpha 淡出与隐藏区指针拦截。新增 `SettingsDividerLinesTest` 4 例；全量 2526 用例 0 失败，`assembleDebug` 通过；模拟器（API 35，浅色 Apple）验证今日页顶栏无白线无暗影、小组件页注释无白线而行间有、快趣出行停车点列表与筛选弹层有行间线、快趣设置页说明无白线而行间有；真机与深色未验。
- **2026-12-19 底栏再调（用户反馈）**：`AppleDockOuterHorizontalPaddingDp` 42→48dp、`AppleDockMaxWidthDp` 340→320dp（411dp 手机栏宽 327.4→315.4dp，缩短约 12dp）；`AppleDockPressedHeightScale` 1.56→1.46（按下水滴高 74.88→70.08dp，仍高于同倍 1.393 的 66.86dp）。只改 `AppleDockGeometry.kt` 常量与文档/单测，不改动画与分层结构；`AppleDockGeometryTest` 7 例同步更新。
- **2026-12-19 底栏再收 + 课表顶栏还原**：`AppleDockOuterHorizontalPaddingDp` 48→54dp、`AppleDockMaxWidthDp` 320→310dp（411dp 手机栏宽 315.4→303.4dp，再短约 12dp）；课表页移除 `AppleGlassTopBar`，恢复原 `WeekTopBar` 进 Scaffold topBar，去掉 `weekCollapsed` / `topInset` / 顶部让位，照原样吃 Scaffold padding；为底栏玻璃仍保留 WeekScreen 正文+背景的 `layerBackdrop`（课表背景图继续画在捕获层内，MainActivity 的 `WeekBackgroundLayer` 仅默认主题用）。`AppleGlassTopBar` 现在只服务 Today / JwHub。
- **2026-12-19 提交前审查修正**：① 三页不再共用同一份 `LayerBackdrop`：MainActivity 给 Today / Week / JwHub 各建一份，按路由用 `CompositionLocalProvider(LocalAppleBackdrop provides …)` 下发，底栏按当前路由取对应那一份。原因：NavHost 淡入淡出时新旧两页同时组合，共用一份会并发写同一个 GraphicsLayer，旧页 `onDetach` 还会把 `layerCoordinates` 清空，底栏/顶栏可能丢失模糊捕获。② `SettingSwitchRow` 调用 `AppSwitch` 时传 `dimWhenDisabled = false`：整行禁用透明度由 Row 统一乘 0.45，避免和开关内部再乘一次叠成约 0.20。

## 11. 2026-12-25 深化：返回键几何、交互动效与转场

> 触发：用户反馈「每个界面的左上角返回按钮太靠边」「各种操作返回的交互细节动画不够」「组件尽量参考成熟组件库」。
> 调研日期 2026-12-25；官方 HIG 只给原则（≥44pt 命中区、交互式玻璃点击缩放回弹），下方返回钮 16pt / 40–44dp、视差 30%、弹簧数值均来自第三方实测或开源库源码，**不是 Apple 公布值**。来源见本节末尾。

### 11.1 调研结论（官方 + 开源库）

- **官方口径**：Liquid Glass 是功能层材质，只用于导航/控件；`regular` 负责可读性，`clear` 只用于媒体背景且亮背景要加 35% 暗遮罩；避免 glass-on-glass。iOS 27 改的是材质渲染（更强扩散、暗色边缘 + 更亮高光）、透明度滑杆与滚动时工具栏一致性，**交互结构、转场方式与控件尺寸没有公开变化**。
- **返回钮**（第三方对 iOS 26/27 真机界面实测）：Ø44pt 玻璃圆钮、只放 chevron、距屏幕左缘 **16pt**，与右侧动作同边距；官方硬约束是命中区 ≥44×44pt。
- **导航转场**（Glasmio 对 iOS 27 `_UINavigationParallaxTransition` 的逆向）：前景页满宽位移；下层页同向位移约 **30% 屏宽**；无缩放；非交互转场为临界阻尼弹簧（response ≈ 0.3s）；根 Tab 之间是淡入淡出。
- **按压**：交互式玻璃按钮点击时缩放回弹；Kyant0 `InteractiveHighlight` 按压进度 `spring(0.5, 300)`；列表行/普通内容卡片不做缩放，只做 ≤6–8% 背景高亮。
- **开关**（compose-hig `CupertinoSwitch` / Kyant0 `LiquidToggle`）：拖动跟手 `fraction += dx / dragWidth`、夹 0..1，松手 ≥0.5 吸附到 1；状态真正变化时发 `SelectionChanged` 触感。
- **分段控件**（compose-hig `CupertinoSegmentedControl`）：拖动 `dx / itemStep` 跟手，松手四舍五入吸附并回调一次；静止托片为不透明纯色，不做折射。

### 11.2 开源库横评（2026-12-25 核对）

| 项目 | 许可 / 最新版本 | 工具链门槛 | 本轮怎么用 |
|---|---|---|---|
| [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) | Apache-2.0 / backdrop 2.0.2（2026-12-02） | Compose 1.13 | 继续用已 vendored 的 1.0.6，不升级；参考 `LiquidToggle` / `LiquidButton` / `InteractiveHighlight` 的拖动与按压参数 |
| [ienground/compose-hig](https://github.com/ienground/compose-hig) | Apache-2.0 / v27.3.0（2026-12-15） | Kotlin 2.5.0、CMP 1.13、minSdk 29 | 只读参考：`CupertinoSwitch` / `CupertinoSegmentedControl` 的拖动跟手与吸附；不引依赖 |
| [NEORUAA/Glasmio](https://github.com/NEORUAA/Glasmio) | Apache-2.0 / 0.1.7（2026-12-16） | JDK 21、API 31+、NDK/CMake | 参数来源：`ios-navigation-motion.md`（视差 30%、弹簧）、`native-materials.md`（按压缩放/高光）、`design-reference.md`（控件几何）；不引依赖 |
| [compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix) | Apache-2.0 / 0.9.5-rc06 | Kotlin 2.5 / CMP 1.13 | 视觉语言不对口（MIUI/HyperOS），不作基准 |
| [itshedimisawi/vitro](https://github.com/itshedimisawi/vitro)、[styropyr0/PrismalAGSL](https://github.com/styropyr0/PrismalAGSL) | Apache-2.0 / MIT | Compose 1.11–1.12+、Kotlin 2.4+ | 只读参考降级分档；不引依赖 |

结论不变：**当前 Kotlin 2.1.21 + Compose BOM 2024.10 + minSdk 26 一个都不能直接消费**；继续把调研当参数表，不新增依赖。

### 11.3 本轮落地清单

| 区域 | 改动 | 文件 |
|---|---|---|
| 返回钮几何 | 顶栏 44dp 不变；返回钮触控 44dp、可视圆底 36→**40dp**，外框 start padding 4→**14dp**（圆底左缘 8→**16dp**，与页面 16dp 左边距、今日页菜单钮一致）；右侧动作 end padding 4→**12dp**，使 48dp 动作按钮中心（36dp）与返回钮中心对齐 | `ui/theme/apple/AppleChrome.kt`、`AppleMotion.kt`（`AppleChromeMetrics`） |
| 返回钮按压 | 裸 `IconButton`（M3 涟漪）→ 自绘 `AppleCircleBackButton`：缩到 0.92 弹簧回弹 + `haptics.tap()`；2026-12-25 晚按真机反馈改为 Kyant drawBackdrop 液态玻璃（vibrancy/blur/按压 lens/Highlight/Shadow，自捕获圆底，无 tint 描边），见 §12 | `AppleChrome.kt` |
| 引导页顶栏 | 苹果风下 `OnboardingTopBar` 的「上一步」复用同一枚 `AppleCircleBackButton` 与 14dp start padding；默认主题保持原 4dp + 裸 IconButton | `ui/onboarding/OnboardingScreen.kt` |
| 二级页顶栏细线 | `scrolled` 细线由突变改为 160ms 淡入淡出（绘制期读动画值，不重组） | `AppleChrome.kt` |
| 窗口转场 | 打开：`slide_in_right`（100%→0，240ms）+ 主窗口 `slide_out_left`（0→−30%，240ms）；关闭：`slide_in_from_left`（−30%→0，200ms）+ `slide_out_right`（0→100%，200ms）；两侧统一 `interpolator/ios_nav_ease.xml`（cubic-bezier(0.32,0.72,0,1)）。API ≤33 的 `overridePendingTransition` 同步两侧资源；`stay_still` 仅用于拉起外部应用期间抑制；`SettingsActivity.start` 补 `applySubpageOpenTransition`（≤33 进入动画） | `WindowTransitions.kt`、`res/anim/*`、`res/interpolator/ios_nav_ease.xml`、`SettingsActivity.kt` |
| 开关 | 新增按住拇指横向拖动跟手：按住行程 26dp（拇指 30dp 按住态），`appleSwitchDragFraction` 折算并夹 0..1；松手按「高速甩动 ±400dp/s 优先，否则行程过半」吸附，弹簧 500/0.85 归位；触感收进 `AppSwitch`（两种主题都在值真正变化时 `haptics.toggle()` 一次），`SettingSwitchRow` / `EbikeSettingsSheet` 删除重复触感 | `ui/common/AppSwitch.kt`、`SettingsUi.kt`、`EbikeSettingsSheet.kt` |
| 分段控件 | `AppleSegmentedControl` 支持横向拖动跨段：托片绘制期读 `indicator`/`dragFraction` 跟手，松手 `appleSegmentedSnapTarget` 四舍五入吸附并只回调一次 `onSelect`；拖动跨段发 `haptics.dragTick()`；选中触感统一收进 `SettingChoiceRow`（两种主题一次），外观页删除 3 处重复 `haptics.toggle()` | `ui/common/AppleSegmentedControl.kt`、`SettingsUi.kt`、`AppearanceSettingsScreen.kt` |
| 按钮按压 | `AppleButton` 与 `AppButtons` 的苹果风分支叠按压缩放 0.97（弹簧 700/0.7，缩放层在最外层让底色一起缩）；`appPressable` 新增可选 `interactionSource`（复用按压源），抬手高亮曲线改 decelerate；列表行/卡片仍只做底色覆盖不缩放 | `ui/common/AppleButton.kt`、`AppButtons.kt`、`AppPressable.kt` |
| 选择控件/Chip | Checkbox 勾、Radio 圆点改为 0→1 缩放淡入；FilterChip 选中/未选底色与文字色走 `Motion.state()` 180ms 过渡 | `AppSelectionControls.kt`、`AppChip.kt` |
| 清理 | 删除全仓 0 调用的 `PageBackButton` 与 `KvcxOrdersScreen` 未用 import（返回钮只剩 `AppleCircleBackButton` 一条路径） | `PageScaffold.kt`、`KvcxOrdersScreen.kt` |

**明确未做**：不引任何新依赖；不升级 vendored backdrop；不改已验收的玻璃底栏参数；不改 Tab 切换（保持 180ms 交叉淡入淡出）；不做 App 自驱跟手返回、不做 iOS 边缘滑动返回；不重写 M3 `ModalBottomSheet`（其内部动画无公开 spec 入口）；不改 `XgForm` / `JwImport` 等顶栏按钮的业务语义；未逐个迁移 97 处裸 `IconButton` 与 78 处手写 `clickable`（留待后续按页面收敛）。

### 11.4 验证

- 单测：新增 `AppleMotionTest` 4 例（返回钮 16dp 几何与中心对齐、按压缩放 token、开关拖动折算夹紧、分段四舍五入吸附）；全量 `2579 tests / 0 failures`。
- 构建：`:app:assembleDebug --offline` 通过；`scripts/check-motion-literals.ps1` 0 命中；`scripts/find_duplicate_kt.ps1` 无新增重复。
- 模拟器冒烟（API 35 `jw35`，浅色，无窗口）：默认主题设置页仍为 M3 原样；切苹果风后设置页 / 外观页返回圆钮左缘约 16dp、标题居中、开关绿色；`input swipe` 实测开关拖动关→开、启动页分段拖动 今日→课表→今日、点返回回到设置页均生效，logcat 无 FATAL。
- 未验：真机手感（按压回弹、拖动跟手、触感强度）、转场视差在真机 / HyperOS 预测性返回下的实际观感、深色主题、API ≤33 的 `overridePendingTransition` 两侧资源、系统「关闭动画」下表现、帧率对比。

### 11.5 来源（访问日期 2026-12-25）

- Apple HIG：[Materials](https://developer.apple.com/design/human-interface-guidelines/materials)、[Buttons](https://developer.apple.com/design/human-interface-guidelines/buttons)、[Toggles](https://developer.apple.com/design/human-interface-guidelines/toggles)、[Segmented controls](https://developer.apple.com/design/human-interface-guidelines/segmented-controls)、[Motion](https://developer.apple.com/design/human-interface-guidelines/motion)、[Playing haptics](https://developer.apple.com/design/human-interface-guidelines/playing-haptics)；[WWDC25 284](https://developer.apple.com/videos/play/wwdc2025/284/)、[WWDC25 219](https://developer.apple.com/videos/play/wwdc2025/219/)、[WWDC26 Keynote](https://developer.apple.com/videos/play/wwdc2026/101/)
- 第三方实测/逆向：[Glasmio ios-navigation-motion.md](https://github.com/NEORUAA/Glasmio/blob/main/docs/ios-navigation-motion.md)、[native-materials.md](https://github.com/NEORUAA/Glasmio/blob/main/docs/native-materials.md)、[design-reference.md](https://github.com/NEORUAA/Glasmio/blob/main/docs/design-reference.md)、[Message UI 实测](https://imessage.swerdlow.dev/components/ios-details)
- 开源实现：[compose-hig CupertinoSwitch.kt](https://github.com/ienground/compose-hig/blob/main/hig/src/commonMain/kotlin/zone/ien/hig/CupertinoSwitch.kt)、[CupertinoSegmentedControl.kt](https://github.com/ienground/compose-hig/blob/main/hig/src/commonMain/kotlin/zone/ien/hig/CupertinoSegmentedControl.kt)、[Kyant0 LiquidToggle.kt](https://github.com/Kyant0/AndroidLiquidGlass/blob/kmp/app/src/commonMain/kotlin/com/kyant/backdrop/catalog/components/LiquidToggle.kt)、[InteractiveHighlight.kt](https://github.com/Kyant0/AndroidLiquidGlass/blob/kmp/app/src/commonMain/kotlin/com/kyant/backdrop/catalog/utils/InteractiveHighlight.kt)

## 12. 2026-12-25 真机反馈修正（第二轮）

> 真机（Redmi K70，debug 包）点验后的五条反馈：① 进入/返回动画太慢；② VPN/代理检测行的副标题折成两行；③ 返回钮不要蓝色描边、要像导航栏那样的液态玻璃，开关也要有液态玻璃效果；④ 主题风格切换应重启生效并提示；⑤ 组件尽量用现成组件库的实现。

### 12.1 改动

| 反馈 | 处理 | 文件 |
|---|---|---|
| 转场太慢 | 打开 340→**240ms**、关闭 300→**200ms**，视差与 stay_still 同步收紧；曲线仍为 interpolator/ios_nav_ease（cubic-bezier(0.32,0.72,0,1)） | res/anim/slide_in_right.xml、slide_out_right.xml、slide_out_left.xml、slide_in_from_left.xml、stay_still.xml、WindowTransitions.kt |
| 设置副标题折两行 | SettingItem / SettingSwitchRow / SettingChoiceRow 的副标题统一 maxLines = 1 + Ellipsis（全局生效）；VPN 行改为「检测到 VPN 或代理时暂停联网」，主设置页与外观页其余超长副标题同步精简；规则写入 ui-common.md：设置说明控制在一行以内 | ui/common/SettingsUi.kt、ui/me/SettingsScreen.kt、ui/me/hub/AppearanceSettingsScreen.kt、.agents/rules/ui-common.md |
| 返回钮蓝色描边 | 去掉 border(tint 16%)；AppleCircleBackButton 改为 Kyant backdrop drawBackdrop 液态玻璃：40dp 圆底基色自捕获（layerBackdrop）→ 玻璃层兄弟节点采样，vibrancy + blur + 按压 lens、Highlight.Default 亮边、轻投影、按压内阴影，表面色 glassSurface（浅：白 66%，深：白 10%），按压时表面变清透并缩到 0.92 | ui/theme/apple/AppleChrome.kt、AppleTokens.kt |
| 开关要有液态玻璃 | 按上游 LiquidToggle 思路：轨道（60×30dp 胶囊）挂 layerBackdrop 自捕获，拇指改为 drawBackdrop 玻璃层——静置表面纯白，按住/拖动时表面随 pressProgress 淡出、lens 折射轨道色并叠内阴影与高光；轨道/拇指改为兄弟节点，避免自采样递归；几何、拖动跟手与触感不变 | ui/common/AppSwitch.kt |
| 主题风格应重启生效 | JuwRoot 不再读实时 prefs.themeStyle，改为 effectiveThemeStyleBlocking()：进程内只取一次启动快照并冻结（所有窗口一致）；外观页「主题风格」tag 改「重启生效」、副标题改「苹果风配色与组件，重启应用后生效」，选中即落盘并提示「已保存，重启应用后生效」；appleStyle 取冻结值，不即时换肤 | MainActivity.kt、ui/me/hub/AppearanceSettingsScreen.kt、DisplayPrefsModels.kt、ThemeStyle.kt |

关于「用现成组件库」：上游 Kyant0 2.x 的 LiquidToggle / LiquidButton 需要 Compose 1.13（本项目 BOM 2024.10 / Compose 1.7.4），不能直接引依赖；本轮把其**实现方式**移植到已 vendored 的 backdrop 1.0.6 API 上（drawBackdrop + layerBackdrop + Highlight/Shadow/InnerShadow + lens/blur，与玻璃底栏同源），没有新增第三方依赖。上游 LiquidToggle 采样整页 backdrop，这里只采样控件自身基色层（不录整页），静止拇指仍为纯白（与 Glasmio 实测 iOS 一致），按压时才显出折射。

### 12.2 验证

- 全量单测 2579 tests / 0 failures；:app:assembleDebug --offline 通过。
- 模拟器（API 35 jw35，浅色苹果风）实测：外观页/设置页返回圆钮为无蓝边的玻璃圆钮（白色高光边 + 轻阴影）；按住「触感反馈」开关 500ms 截图，拇指变为半透明玻璃并透出绿色轨道；切换「默认主题」后弹出「已保存，重启应用后生效」且页面保持苹果风（不即时换肤），再切回「苹果风」；设置页 VPN 行与其余副标题全部单行；logcat 无 FATAL / StackOverflow。
- 未验：真机转场 240/200ms 的实际手感与帧率、按压玻璃折射强度、深色主题玻璃表面、API ≤33 无 lens 时的观感（退化为 Highlight + 表面色）、主题风格「冷启动后生效」的真机复验（模拟器只验到提示与不即时换肤）。

### 12.3 来源

- Kyant0 上游组件源码（2026-12-25 读取）：[LiquidToggle.kt](https://github.com/Kyant0/AndroidLiquidGlass/blob/kmp/app/src/commonMain/kotlin/com/kyant/backdrop/catalog/components/LiquidToggle.kt)、[LiquidButton.kt](https://github.com/Kyant0/AndroidLiquidGlass/blob/kmp/app/src/commonMain/kotlin/com/kyant/backdrop/catalog/components/LiquidButton.kt)、[InteractiveHighlight.kt](https://github.com/Kyant0/AndroidLiquidGlass/blob/kmp/app/src/commonMain/kotlin/com/kyant/backdrop/catalog/utils/InteractiveHighlight.kt)
- 本项目 vendored 库：app/src/main/java/com/kyant/backdrop/（backdrop 1.0.6，Apache-2.0，见 third_party/kyant-backdrop/README.md）

## 13. 2026-12-28 接入 Glasmio 0.1.7 与缺口补齐

> 工具链升级（Gradle 9.6.0 / AGP 9.4.1 / Kotlin 2.5.0 / Compose BOM 2026.12.00）后，§8 里「不直接上 Glasmio」的结论作废：主题壳改走 `GlasmioTheme`，开关 / 分段控件 / 兼容弹窗改走 Glasmio 组件；minSdk 31、compileSdk 37.1。许可见仓库根 `THIRD_PARTY_NOTICES.md`。

### 13.1 已接入的 Glasmio 组件

- `GlasmioTheme` + `GlasmioShapes`（`ui/theme/apple/AppleTheme.kt`）
- `GlasmioSwitch`（`ui/common/AppSwitch.kt`）
- `GlasmioSegmentedControl`（`ui/common/AppleSegmentedControl.kt`）
- `GlasmioAlertDialog`（`MainActivity.kt` 的 Android 12 兼容提示）

### 13.2 本轮补齐的缺口

- **分段控件**：新增 `ui/common/AppSegmentedControl.kt`——苹果风走 `AppleSegmentedControl`（Glasmio），默认主题仍走 M3 `SingleChoiceSegmentedButtonRow`；`compact` 档保留原来的「36dp 高 + labelMedium + 无选中对勾」。迁移 8 个文件 9 处：`AiChatScreen`、`AiProposalCard`（标签行内给 148dp 固定宽，Glasmio 控件会按可用宽等分）、`KvcxOrdersScreen`、`PowerBillScreen`、`PowerUsagePanel`、`ScoreScreen`、`WenquScreen`、`OnboardingScreen`（2 处）。同时 `AppleSegmentedControl` 补上 `height` / `enabled` 透传：Glasmio 默认 32dp，不传会丢掉公告页 48dp 与设置行 36dp 的口径。
- **FilledTonalButton**：`ui/common/AppButtons.kt` 新增 `AppFilledTonalButton`（苹果风 `fillSecondary` 底 + `labelPrimary`），替换 `AccountCards.kt`、`TimetableManageScreen.kt` 共 3 处直接 M3 调用。
- **涟漪**：`AppleTheme` 提供 `LocalRippleConfiguration = null`，M3 组件内部的 `ripple()`（`IconButton` 等 77 个文件）在苹果风下不再绘制；侧栏 4 处自建 `clickable(interactionSource = …)` 改用 `ui/common/AppPressable.kt` 的 `appIndication()`（苹果风 null，默认主题原样 `LocalIndication.current`）。

### 13.3 仍未迁移（有意保留）

- 底栏 `AppleTabBar`、顶层玻璃顶栏 `AppleTopGlass`、`AppleChrome` 仍走 vendored Kyant Backdrop：Glasmio 的 `GlasmioTabBar` 依赖 SF Symbols（已明确不打包），`GlassBottomBar` / `IosToolbars` 未评估。
- 公共浮层与控件（`AppAlertDialog` / `AppModalBottomSheet` / `AppSlider` / `AppCheckbox` / `AppRadioButton` / `AppTextField` / `AppChip` / `AppleButton`）仍是 M3 换色或自绘；Glasmio 的 `GlasmioSlider`、`GlasmioDatePicker`、`GlasmioCalendarView`、`IosSheets`、`IosLists`、`IosMenus`、`IosInputs`、`GlasmioSidebar` 等未用。
- 下拉刷新（`PullToRefreshBox`）、行内加载指示器、`SideDrawer` 的整体布局与 Glance 桌面小组件不跟主题。

### 13.4 验证

- `:app:testDebugUnitTest` 2602 用例全过；`:app:assembleDebug` / `:app:assembleRelease` 通过；release 17,805,325 字节（17MB 护栏 17,825,792，余量 20,467）。
- `scripts/check-motion-literals.ps1` 0 处字面量；`scripts/find_duplicate_kt.ps1` 无新增命中。
- debug / release 均已装到真机（Android 17）启动，崩溃缓冲为空；观感待用户点验。

## 14. 2026-12-28 返回钮 / 顶栏改走 Glasmio

- **返回钮**：`AppleCircleBackButton` 改用 `GlasmioIconButton`（GlassSurface 圆钮，默认 `iconButtonSize = 44dp`，与 Apple Ø44pt 命中区一致），材质分档交给 Glasmio；触感仍走 `rememberAppHaptics().tap()`。不再自建 Kyant backdrop 捕获层。
- **二级页顶栏**：`ApplePageTopBar` 排版改用 `GlasmioTopBar`（0.1.7：内容高 54dp、左右 16dp 边距、居中标题、有副标题时 15sp SemiBold + 12sp 副标题、导航/动作槽按实测宽度避让标题）。背景仍画分组底色、滚动后 0.5dp 细线仍由本组件画；动作区包 `LocalContentColor = tint` 保持蓝色动作。`AppleChromeMetrics` 同步为 54 / 44 / 44 / 16 / 14（`AppleMotionTest` 已更新）。
- **顶层玻璃顶栏**（今日 / 教务）：`AppleGlassTopBar` 的材质从 Kyant `drawBackdrop`（vibrancy + blur 6→16dp）换成 Glasmio `Modifier.progressiveBlurBackdrop`（顶端 16dp、向下渐隐，`alpha` 跟滚动进度，绘制期读取不重组）；底色仍叠 `secondaryGroupedBackground` 0.20→0.84。页面捕获仍只有一份：`AppleGlassBackdropAdapter` 把底栏共用的 Kyant `LayerBackdrop` 转成 Glasmio 的 `Backdrop` 接口，不新增 `layerBackdrop`。C 档（省电 / 低内存）或无捕获仍退到不透明 `lerp(groupedBackground, glassFallback, progress)`。
- **底栏**：`AppleTabBar` 仍用 vendored Kyant backdrop（与顶栏共用同一份捕获），本轮不动。
- **体积**：Glasmio 顶栏 / 玻璃圆钮 / 渐进模糊让 dex 增约 48KB，release 一度 17,857,937 字节超护栏。改为在 `packaging.resources.excludes` 排除 11 份重复的 `META-INF/**/LICENSE.txt`（同一份 Apache-2.0，压缩后 33.5KB）与运行期不读的 `DebugProbesKt.bin`、`META-INF/version-control-info.textproto`、`kotlin/**`（包内无 kotlin-reflect）；完整许可文本保留在 `assets/licenses/Apache-2.0.txt` 与 `THIRD_PARTY_NOTICES.md`。release 回到 17,807,642 字节（余量 18,150）。
- **验证**：`:app:testDebugUnitTest` 2602 全过；`assembleDebug` / `assembleRelease` 通过；`check-motion-literals.ps1` 0 处；`find_duplicate_kt.ps1` 无新增。release 装真机（Android 17）启动无崩溃，截图确认今日页玻璃顶栏、设置页 Glasmio 顶栏（54dp、居中标题、玻璃圆钮返回键）正常渲染。未验：滚动时顶栏渐进模糊的手感与帧率、C 档（省电）回退观感、深色。

## 15. 2026-12-28 二级页统一壳 AppleEdgePage 与滚动边缘模糊

- **问题**：二级页把内容整体放在 `Scaffold` 顶栏下方，内容永远滚不到顶栏下面，顶栏没有可模糊的东西；此前只有今日、教务、设置、外观与交互四页有边缘模糊。
- **统一壳**（`ui/common/AppleScrollEdge.kt`）：`AppleEdgePage(title, onBack, progress, actions, subtitle…, bottomBar, snackbarHost, floatingActionButton, content)` 一份内容两套外壳。默认主题 = 原 `Scaffold` + `AppTopBar`（逐像素不变）；苹果风 = `AppleScrollEdgeHost`：内容铺满整屏 + `layerBackdrop` 捕获 + 顶栏透明并叠 Glasmio `progressiveBlurBackdrop`（顶端 10dp、向下渐隐、模糊带向下延伸 34dp 但不占布局）+ 内容 `scrollEdgeContentFade`。
- **padding 口径**：苹果风下 `content` 收到的 `PaddingValues` 只有上下两条（top = 顶栏高度含状态栏，bottom = 底部净空，左右 0），要放进**滚动容器内部**：`Modifier.appleEdgeOuterPadding(apple, padding)` 放在 `verticalScroll` 之前（默认主题才生效），`Modifier.appleEdgeInnerPadding(apple, padding)` 放在之后（苹果风才生效）；列表则把 top/bottom 并进 `contentPadding`。`rememberAppleTopBarEdgeProgress` 接受 `ScrollState` 或 `LazyListState`，绘制期读取不重组。
- **下拉刷新指示器**：苹果风下刷新容器铺满整屏，`PullToRefreshDefaults.Indicator` 要单独让开顶栏，统一走 `BoxScope.AppleRefreshIndicator(state, isRefreshing, topInset)`（`topInset = 0.dp` 时与 M3 默认一致）；`PageScaffold` / `PageScaffoldColumn` 与 15 个自带 `PullToRefreshBox` 的页面已接。`KvcxOrdersScreen` / `PowerBillScreen` 的刷新容器顶边本就在顶栏下方，未改。
- **覆盖范围**：`PageScaffold` / `PageScaffoldColumn`（17 页）+ 设置、外观与交互 + 50 余个自带 `Scaffold` 的二级页（AI 调课/记录/设置、校园卡/校历/流水/支付码、快趣订单、评教、作业四页、收件箱、实习基地、教务课表列表、电费账单、我的各设置子页与关于页、笔记三页、趣智两页、成绩查询/成绩设置/成绩单两页、选课四页、调课/课表管理、百宝箱四页、调课微调、U净两页、开水、天气两页、问渠四页）。
- **未迁移（有意保留原样）**：`XgFormScreen`（WebView，非 Compose 滚动）、`JwImportScreen`（WebView）、`RideScreen` / `PowerBankPayScreen` / `ScheduleShareScreen`（一屏内无滚动）、`WeekScreen`（课表 tab，用户 2026-12-19 要求保留自绘 `WeekTopBar`）。
- **有固定表头、看不到模糊的页面**：`ScoreScreen`（筛选卡常驻）、`JwScheduleListScreen`（周导航常驻）、`PowerBillScreen`（分段控件常驻）、`KvcxOrdersScreen`（筛选三行常驻）。这些页面的表头按设计不随内容滚走，列表永远到不了顶栏下面；布局已正确让开顶栏，但顶栏模糊带只采到页面底色。
- **体积**：新增 50 余处调用点让 dex 增约 13.5KB，release 一度 17,826,242 字节超护栏 450 字节；改为在 `packaging.resources.excludes` 排除 `/META-INF/*.version`（约 80 个 9 字节版本戳，条目头与中央目录占比约 14KB，运行期不读），release 回到 17,811,972 字节（余量 13,820）。
- **验证**：`:app:testDebugUnitTest` 2602 全过；`assembleDebug` / `assembleRelease` 通过；`check-motion-literals.ps1` 0 处；`find_duplicate_kt.ps1` 无新增。真机（Android 17）截图确认：外观与交互、课表管理（`AppleEdgePage` 迁移页）上滑后内容在顶栏下方渐进模糊并淡出；成绩查询布局与迁移前一致。未验：其余 50 余页未逐页上机点验；深色模式、C 档回退、默认主题逐页回归未真机看。

## 16. 2026-12-28 弹窗 / 底部弹层 / 返回钮的玻璃材质

- **弹窗**：AppAlertDialog（slot 风格）苹果分支改为 GlasmioAlertDialog(title="", titleContent=调用方 icon/title, buttons=emptyList(), content={ 调用方 text + 等宽两栏调用方按钮 })；AppConfirmDialog / AppInfoDialog 苹果分支直接走 GlasmioAlertDialog 的胶囊按钮（取消 Cancel 在左、确认 Default/Destructive 在右，禁用降透明）；默认主题逐行不变。所有 GlasmioAlertDialog 必须显式传 backdrop（LocalBlurBackdrop 默认值会 error）。
- **底部弹层**：AppModalBottomSheet 苹果分支改走 GlasmioBottomSheet（fitContent = skipPartiallyExpanded，短面板为玻璃、长滚动面板停在大档为不透明）；新增 AppSheetState / rememberAppSheetState 包装 M3 SheetState 与 GlasmioSheetState，23 处 rememberModalBottomSheetState 机械替换。IME 退场按 Glasmio 时序：不照搬 M3 的 confirmValueChange 否决（Glasmio 在 beginDrag 也会问它，一拖就退场），改为 hide() 后并行收键盘，pendingDismiss 由 onDismissRequest 驱动。
- **根层页面捕获**：AppleTheme 里 rememberLayerBackdrop() 包住整窗内容，LocalBlurBackdrop provides rememberSharedGlassBackdrop(glassBackdrop, pageContentBackdrop)（与 MeiloX 同构），弹窗、弹层跨窗口采样到真实页面内容。
- **返回钮**：ApplePageTopBar / AppTopBar 增加 backdrop，AppleScrollEdgeHost 与设置、外观与交互把页面捕获传给返回钮（CompositionLocalProvider(LocalGlassBackdrop provides backdrop)）。**捕获层里必须画页面底色**（GlasmioPageBody 同款：layerBackdrop(backdrop).background(pageBackground)），否则采到透明，玻璃圆钮发灰。
- **验证**：单测 2602 全过；assembleDebug / assembleRelease 通过；release 17,861,648 字节（20MB 护栏）。真机截图：设置页、外观与交互页静止时返回钮为干净白圆，上滑后圆钮内透出被模糊的卡片内容；条款与声明弹窗为 Glasmio 玻璃面板。未验：底部弹层退场/拖拽/键盘时序、整窗捕获的性能、深色模式。
## 17. 2026-12-28 苹果风功能图标改用 SF Symbols 子集

- **映射与资产**：scripts/sf-symbols-map.tsv（171 个 HugeIcons → 145 个 SF 规范名，映射源；2026-12-29 加 GripVertical → line.3.horizontal、SidebarLeft01 → sidebar.left）→ scripts/trim-sf-symbols.ps1 从 glasmio-icons 0.1.7 AAR 裁出 app/src/main/assets/glasmio/sfcompose/{73.sfc,index.sfc,names.sfc}（约 1.0MB；AAR 的 0..72 切片在 app/build.gradle.kts 的 ignoreAssetsPatterns 排除，index/names 由 app main assets 同名覆盖）。生成的 ui/theme/apple/AppleSymbolNames.kt 与映射表同源，AppleSymbolNamesTest 钉住 171 / 145。
- **统一入口**：ui/common/AppIcon.kt 的 AppIcon(imageVector, contentDescription, modifier, tint, size)——默认主题画 HugeIcons，苹果风按 ImageVector.name 查表画 SfIcon；没收录的矢量（Material Icons.*、底栏自绘实心图标）回退 Icon。92 个文件约 225 处 Icon(HugeIcons…) 调用点已换成 AppIcon，Modifier.size(N.dp) 的调用点同时传 size = N.dp。
- **光学缩放**：SF 字形墨迹几乎撑满槽位，HugeIcons 视口自带留白；实测 18dp 槽位 chevron 墨迹 16.4dp vs 9.8dp。AppIcon 里普通符号按 0.8、chevron.* 按 0.62 缩小字形（槽位不变），与迁移前视觉大小对齐。
- **箭头映射**：ArrowLeft01 → chevron.left、ArrowRight01 → chevron.right、ArrowLeft02 → chevron.backward，返回钮与列表行尾箭头按 iOS 的 chevron 画。
- **设置页图标**：苹果风下 SettingsIconBadge 不再画彩色圆角底座（badgeFill 已删），按 MeiloX / GlasmioListRow 的做法画 24dp 主色纯符号图标，30dp 槽位与行首缩进 / 分割线起点不变；默认主题仍保留主色淡底底座。
- **体积**：资产 +1.0MB、dex（R8 保留 sfcompose 与图标解析）+约 1.0MB，release 约 18.9MB（20MB 护栏）。
- **合规**：THIRD_PARTY_NOTICES.md、app/src/main/assets/licenses/glasmio-NOTICE.txt、AGENTS.md 改为「只打包子集、不打包全量、不打包 SF Pro 字体；SF 符号数据源自 Apple CoreGlyphs，原条款适用」。
- **验证**：单测 2611 全过（含 AppleSymbolNamesTest）；assembleDebug / assembleRelease 通过。真机截图：今日、教务、侧栏、设置、学业完成情况均已渲染 SF 符号；设置页返回钮为 chevron。未验：其余页面逐页点看、深色模式、光学缩放后的逐图标观感。

## 18. 2026-12-29 弹层按内容贴合 · 点击触感补齐 · 审核收尾

- **弹层过高（用户反馈）**：苹果风 `rememberAppSheetState` 一律按内容贴合（`skipPartiallyExpanded = true` + `fitContent`，忽略调用方的 skip 参数）。根因是 Glasmio 的 Medium 档固定半屏高，短内容（校园卡 / 电费详情、充值项目选择、一卡通 / 电费账单详情、U净 / 开水入口）下方空一大片；现在内容多高就多高，长内容封顶全屏后内部滚动。默认主题（M3）行为不变。
- **点击触感补齐**：侧栏 11 处 + 其余页面 38 处原生 `clickable` / `selectable` / `toggleable` 补 `rememberAppHaptics()` 的 `tap()` / `toggle()`（只加触感，不改外观）；底栏 tab 的 `selectable` 因外层 `onSelect` 已震而跳过。`appPressable` 组件仍自带触感。
- **输入框（已回退）**：曾尝试改 `AppOutlinedTextField` 苹果分支的容器色 / 自画底色（M3 浮动标签背景取 `containerColor`，半透明 `fillSecondary` 会在标签处留一块灰底），按用户要求回退到原配色，保持现状。
- **审核修复**：设计文档与本规则里的 PowerShell 转义控制字符还原；`handledReselectTick` 改 `remember { mutableStateOf(reselectTick) }`（旋转 / 进程重建不再误滚回顶）；`AppleSymbolNamesTest` 新增打包资产覆盖断言（解压 index.sfc / names.sfc 核对 144 个符号、切片只引用 73.sfc）；清理 75 个文件因 `Icon` → `AppIcon` 替换而失效的 `material3.Icon` 导入；`trim-sf-symbols.ps1` 与 `THIRD_PARTY_NOTICES.md` 的 146 旧口径改 144。
- **验证**：单测 2612 全过；assembleDebug / assembleRelease 通过；release 18,886,553 字节（20MB 护栏）。
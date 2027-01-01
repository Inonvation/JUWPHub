# 第三方开源声明

JUWPHub 以 GPL-3.0 发布。下列第三方组件按各自许可证使用：

| 组件 | 版本 / 来源 | 许可证 | 说明 |
| --- | --- | --- | --- |
| Glasmio | `io.github.neoruaa.glasmio:glasmio-ui:0.1.8` | Apache-2.0 | 仿 iOS 主题框架（主题、玻璃材质、开关、分段控件、弹窗、顶栏、玻璃圆钮、顶栏渐进模糊）。许可证见 [third_party/glasmio/LICENSE](third_party/glasmio/LICENSE) |
| Capsule | `io.github.kyant0:capsule:2.1.3` | Apache-2.0 | 连续圆角形状（`ContinuousRoundedRectangle`）。许可证见 [third_party/capsule/LICENSE](third_party/capsule/LICENSE) |
| Reorderable | `sh.calvin.reorderable:reorderable:3.1.0` | Apache-2.0 | 侧栏设置里第三方应用卡片的拖动排序（LazyColumn 手柄拖动、跨格让位）。许可证见 [third_party/reorderable/LICENSE](third_party/reorderable/LICENSE) |
| Kyant Backdrop | `app/src/main/java/com/kyant/backdrop/`（源码内置） | Apache-2.0 | 旧苹果风玻璃组件使用。许可证与来源见 [third_party/kyant-backdrop/](third_party/kyant-backdrop/) |
| AndroidX / Jetpack Compose / Material3 | Google | Apache-2.0 | 各 AAR 自带的 `META-INF/**/LICENSE.txt` 是同一份 Apache-2.0 的重复副本，APK 内不重复打包；完整文本见应用内 `assets/licenses/Apache-2.0.txt` |
| HugeIcons | `com.github.rikkahub:hugeicons-compose:1.5` | 见上游仓库 | 默认主题功能图标（苹果风由 `AppIcon` 换成下方 SF Symbols 子集） |
| 高德地图 SDK | `com.amap.api:3dmap:10.0.600` | 高德开放平台许可 | 地图底图 |
| 其他依赖 | 见 `app/build.gradle.kts` | 各自许可证 | Retrofit / OkHttp / kotlinx-serialization / Room / Glance / osmdroid / ZXing / 支付宝 SDK 等 |

## 仿 iOS 主题相关说明

- Glasmio 的完整许可与第三方声明副本在 [third_party/glasmio/](third_party/glasmio/)（含 `THIRD_PARTY_NOTICES.md` 与 `licenses/Apache-2.0.txt`）；APK 内也随附 `assets/licenses/Apache-2.0.txt` 与 `glasmio-NOTICE.txt`。
- 本项目只打包 SF Symbols 的**子集**（`app/src/main/assets/glasmio/sfcompose/`：`73.sfc` + `index.sfc` + `names.sfc`，约 1.0MB，含 145 个 SF 符号；由 `scripts/trim-sf-symbols.ps1` 按 `scripts/sf-symbols-map.tsv` 从 `glasmio-icons` 0.1.8 AAR 裁出），不打包 AAR 的全量目录（约 72MB），也不打包任何 SF Pro 字体。SF Symbols 符号几何与元数据源自 Apple CoreGlyphs（经 `glasmio-icons` / SFCompose 打包），其原条款适用于这些资产；本项目仅在苹果风下用作界面图标，不声称获得 Apple 授权。
- Glasmio 的 `libglasmio_liquid_menu_sdf.so` 未使用，构建时已从 APK 排除。
- APK 内只保留一份 Apache-2.0 全文（`assets/licenses/Apache-2.0.txt`）；Glasmio 与 AndroidX 各 AAR 里的同名重复副本已在 `packaging.resources.excludes` 排除。
- 本项目对 Glasmio / Capsule 的使用不改变其各自许可证；分发本项目的 APK 或源码时请保留本声明与 `third_party/` 下的许可文本。

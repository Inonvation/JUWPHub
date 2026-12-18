# Kyant0 / AndroidLiquidGlass — backdrop

- 来源：https://github.com/Kyant0/AndroidLiquidGlass （`backdrop` 模块，Apache License 2.0，见同目录 `LICENSE`）
- 取用版本：Maven Central `io.github.kyant0:backdrop:1.0.6` 的 `backdrop-1.0.6-sources.jar`
- 落点：`app/src/main/java/com/kyant/backdrop/`（包名保持 `com.kyant.backdrop`，便于与上游对照）
- 本地改动（详见 `.agents/rules/nav-window.md`）：
  1. `LayerRecorder.kt` 的 `context(node)` 改成普通参数，供 Kotlin 2.1 普通 Android 模块编译；
  2. `InverseLayerScope.kt` 去掉 Compose 1.7 `GraphicsLayerScope` 没有的 `blendMode` / `colorFilter`；
  3. `effects/Lens.kt` 去掉 `com.kyant.shapes` 分支，形状用 Compose `CornerBasedShape`；
  4. `DrawBackdropModifier.kt` 的 `updateEffects()` 加未测量守卫（Compose 1.7 在 `onAttach` 时 `size` 还是 `Size.Unspecified`）；
  5. **裁掉未使用的公共 API**（2026-12-18 收尾清理）：删除 `backdrops/CanvasBackdrop.kt`、`backdrops/EmptyBackdrop.kt`、`backdrops/Backdrop.kt`（`rememberBackdrop`）；`backdrops/CombinedBackdrop.kt` 只留两层版本；`effects/ColorFilter.kt` 只留 `vibrancy()`；`effects/RenderEffect.kt` 只留 `android.graphics.RenderEffect` 重载；`highlight/HighlightStyle.kt`、`Highlight.kt` 只留 `Default`；`Shaders.kt` 去掉 Ambient / Gamma 两个未用着色器。库从 26 个文件约 2298 行降到 **23 个文件 1963 行**（-335 行，约 -15%）。升级重拷上游源码时这套裁剪要重做，或直接换新整包后按本表重新核对。
- `io.github.kyant0:backdrop:2.0.2` 需要 Compose 1.13 / Kotlin 2.4，本项目当前 Compose BOM 2024.10（1.7.4）/ Kotlin 2.1.21，**不要直接替换或升级依赖**；升级前重读上面的适配项。

package edu.jxslu.schedule.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import edu.jxslu.schedule.ui.theme.apple.AppleSymbolNames
import edu.jxslu.schedule.ui.theme.apple.LocalAppleStyle
import io.github.neoruaa.glasmio.icons.SfIcon

/**
 * SF Symbols 字形的光学缩放：SfIcon 的字形墨迹几乎撑满槽位（实测 18dp 槽位里 chevron 墨迹约 16dp），
 * 而 HugeIcons 的 24dp 视口自带留白（同槽位 chevron 墨迹约 10dp），直接同尺寸换过来会明显偏大。
 * 普通图标按 0.8、chevron 这类细指示符按 0.62 缩，视觉大小与迁移前的 HugeIcons 对齐（2026-12-28 真机实测）。
 */
private const val AppleGlyphScale = 0.8f
private const val AppleChevronScale = 0.62f

private fun appleGlyphSize(symbol: String, slot: Dp): Dp =
    slot * if (symbol.startsWith("chevron.")) AppleChevronScale else AppleGlyphScale

/**
 * 功能图标统一入口（2026-12-28）：默认主题照旧画 HugeIcons 矢量，苹果风换成 SF Symbols 子集
 * （[AppleSymbolNames] 按 `ImageVector.name` 查 SF 规范名，资产在 assets/glasmio/sfcompose）。
 *
 * 没收录的矢量（Material `Icons.*`、底栏自绘实心图标）自动回退 [Icon]，两种主题都不受影响。
 *
 * 尺寸：HugeIcons 矢量会随布局约束缩放，SfIcon 按 `size` 参数画字形——调用方写
 * `Modifier.size(N.dp)` 时一并传 `size = N.dp`；没传时按约束的实际边长推断（固定约束取边长，否则 24dp）。
 * 布局槽位始终是调用方给的 [size]，SF 字形再按 [appleGlyphSize] 缩到光学等效大小。
 */
@Composable
fun AppIcon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = Dp.Unspecified,
) {
    val symbol = if (LocalAppleStyle.current) AppleSymbolNames[imageVector.name] else null
    if (symbol == null) {
        Icon(imageVector, contentDescription, modifier, tint)
        return
    }
    val color = if (tint == Color.Unspecified) LocalContentColor.current else tint
    if (size != Dp.Unspecified) {
        SfIcon(
            systemName = symbol,
            contentDescription = contentDescription,
            modifier = modifier,
            tint = color,
            size = appleGlyphSize(symbol, size),
            fitGlyphToBounds = false,
        )
        return
    }
    BoxWithConstraints(modifier) {
        val side = if (constraints.hasFixedWidth && constraints.hasFixedHeight) {
            minOf(maxWidth, maxHeight)
        } else {
            24.dp
        }
        Box(Modifier.size(side), contentAlignment = Alignment.Center) {
            SfIcon(
                systemName = symbol,
                contentDescription = contentDescription,
                modifier = Modifier.size(side),
                tint = color,
                size = appleGlyphSize(symbol, side),
                fitGlyphToBounds = false,
            )
        }
    }
}

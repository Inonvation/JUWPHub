package edu.jxslu.schedule.ui.theme.apple

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 苹果风底栏的实心图标。
 *
 * HugeIcons 的 Compose 包只提供 `stroke` 线性风格；若把同一套线性图标再染蓝、放大叠在
 * 白色线稿上，会出现两圈错位描边。这里用 24dp 实心剪影对应三个 Tab，选中时染系统蓝，
 * 其余保持 onSurface，整套底栏图标风格与 iOS GitHub 参考一致。
 */
internal object AppleFilledTabIcons {
    val Calendar: ImageVector by lazy {
        ImageVector.Builder(
            name = "AppleFilledCalendar",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                roundedRect(3.8f, 4.6f, 20.2f, 20.6f, 3.4f)
                roundedRect(4.3f, 8.6f, 19.7f, 9.8f, 0.6f)
                roundedRect(8.8f, 12.4f, 10.1f, 17.3f, 0.5f)
                roundedRect(12.3f, 12.4f, 15.8f, 13.6f, 0.5f)
                moveTo(14.2f, 13.6f)
                lineTo(15.6f, 13.6f)
                lineTo(13.9f, 17.3f)
                lineTo(12.4f, 17.3f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                roundedRect(6.9f, 2.2f, 9.1f, 6.6f, 1.1f)
                roundedRect(14.9f, 2.2f, 17.1f, 6.6f, 1.1f)
            }
        }.build()
    }

    val Book: ImageVector by lazy {
        ImageVector.Builder(
            name = "AppleFilledBook",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                roundedRect(5.2f, 3.6f, 18.8f, 20.4f, 3.2f)
                moveTo(9.2f, 4.4f)
                lineTo(12.0f, 4.4f)
                lineTo(12.0f, 11.5f)
                lineTo(10.6f, 10.3f)
                lineTo(9.2f, 11.5f)
                close()
                roundedRect(7.2f, 17.2f, 16.8f, 18.2f, 0.5f)
            }
        }.build()
    }

    val School: ImageVector by lazy {
        ImageVector.Builder(
            name = "AppleFilledSchool",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd) {
                moveTo(12f, 2.2f)
                lineTo(21.9f, 9.2f)
                curveTo(22.5f, 9.65f, 22.25f, 10.5f, 21.45f, 10.5f)
                lineTo(20.5f, 10.5f)
                lineTo(20.5f, 19.0f)
                curveTo(20.5f, 20.1f, 19.8f, 21.0f, 18.6f, 21.0f)
                lineTo(5.4f, 21.0f)
                curveTo(4.2f, 21.0f, 3.5f, 20.1f, 3.5f, 19.0f)
                lineTo(3.5f, 10.5f)
                lineTo(2.55f, 10.5f)
                curveTo(1.75f, 10.5f, 1.5f, 9.65f, 2.1f, 9.2f)
                close()

                circle(12f, 10.1f, 1.45f)
                roundedRect(6.1f, 13.0f, 8.5f, 15.8f, 0.8f)
                roundedRect(15.5f, 13.0f, 17.9f, 15.8f, 0.8f)
                moveTo(10.1f, 21.0f)
                lineTo(10.1f, 16.0f)
                curveTo(10.1f, 14.95f, 10.95f, 14.1f, 12.0f, 14.1f)
                curveTo(13.05f, 14.1f, 13.9f, 14.95f, 13.9f, 16.0f)
                lineTo(13.9f, 21.0f)
                close()
            }
        }.build()
    }
}

private const val CornerKappa = 0.5522848f

private fun PathBuilder.roundedRect(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    radius: Float,
) {
    val r = radius.coerceAtMost((right - left) / 2f).coerceAtMost((bottom - top) / 2f)
    val c = r * CornerKappa
    moveTo(left + r, top)
    lineTo(right - r, top)
    curveTo(right - r + c, top, right, top + r - c, right, top + r)
    lineTo(right, bottom - r)
    curveTo(right, bottom - r + c, right - r + c, bottom, right - r, bottom)
    lineTo(left + r, bottom)
    curveTo(left + r - c, bottom, left, bottom - r + c, left, bottom - r)
    lineTo(left, top + r)
    curveTo(left, top + r - c, left + r - c, top, left + r, top)
    close()
}

private fun PathBuilder.circle(centerX: Float, centerY: Float, radius: Float) {
    val c = radius * CornerKappa
    moveTo(centerX, centerY - radius)
    curveTo(centerX + c, centerY - radius, centerX + radius, centerY - c, centerX + radius, centerY)
    curveTo(centerX + radius, centerY + c, centerX + c, centerY + radius, centerX, centerY + radius)
    curveTo(centerX - c, centerY + radius, centerX - radius, centerY + c, centerX - radius, centerY)
    curveTo(centerX - radius, centerY - c, centerX - c, centerY - radius, centerX, centerY - radius)
    close()
}

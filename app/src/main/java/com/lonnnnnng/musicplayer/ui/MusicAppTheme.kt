package com.lonnnnnng.musicplayer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lonnnnnng.musicplayer.model.AppThemeMode

internal const val MusicUiScale = 0.8f
internal val LocalMusicPhysicalDensity = staticCompositionLocalOf<Density> { Density(1f) }

@Composable
fun MusicAppTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = themeMode.resolveDarkTheme(isSystemInDarkTheme())
    val palette = if (darkTheme) MusicAppDarkPalette else MusicAppLightPalette
    // long 2026-07-04 00:23:39: 全局色板先于 MaterialTheme 切换，页面复用的 MusicAppColors token 才能和当前外观模式保持一致。
    MusicAppColors.current = palette
    val physicalDensity = LocalDensity.current
    val viewConfiguration = LocalViewConfiguration.current
    // long: 在应用边界统一缩小 dp/sp，让所有页面和弹窗采用同一比例；保留系统字体倍率及系统栏真实像素边距。
    val compactDensity = remember(physicalDensity) { Density(physicalDensity.density * MusicUiScale, physicalDensity.fontScale) }
    val compactViewConfiguration = remember(viewConfiguration) {
        object : ViewConfiguration by viewConfiguration {
            // long: 视觉缩小后仍留出原有最小点击范围，避免图标变小就更难点中。
            override val minimumTouchTargetSize = DpSize(
                viewConfiguration.minimumTouchTargetSize.width / MusicUiScale,
                viewConfiguration.minimumTouchTargetSize.height / MusicUiScale,
            )
        }
    }
    CompositionLocalProvider(
        LocalMusicPhysicalDensity provides physicalDensity,
        LocalDensity provides compactDensity,
        LocalViewConfiguration provides compactViewConfiguration,
        LocalMinimumInteractiveComponentSize provides 48.dp / MusicUiScale,
    ) {
        MaterialTheme(
            colorScheme = musicAppColorScheme(palette),
            typography = MusicAppTypography,
            shapes = MaterialAppShapes,
            content = content,
        )
    }
}

internal data class MusicAppPalette(
    val dark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceSoft: Color,
    val surfaceElevated: Color,
    val primary: Color,
    val primaryDark: Color,
    val primarySoft: Color,
    val ink: Color,
    val inkMuted: Color,
    val inkSubtle: Color,
    val line: Color,
    val lineStrong: Color,
    val playerDark: Color,
    val playerDeep: Color,
    val onDark: Color,
)

// long: 采用网易云默认皮肤的冷白/近黑层级；品牌与交互强调仍使用音流红，正文另设对比度充足的灰阶。
private val MusicAppLightPalette = MusicAppPalette(
    dark = false,
    background = Color(0xFFF0F0F8),
    surface = Color(0xFFF8F8F8),
    surfaceSoft = Color(0xFFE8E8F0),
    surfaceElevated = Color(0xFFF8F8F8),
    primary = Color(0xFFD92D4F),
    primaryDark = Color(0xFFB62241),
    primarySoft = Color(0xFFFCE8EE),
    ink = Color(0xFF1A1A1A),
    inkMuted = Color(0xFF686870),
    inkSubtle = Color(0xFF6F6F78),
    line = Color(0xFFE0E0E8),
    lineStrong = Color(0xFFD8DADE),
    playerDark = Color(0xFF111114),
    playerDeep = Color(0xFF050506),
    onDark = Color(0xFFF8F8F8),
)

private val MusicAppDarkPalette = MusicAppPalette(
    dark = true,
    background = Color(0xFF080810),
    surface = Color(0xFF14141A),
    surfaceSoft = Color(0xFF202028),
    surfaceElevated = Color(0xFF202028),
    primary = Color(0xFFFF728A),
    primaryDark = Color(0xFFFF7A8C),
    primarySoft = Color(0xFF3A171E),
    ink = Color(0xFFF0F0F0),
    inkMuted = Color(0xFFA8A8B2),
    inkSubtle = Color(0xFF9A9AA0),
    line = Color(0xFF26262E),
    lineStrong = Color(0xFF3B3C44),
    playerDark = Color(0xFF15151A),
    playerDeep = Color(0xFF09090D),
    onDark = Color(0xFFF8F8F8),
)

internal object MusicAppColors {
    // long: 色板变化必须触发所有读取语义色的页面重组，避免切换外观后局部保留旧颜色。
    var current: MusicAppPalette by mutableStateOf(MusicAppLightPalette)
    val Dark get() = current.dark
    val Background get() = current.background
    val Surface get() = current.surface
    val SurfaceSoft get() = current.surfaceSoft
    val SurfaceElevated get() = current.surfaceElevated
    val Primary get() = current.primary
    val PrimaryDark get() = current.primaryDark
    val PrimarySoft get() = current.primarySoft
    val Ink get() = current.ink
    val InkMuted get() = current.inkMuted
    val InkSubtle get() = current.inkSubtle
    val Line get() = current.line
    val LineStrong get() = current.lineStrong
    val PlayerDark get() = current.playerDark
    val PlayerDeep get() = current.playerDeep
    val OnDark get() = current.onDark
}

private fun musicAppColorScheme(palette: MusicAppPalette) = if (palette.dark) {
    darkColorScheme(
        primary = palette.primary,
        onPrimary = if (palette.dark) Color(0xFF39101B) else Color.White,
        primaryContainer = palette.primarySoft,
        onPrimaryContainer = palette.ink,
        secondary = palette.ink,
        onSecondary = palette.background,
        secondaryContainer = palette.surfaceSoft,
        onSecondaryContainer = palette.ink,
        tertiary = Color(0xFF42D492),
        onTertiary = Color(0xFF062514),
        tertiaryContainer = Color(0xFF123523),
        onTertiaryContainer = Color(0xFFC9F4DD),
        background = palette.background,
        onBackground = palette.ink,
        surface = palette.surface,
        onSurface = palette.ink,
        surfaceVariant = palette.surfaceSoft,
        onSurfaceVariant = palette.inkMuted,
        outline = palette.lineStrong,
        outlineVariant = palette.line,
        inverseSurface = palette.ink,
        inverseOnSurface = palette.background,
        inversePrimary = Color(0xFFFFA5B1),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF4E1111),
        onErrorContainer = Color(0xFFFFDAD6),
    )
} else {
    lightColorScheme(
        primary = palette.primary,
        onPrimary = if (palette.dark) Color(0xFF39101B) else Color.White,
        primaryContainer = palette.primarySoft,
        onPrimaryContainer = palette.ink,
        secondary = palette.ink,
        onSecondary = Color.White,
        secondaryContainer = palette.surfaceSoft,
        onSecondaryContainer = palette.ink,
        tertiary = Color(0xFF31C27C),
        onTertiary = Color.White,
        tertiaryContainer = Color(0xFFE8F8F0),
        onTertiaryContainer = Color(0xFF123826),
        background = palette.background,
        onBackground = palette.ink,
        surface = palette.surface,
        onSurface = palette.ink,
        surfaceVariant = palette.surfaceSoft,
        onSurfaceVariant = palette.inkMuted,
        outline = palette.lineStrong,
        outlineVariant = palette.line,
        inverseSurface = palette.ink,
        inverseOnSurface = Color.White,
        inversePrimary = Color(0xFFFF6B7E),
        error = Color(0xFFD93025),
        onError = Color.White,
        errorContainer = Color(0xFFFFE5E1),
        onErrorContainer = Color(0xFF5F120D),
    )
}

internal val MaterialAppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

internal val MusicAppTypography = Typography(
    headlineLarge = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
    headlineMedium = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)

internal object MusicAppTextStyles {
    val CompactHeader = MusicAppTypography.titleMedium
    val CompactSection = MusicAppTypography.titleSmall
    val CompactTitle = MusicAppTypography.titleSmall
    val CompactSubtitle = MusicAppTypography.bodySmall
    val CompactMeta = MusicAppTypography.labelMedium
    val CompactFootnote = MusicAppTypography.bodySmall
    val CompactBadge = MusicAppTypography.labelSmall
    val CompactInitial = MusicAppTypography.titleMedium
    val CompactInitialSmall = MusicAppTypography.titleSmall
    val CompactCode = MusicAppTypography.bodySmall
}

internal object MusicAppShapes {
    val Screen: Shape = RoundedCornerShape(0.dp)
    val Card: Shape = RoundedCornerShape(24.dp)
    val CompactCard: Shape = RoundedCornerShape(16.dp)
    val Pill: Shape = RoundedCornerShape(999.dp)
    val Cover: Shape = RoundedCornerShape(12.dp)
}

internal fun musicCardBorder(alpha: Float = 1f): BorderStroke {
    return BorderStroke(1.dp, MusicAppColors.Line.copy(alpha = alpha))
}

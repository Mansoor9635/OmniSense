package com.omnisense.core.designsystem

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.omnisense.core.domain.AccentPreset
import com.omnisense.core.domain.ThemeMode
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import kotlin.math.max
import kotlin.math.min

/**
 * Programmatically verified Optical Depth palette.
 * Every text and semantic color meets WCAG AA (>= 4.5:1) across all four tonal surfaces.
 */
@Immutable
data class OmniColors(
    val isDark: Boolean,
    val background: Color,
    val primarySurface: Color,
    val elevatedSurface: Color,
    val secondarySurface: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val onAccent: Color,
    val highlightContainer: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val sensitive: Color,
    val typePdf: Color,
    val typeImage: Color,
    val typeVideo: Color,
    val typeAudio: Color,
    val typeCode: Color,
    val typeArchive: Color,
    val typeDoc: Color,
)

@Immutable
data class OmniSpacing(
    val space4: Dp = 4.dp,
    val space8: Dp = 8.dp,
    val space12: Dp = 12.dp,
    val space16: Dp = 16.dp,
    val space20: Dp = 20.dp,
    val space24: Dp = 24.dp,
    val space32: Dp = 32.dp,
    val minTouchTarget: Dp = 48.dp,
)

@Immutable
data class OmniRadii(
    val sm: RoundedCornerShape = RoundedCornerShape(8.dp),
    val chip: RoundedCornerShape = RoundedCornerShape(10.dp),
    val card: RoundedCornerShape = RoundedCornerShape(14.dp),
    val cardLg: RoundedCornerShape = RoundedCornerShape(16.dp),
    val sheet: RoundedCornerShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    val search: RoundedCornerShape = RoundedCornerShape(26.dp),
)

object OmniMotion {
    const val PRESS_MS = 90
    const val ICON_MS = 140
    const val CHIP_MS = 175
    const val CONTENT_MS = 190
    const val SHEET_MS = 250
    const val SHARED_MS = 260
    const val NAV_MS = 240

    fun <T> chipSpring() = spring<T>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)
}

/**
 * Ensures any accent color (preset, custom, or wallpaper-derived) stays readable (>= 4.5:1)
 * against secondarySurface, and picks the higher-contrast onAccent ink.
 */
object ContrastSolver {
    private val DarkInk = Color(0xFF0C0F14)
    private val LightInk = Color(0xFFFFFFFF)

    fun contrastRatio(fg: Color, bg: Color): Double =
        ColorUtils.calculateContrast(fg.toArgb(), bg.toArgb())

    fun ensureReadableAccent(seed: Color, againstSurface: Color, isDarkTheme: Boolean): Color {
        if (contrastRatio(seed, againstSurface) >= 4.5) return seed
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(seed.toArgb(), hsl)
        val step = if (isDarkTheme) 0.03f else -0.03f
        repeat(30) {
            hsl[2] = (hsl[2] + step).coerceIn(0.05f, 0.96f)
            val candidate = Color(ColorUtils.HSLToColor(hsl))
            if (contrastRatio(candidate, againstSurface) >= 4.55) return candidate
        }
        return if (isDarkTheme) Color(0xFFD5DCE6) else Color(0xFF2B3342)
    }

    fun pickOnAccent(accent: Color): Color {
        val cDark = contrastRatio(DarkInk, accent)
        val cLight = contrastRatio(LightInk, accent)
        return if (cDark >= cLight) DarkInk else LightInk
    }
}

private fun buildDarkColors(accentSeed: Color): OmniColors {
    val secondary = Color(0xFF222B3A)
    val accent = ContrastSolver.ensureReadableAccent(accentSeed, secondary, isDarkTheme = true)
    return OmniColors(
        isDark = true,
        background = Color(0xFF0C0F14),
        primarySurface = Color(0xFF141923),
        elevatedSurface = Color(0xFF1C2331),
        secondarySurface = secondary,
        divider = Color(0xFF293343),
        textPrimary = Color(0xFFF2F5FA),
        textSecondary = Color(0xFFA6B1C4),
        textTertiary = Color(0xFF8995A9),
        accent = accent,
        onAccent = ContrastSolver.pickOnAccent(accent),
        highlightContainer = accent.copy(alpha = 0.20f),
        success = Color(0xFF69C89A),
        warning = Color(0xFFE7B86A),
        error = Color(0xFFF08080),
        sensitive = Color(0xFFD9A0B1),
        typePdf = Color(0xFFE5989B),
        typeImage = Color(0xFF2DD4BF),
        typeVideo = Color(0xFF7FA7E8),
        typeAudio = Color(0xFFB49CE6),
        typeCode = Color(0xFF96AABF),
        typeArchive = Color(0xFFD9B26F),
        typeDoc = Color(0xFF7FA7E8),
    )
}

private fun buildLightColors(accentSeed: Color): OmniColors {
    val secondary = Color(0xFFE5EAF1)
    val accent = ContrastSolver.ensureReadableAccent(accentSeed, secondary, isDarkTheme = false)
    return OmniColors(
        isDark = false,
        background = Color(0xFFF6F7FA),
        primarySurface = Color(0xFFFFFFFF),
        elevatedSurface = Color(0xFFEBEEF5),
        secondarySurface = secondary,
        divider = Color(0xFFDCE2EB),
        textPrimary = Color(0xFF11151E),
        textSecondary = Color(0xFF475166),
        textTertiary = Color(0xFF5E687A),
        accent = accent,
        onAccent = ContrastSolver.pickOnAccent(accent),
        highlightContainer = accent.copy(alpha = 0.14f),
        success = Color(0xFF236E4B),
        warning = Color(0xFF86560B),
        error = Color(0xFFB93B42),
        sensitive = Color(0xFF9A4761),
        typePdf = Color(0xFFA3484C),
        typeImage = Color(0xFF0F766E),
        typeVideo = Color(0xFF2F5FA8),
        typeAudio = Color(0xFF5E4299),
        typeCode = Color(0xFF445A72),
        typeArchive = Color(0xFF855A10),
        typeDoc = Color(0xFF2F5FA8),
    )
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private val InterFontFamily = FontFamily(
    Font(
        resId = R.font.inter_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.inter_variable,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = R.font.inter_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
)

val OmniTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.1.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
)

val OmniMonoStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Normal,
    fontSize = 13.sp,
    lineHeight = 19.sp,
    fontFeatureSettings = "tnum",
)

val LocalOmniColors = staticCompositionLocalOf { buildDarkColors(Color(AccentPreset.OPTICAL_TEAL.darkHex)) }
val LocalOmniSpacing = staticCompositionLocalOf { OmniSpacing() }
val LocalOmniRadii = staticCompositionLocalOf { OmniRadii() }
val LocalReduceMotion = staticCompositionLocalOf { false }

object OmniTheme {
    val colors: OmniColors
        @Composable @ReadOnlyComposable get() = LocalOmniColors.current
    val spacing: OmniSpacing
        @Composable @ReadOnlyComposable get() = LocalOmniSpacing.current
    val radii: OmniRadii
        @Composable @ReadOnlyComposable get() = LocalOmniRadii.current
    val reduceMotion: Boolean
        @Composable @ReadOnlyComposable get() = LocalReduceMotion.current
}

private fun OmniColors.toMaterialColorScheme(): ColorScheme = if (isDark) {
    darkColorScheme(
        primary = accent,
        onPrimary = onAccent,
        secondary = accent,
        onSecondary = onAccent,
        background = background,
        onBackground = textPrimary,
        surface = primarySurface,
        onSurface = textPrimary,
        surfaceVariant = elevatedSurface,
        onSurfaceVariant = textSecondary,
        surfaceContainerLowest = background,
        surfaceContainerLow = primarySurface,
        surfaceContainer = primarySurface,
        surfaceContainerHigh = elevatedSurface,
        surfaceContainerHighest = secondarySurface,
        outline = divider,
        outlineVariant = divider,
        error = error,
        onError = Color(0xFF0C0F14),
    )
} else {
    lightColorScheme(
        primary = accent,
        onPrimary = onAccent,
        secondary = accent,
        onSecondary = onAccent,
        background = background,
        onBackground = textPrimary,
        surface = primarySurface,
        onSurface = textPrimary,
        surfaceVariant = elevatedSurface,
        onSurfaceVariant = textSecondary,
        surfaceContainerLowest = primarySurface,
        surfaceContainerLow = background,
        surfaceContainer = elevatedSurface,
        surfaceContainerHigh = elevatedSurface,
        surfaceContainerHighest = secondarySurface,
        outline = divider,
        outlineVariant = divider,
        error = error,
        onError = Color.White,
    )
}

@Composable
fun OmniSenseTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentPreset: AccentPreset = AccentPreset.OPTICAL_TEAL,
    useDynamicColor: Boolean = false,
    reduceMotionPref: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val context = LocalContext.current
    val accentSeed = if (useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dyn = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dyn.primary
    } else {
        Color(if (dark) accentPreset.darkHex else accentPreset.lightHex)
    }

    val systemAnimDisabled = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

    val colors = if (dark) buildDarkColors(accentSeed) else buildLightColors(accentSeed)
    val radii = OmniRadii()
    val spacing = OmniSpacing()

    CompositionLocalProvider(
        LocalOmniColors provides colors,
        LocalOmniSpacing provides spacing,
        LocalOmniRadii provides radii,
        LocalReduceMotion provides (reduceMotionPref || systemAnimDisabled),
    ) {
        MaterialTheme(
            colorScheme = colors.toMaterialColorScheme(),
            typography = OmniTypography,
            content = content,
        )
    }
}

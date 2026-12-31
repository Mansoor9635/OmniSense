package com.omnisense.core.designsystem

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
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

/**
 * Optical Depth 2.0 — Personal Intelligence Workspace palette.
 * Layered low-saturation surfaces, restrained semantic category tints, and WCAG-clamped accents.
 */
@Immutable
data class OmniColors(
    val isDark: Boolean,
    val background: Color,
    val primarySurface: Color,
    val elevatedSurface: Color,
    val secondarySurface: Color,
    val outline: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val accentContainer: Color,
    val accentHighlight: Color,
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
    val typeApp: Color,
    val typeSetting: Color,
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
    val space40: Dp = 40.dp,
    val space48: Dp = 48.dp,
    val minTouchTarget: Dp = 48.dp,
)

@Immutable
data class OmniRadii(
    val xs: RoundedCornerShape = RoundedCornerShape(8.dp),
    val sm: RoundedCornerShape = RoundedCornerShape(12.dp),
    val chip: RoundedCornerShape = RoundedCornerShape(12.dp),
    val card: RoundedCornerShape = RoundedCornerShape(16.dp),
    val cardLg: RoundedCornerShape = RoundedCornerShape(22.dp),
    val xl: RoundedCornerShape = RoundedCornerShape(28.dp),
    val sheet: RoundedCornerShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    val search: RoundedCornerShape = RoundedCornerShape(26.dp),
)

/**
 * Ensures any accent color (preset, custom hue, or wallpaper-derived) stays readable (>= 4.5:1)
 * against elevatedSurface, derives a harmonious container tint, and picks the best ink.
 */
object ContrastSolver {
    private val DarkInk = Color(0xFF062522)
    private val NeutralDarkInk = Color(0xFF0D1015)
    private val LightInk = Color(0xFFFFFFFF)

    fun contrastRatio(fg: Color, bg: Color): Double =
        ColorUtils.calculateContrast(fg.toArgb(), bg.toArgb())

    fun ensureReadableAccent(seed: Color, againstSurface: Color, isDarkTheme: Boolean): Color {
        if (contrastRatio(seed, againstSurface) >= 4.5) return seed
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(seed.toArgb(), hsl)
        val step = if (isDarkTheme) 0.03f else -0.03f
        repeat(32) {
            hsl[2] = (hsl[2] + step).coerceIn(0.08f, 0.95f)
            val candidate = Color(ColorUtils.HSLToColor(hsl))
            if (contrastRatio(candidate, againstSurface) >= 4.55) return candidate
        }
        return if (isDarkTheme) Color(0xFFD4DCE6) else Color(0xFF2A3340)
    }

    fun buildContainer(accent: Color, isDarkTheme: Boolean, surface: Color): Color {
        val ratio = if (isDarkTheme) 0.22f else 0.13f
        return Color(ColorUtils.blendARGB(surface.toArgb(), accent.toArgb(), ratio))
    }

    fun buildHighlight(accent: Color, isDarkTheme: Boolean): Color {
        val target = if (isDarkTheme) Color.White else Color.Black
        val blend = if (isDarkTheme) 0.35f else 0.15f
        return Color(ColorUtils.blendARGB(accent.toArgb(), target.toArgb(), blend))
    }

    fun pickOnAccent(accent: Color): Color {
        val cDark = contrastRatio(DarkInk, accent)
        val cNeutral = contrastRatio(NeutralDarkInk, accent)
        val cLight = contrastRatio(LightInk, accent)
        return when {
            cLight >= cDark && cLight >= cNeutral -> LightInk
            cDark >= cNeutral -> DarkInk
            else -> NeutralDarkInk
        }
    }
}

private fun buildDarkColors(accentSeed: Color): OmniColors {
    val bg = Color(0xFF0D1015)
    val base = Color(0xFF141820)
    val elevated = Color(0xFF1B202A)
    val higher = Color(0xFF232A35)
    val accent = ContrastSolver.ensureReadableAccent(accentSeed, higher, isDarkTheme = true)
    val accentContainer = if (accentSeed == Color(AccentPreset.OPTICAL_TEAL.darkHex)) {
        Color(0xFF183B3A)
    } else {
        ContrastSolver.buildContainer(accent, isDarkTheme = true, surface = base)
    }
    return OmniColors(
        isDark = true,
        background = bg,
        primarySurface = base,
        elevatedSurface = elevated,
        secondarySurface = higher,
        outline = Color(0xFF303846),
        divider = Color(0xFF252C37),
        textPrimary = Color(0xFFF3F5F8),
        textSecondary = Color(0xFFA8B1BF),
        textTertiary = Color(0xFF8A95A6),
        accent = accent,
        accentContainer = accentContainer,
        accentHighlight = ContrastSolver.buildHighlight(accent, isDarkTheme = true),
        onAccent = ContrastSolver.pickOnAccent(accent),
        highlightContainer = accent.copy(alpha = 0.20f),
        success = Color(0xFF6DD1A4),
        warning = Color(0xFFEAC070),
        error = Color(0xFFF08A8A),
        sensitive = Color(0xFFE3A6B6),
        // Restrained semantic category palette
        typePdf = Color(0xFFB8A1F5),       // Documents — soft violet
        typeImage = Color(0xFF7CB4F8),     // Photos — soft blue
        typeVideo = Color(0xFFF29A85),     // Video — coral
        typeAudio = Color(0xFFEFC06B),     // Audio — warm amber
        typeCode = Color(0xFF9CB4CC),      // Code — cool slate
        typeArchive = Color(0xFFE0A0B6),   // Archives — muted rose
        typeDoc = Color(0xFFB8A1F5),       // Documents — soft violet
        typeApp = Color(0xFF9AA6FA),       // Apps — indigo
        typeSetting = Color(0xFF74CDD8),   // Settings — neutral cyan
    )
}

private fun buildLightColors(accentSeed: Color): OmniColors {
    val bg = Color(0xFFF8F9FC)
    val base = Color(0xFFFFFFFF)
    val secondary = Color(0xFFF0F3F7)
    val higher = Color(0xFFE6EBF2)
    val accent = ContrastSolver.ensureReadableAccent(accentSeed, higher, isDarkTheme = false)
    val accentContainer = ContrastSolver.buildContainer(accent, isDarkTheme = false, surface = base)
    return OmniColors(
        isDark = false,
        background = bg,
        primarySurface = base,
        elevatedSurface = secondary,
        secondarySurface = higher,
        outline = Color(0xFFDCE2EA),
        divider = Color(0xFFE4E9F0),
        textPrimary = Color(0xFF171C24),
        textSecondary = Color(0xFF4D596A),
        textTertiary = Color(0xFF5F6B7C),
        accent = accent,
        accentContainer = accentContainer,
        accentHighlight = ContrastSolver.buildHighlight(accent, isDarkTheme = false),
        onAccent = ContrastSolver.pickOnAccent(accent),
        highlightContainer = accent.copy(alpha = 0.14f),
        success = Color(0xFF1F6E4A),
        warning = Color(0xFF8A590A),
        error = Color(0xFFB43840),
        sensitive = Color(0xFF9A435C),
        typePdf = Color(0xFF5E3FBC),
        typeImage = Color(0xFF2261AE),
        typeVideo = Color(0xFFB3462E),
        typeAudio = Color(0xFF8F5E0A),
        typeCode = Color(0xFF3E5670),
        typeArchive = Color(0xFF9B4061),
        typeDoc = Color(0xFF5E3FBC),
        typeApp = Color(0xFF3E4CB3),
        typeSetting = Color(0xFF146C78),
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
    displayLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.7).sp,
    ),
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
        letterSpacing = (-0.35).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.25).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.15).sp,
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
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.08.sp,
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
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.15.sp,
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
        primaryContainer = accentContainer,
        onPrimaryContainer = accentHighlight,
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
        outline = outline,
        outlineVariant = divider,
        error = error,
        onError = Color(0xFF0D1015),
    )
} else {
    lightColorScheme(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentContainer,
        onPrimaryContainer = accent,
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
        outline = outline,
        outlineVariant = divider,
        error = error,
        onError = Color.White,
    )
}

@Composable
fun OmniSenseTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    accentPreset: AccentPreset = AccentPreset.OPTICAL_TEAL,
    customAccentArgb: Long? = null,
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
    val accentSeed = when {
        useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val dyn = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            dyn.primary
        }
        customAccentArgb != null -> Color(customAccentArgb.toInt())
        else -> Color(if (dark) accentPreset.darkHex else accentPreset.lightHex)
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

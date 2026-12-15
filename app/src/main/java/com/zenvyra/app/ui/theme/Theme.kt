package com.zenvyra.app.ui.theme

import android.app.Activity
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.zenvyra.app.data.model.ThemeMode
import com.zenvyra.app.R
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CutCornerShape

// Semantic colors used by connection state, latency, and protocol indicators.
val LocalZenvyraThemeMode = staticCompositionLocalOf { ThemeMode.AMOLED }
val ConnectedGreen = Color(0xFF3EE0A8)
/** Moderate protection / mid latency — clear yellow on dark surfaces. */
val WarningAmber = Color(0xFFFFD54F)
/** Weak protection / high latency / errors. */
val DangerRed = Color(0xFFFF5252)
// Legacy names kept for call sites; map to royal blue / warm accent family.
val ElectricIndigo = Color(0xFF5B8CFF)
val ElectricCyan = Color(0xFFFF9F43)

private val DarkColors = darkColorScheme(
    // Royal blue primary + complementary warm orange secondary (AMOLED / dark base).
    primary = Color(0xFF4169E1),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF1A2F6B),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = Color(0xFFFF9F43),
    onSecondary = Color(0xFF2A1400),
    secondaryContainer = Color(0xFF5C3408),
    onSecondaryContainer = Color(0xFFFFE4C4),
    tertiary = Color(0xFF6BA3FF),
    onTertiary = Color(0xFF001A40),
    background = Color(0xFF060A14),
    onBackground = Color(0xFFF6F7FF),
    surface = Color(0xFF0E1626),
    onSurface = Color(0xFFF4F6FF),
    surfaceVariant = Color(0xFF18233A),
    onSurfaceVariant = Color(0xFFB8C3D8),
    outline = Color(0xFF4A5872),
    outlineVariant = Color(0xFF2C3A54),
    error = DangerRed,
    onError = Color(0xFF390009),
    errorContainer = Color(0xFF5B1822),
    onErrorContainer = Color(0xFFFFDADF)
)

/** OLED mode: pure black + royal blue / orange accents. */
private val AmoledColors = DarkColors.copy(
    background = Color.Black,
    surface = Color(0xFF080A0F),
    surfaceVariant = Color(0xFF12161F),
    primary = Color(0xFF5B8CFF),
    onPrimary = Color(0xFF001433),
    primaryContainer = Color(0xFF1A2F6B),
    onPrimaryContainer = Color(0xFFE8EFFF),
    secondary = Color(0xFFFFA64D),
    onSecondary = Color(0xFF2A1400),
    secondaryContainer = Color(0xFF4A2A08),
    onSecondaryContainer = Color(0xFFFFE8CC),
    tertiary = Color(0xFF7AA8FF),
    outline = Color(0xFF343B49),
    outlineVariant = Color(0xFF202631)
)

private val MedievalColors = darkColorScheme(
    primary = Color(0xFFD4A84B), onPrimary = Color(0xFF1F1406),
    primaryContainer = Color(0xFF5C3F1A), onPrimaryContainer = Color(0xFFFFE9C2),
    secondary = Color(0xFF8FA878), onSecondary = Color(0xFF162012),
    secondaryContainer = Color(0xFF2E3C26), onSecondaryContainer = Color(0xFFDCE9CF),
    tertiary = Color(0xFFC17A55), onTertiary = Color(0xFF281109),
    background = Color(0xFF120E09), onBackground = Color(0xFFF5E9D6),
    surface = Color(0xFF1E1710), onSurface = Color(0xFFF5E9D6),
    surfaceVariant = Color(0xFF32261A), onSurfaceVariant = Color(0xFFCDBCA3),
    outline = Color(0xFF7A6240), outlineVariant = Color(0xFF463624),
    error = DangerRed, onError = Color(0xFF390009), errorContainer = Color(0xFF5B1822), onErrorContainer = Color(0xFFFFDADF)
)

private val SciFiColors = darkColorScheme(
    primary = Color(0xFF5CE1FF), onPrimary = Color(0xFF001E2A),
    primaryContainer = Color(0xFF045A7A), onPrimaryContainer = Color(0xFFCFF5FF),
    secondary = Color(0xFFA0B0FF), onSecondary = Color(0xFF0C1540),
    secondaryContainer = Color(0xFF253A70), onSecondaryContainer = Color(0xFFE4E9FF),
    tertiary = Color(0xFF5AF0D4), onTertiary = Color(0xFF00382E),
    background = Color(0xFF030B14), onBackground = Color(0xFFE8F4FF),
    surface = Color(0xFF081624), onSurface = Color(0xFFE8F4FF),
    surfaceVariant = Color(0xFF112538), onSurfaceVariant = Color(0xFFA8C2D6),
    outline = Color(0xFF3A6F88), outlineVariant = Color(0xFF1C3A4E),
    error = DangerRed, onError = Color(0xFF390009), errorContainer = Color(0xFF5B1822), onErrorContainer = Color(0xFFFFDADF)
)

private val SteampunkColors = darkColorScheme(
    primary = Color(0xFFC98A42), onPrimary = Color(0xFF241204),
    primaryContainer = Color(0xFF5E3A18), onPrimaryContainer = Color(0xFFFFE0B8),
    secondary = Color(0xFF6BA896), onSecondary = Color(0xFF06201A),
    secondaryContainer = Color(0xFF1F423A), onSecondaryContainer = Color(0xFFC8F0E4),
    tertiary = Color(0xFFD4B45C), onTertiary = Color(0xFF241C05),
    background = Color(0xFF110E0B), onBackground = Color(0xFFF3E6D3),
    surface = Color(0xFF221A14), onSurface = Color(0xFFF3E6D3),
    surfaceVariant = Color(0xFF352A20), onSurfaceVariant = Color(0xFFCDBAA2),
    outline = Color(0xFF7A5F40), outlineVariant = Color(0xFF4A3A2A),
    error = DangerRed, onError = Color(0xFF390009), errorContainer = Color(0xFF5B1822), onErrorContainer = Color(0xFFFFDADF)
)

private val CyberpunkColors = darkColorScheme(
    primary = Color(0xFFFF2EC8), onPrimary = Color(0xFF2A0018),
    primaryContainer = Color(0xFF6B0F4E), onPrimaryContainer = Color(0xFFFFD4F0),
    secondary = Color(0xFF00F0E0), onSecondary = Color(0xFF002522),
    secondaryContainer = Color(0xFF064E4A), onSecondaryContainer = Color(0xFFB0FFF8),
    tertiary = Color(0xFFFFD24A), onTertiary = Color(0xFF2A1F00),
    background = Color(0xFF0A0510), onBackground = Color(0xFFF8E8FF),
    surface = Color(0xFF150A1C), onSurface = Color(0xFFF8E8FF),
    surfaceVariant = Color(0xFF261430), onSurfaceVariant = Color(0xFFD0B0D8),
    outline = Color(0xFF7A3A68), outlineVariant = Color(0xFF452050),
    error = DangerRed, onError = Color(0xFF390009), errorContainer = Color(0xFF5B1822), onErrorContainer = Color(0xFFFFDADF)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF5149C9),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE6E3FF),
    onPrimaryContainer = Color(0xFF17104D),
    secondary = Color(0xFF087F91),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC8F2F5),
    onSecondaryContainer = Color(0xFF002D35),
    tertiary = Color(0xFF087F5B),
    onTertiary = Color.White,
    background = Color(0xFFF4F6FB),
    onBackground = Color(0xFF171B27),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171B27),
    surfaceVariant = Color(0xFFE9EDF5),
    onSurfaceVariant = Color(0xFF505A6D),
    outline = Color(0xFFB8C1D1),
    outlineVariant = Color(0xFFDCE2EC),
    error = Color(0xFFB32635),
    onError = Color.White,
    errorContainer = Color(0xFFFFDADF),
    onErrorContainer = Color(0xFF41000A)
)

// Each theme has its own type pairing and control geometry. Bundled fonts keep
// the visual identity consistent across Android devices.
private val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_bold, FontWeight.Bold)
)
private val LatoFamily = FontFamily(
    Font(R.font.lato_regular, FontWeight.Normal),
    Font(R.font.lato_semibold, FontWeight.SemiBold),
    Font(R.font.lato_bold, FontWeight.Bold)
)
private val SerifFamily = FontFamily(
    Font(R.font.noto_serif_regular, FontWeight.Normal),
    Font(R.font.noto_serif_bold, FontWeight.Bold)
)
private val TechnicalFamily = FontFamily(
    Font(R.font.technical_mono_regular, FontWeight.Normal),
    Font(R.font.technical_mono_bold, FontWeight.Bold)
)

private val ZenvyraTypography = Typography(
    displayLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 52.sp, lineHeight = 60.sp, letterSpacing = (-1.2).sp),
    displayMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 48.sp, letterSpacing = (-0.8).sp),
    displaySmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 44.sp, letterSpacing = (-0.6).sp),
    headlineLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = (-0.55).sp),
    headlineMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 30.sp, letterSpacing = (-0.45).sp),
    headlineSmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.25).sp),
    titleLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 25.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 21.sp, letterSpacing = 0.05.sp),
    titleSmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = InterFamily, fontSize = 14.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = InterFamily, fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontFamily = InterFamily, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.25.sp)
)

private fun typographyFor(mode: ThemeMode): Typography {
    val heading = when (mode) {
        ThemeMode.MEDIEVAL, ThemeMode.STEAMPUNK -> SerifFamily
        ThemeMode.SCI_FI -> TechnicalFamily
        ThemeMode.CYBERPUNK -> InterFamily
        ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.AMOLED -> LatoFamily
    }
    val body = when (mode) {
        ThemeMode.SCI_FI -> InterFamily
        ThemeMode.MEDIEVAL, ThemeMode.STEAMPUNK -> LatoFamily
        else -> heading
    }
    return ZenvyraTypography.copy(
        displayLarge = ZenvyraTypography.displayLarge.copy(fontFamily = heading),
        displayMedium = ZenvyraTypography.displayMedium.copy(fontFamily = heading),
        displaySmall = ZenvyraTypography.displaySmall.copy(fontFamily = heading),
        headlineLarge = ZenvyraTypography.headlineLarge.copy(fontFamily = heading),
        headlineMedium = ZenvyraTypography.headlineMedium.copy(fontFamily = heading),
        headlineSmall = ZenvyraTypography.headlineSmall.copy(fontFamily = heading),
        titleLarge = ZenvyraTypography.titleLarge.copy(fontFamily = heading),
        titleMedium = ZenvyraTypography.titleMedium.copy(fontFamily = heading),
        titleSmall = ZenvyraTypography.titleSmall.copy(fontFamily = heading),
        bodyLarge = ZenvyraTypography.bodyLarge.copy(fontFamily = body),
        bodyMedium = ZenvyraTypography.bodyMedium.copy(fontFamily = body),
        bodySmall = ZenvyraTypography.bodySmall.copy(fontFamily = body),
        labelLarge = ZenvyraTypography.labelLarge.copy(fontFamily = heading, letterSpacing = if (mode == ThemeMode.SCI_FI || mode == ThemeMode.CYBERPUNK) 0.8.sp else 0.1.sp),
        labelMedium = ZenvyraTypography.labelMedium.copy(fontFamily = heading),
        labelSmall = ZenvyraTypography.labelSmall.copy(fontFamily = body)
    )
}

private fun shapesFor(mode: ThemeMode): Shapes = when (mode) {
    ThemeMode.MEDIEVAL -> Shapes(
        // Softened shield-like radii; feels carved rather than plastic.
        extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp), large = RoundedCornerShape(16.dp), extraLarge = RoundedCornerShape(22.dp)
    )
    ThemeMode.STEAMPUNK -> Shapes(
        // Heavier, industrial panels with generous but still mechanical radii.
        extraSmall = RoundedCornerShape(6.dp), small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(18.dp), extraLarge = RoundedCornerShape(24.dp)
    )
    ThemeMode.SCI_FI -> Shapes(
        // Angular HUD language: cut corners communicate "system interface".
        extraSmall = CutCornerShape(3.dp), small = CutCornerShape(5.dp),
        medium = CutCornerShape(8.dp), large = CutCornerShape(11.dp), extraLarge = CutCornerShape(14.dp)
    )
    ThemeMode.CYBERPUNK -> Shapes(
        // Aggressive diagonal cuts + residual rounding for neon-edge feel.
        extraSmall = CutCornerShape(topStart = 2.dp, bottomEnd = 6.dp),
        small = CutCornerShape(topStart = 4.dp, bottomEnd = 10.dp),
        medium = CutCornerShape(topStart = 6.dp, bottomEnd = 14.dp),
        large = CutCornerShape(topStart = 8.dp, bottomEnd = 18.dp),
        extraLarge = CutCornerShape(topStart = 10.dp, bottomEnd = 22.dp)
    )
    ThemeMode.AMOLED -> Shapes(
        // Precise, modern, slightly tighter than standard Material.
        extraSmall = RoundedCornerShape(5.dp), small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(18.dp), extraLarge = RoundedCornerShape(24.dp)
    )
    ThemeMode.DARK, ThemeMode.LIGHT -> Shapes(
        // Soft, comfortable, classic Material 3 radii.
        extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(22.dp), extraLarge = RoundedCornerShape(28.dp)
    )
}

@Composable
fun ZenvyraTheme(
    themeMode: ThemeMode = ThemeMode.AMOLED,
    content: @Composable () -> Unit
) {
    val dark = themeMode != ThemeMode.LIGHT
    val colors = when (themeMode) {
        ThemeMode.AMOLED -> AmoledColors
        ThemeMode.DARK -> DarkColors
        ThemeMode.LIGHT -> LightColors
        ThemeMode.MEDIEVAL -> MedievalColors
        ThemeMode.SCI_FI -> SciFiColors
        ThemeMode.STEAMPUNK -> SteampunkColors
        ThemeMode.CYBERPUNK -> CyberpunkColors
    }
    val view = LocalView.current
    val context = LocalContext.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(
        colorScheme = colors,
        typography = typographyFor(themeMode),
        shapes = shapesFor(themeMode)
    ) {
        CompositionLocalProvider(
            LocalContentColor provides colors.onBackground,
            LocalZenvyraThemeMode provides themeMode,
            content = content
        )
    }
}

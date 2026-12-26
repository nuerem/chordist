package com.fretflow.app.core.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fretflow.app.R
import com.fretflow.app.domain.model.AppThemeMode

/** Studio palette: OLED canvas, sapphire primary, spruce-amber secondary. */
object StudioColors {
    val Canvas = Color(0xFF0A0C10)
    val SurfacePrimary = Color(0xFF12161E)
    val SurfaceElevated = Color(0xFF181E2A)
    val GlassFill = Color(0xC7181E2A)
    val GlassBorder = Color.White.copy(alpha = 0.08f)
    val TextPrimary = Color(0xFFF4F7FB)
    val TextSecondary = Color(0xFF8D97A8)
    val TextTertiary = Color(0xFF5B6577)
    val Sapphire = Color(0xFF2E8BFF)
    val SpruceAmber = Color(0xFFF5A623)
    val Success = Color(0xFF18C97E)
    val Error = Color(0xFFF05252)
    val InkOnLight = Color(0xFF10141B)
    val LightCanvas = Color(0xFFF2F4F7)
    val LightSurface = Color(0xFFFFFFFF)
    val LightText = Color(0xFF141A24)
    val LightSecondary = Color(0xFF5B6577)
    val Finger1 = Color(0xFF3B82F6)
    val Finger2 = Color(0xFF10B981)
    val Finger3 = Color(0xFFF59E0B)
    val Finger4 = Color(0xFFEF4444)
    val Thumb = Color(0xFFA855F7)
    val OpenString = Color(0xFF22D3EE)
    val MutedString = Color(0xFF64748B)

    fun fingerColor(finger: Int): Color = when (finger) {
        1 -> Finger1; 2 -> Finger2; 3 -> Finger3; 4 -> Finger4; else -> Thumb
    }
    val FingerNames = mapOf(1 to "Index", 2 to "Middle", 3 to "Ring", 4 to "Pinky")
}

val InterFamily = FontFamily(
    Font(R.font.inter_variable, FontWeight.Normal),
    Font(R.font.inter_variable, FontWeight.Medium),
    Font(R.font.inter_variable, FontWeight.SemiBold),
    Font(R.font.inter_variable, FontWeight.Bold),
)
val JakartaFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_variable, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_variable, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_variable, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_variable, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_variable, FontWeight.ExtraBold),
)
val MonoFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

fun studioTypography(): Typography {
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = JakartaFamily, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 40.sp),
        headlineLarge = base.headlineLarge.copy(fontFamily = JakartaFamily, fontWeight = FontWeight.Bold, fontSize = 27.sp, lineHeight = 33.sp),
        headlineMedium = base.headlineMedium.copy(fontFamily = JakartaFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
        titleLarge = base.titleLarge.copy(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
        titleMedium = base.titleMedium.copy(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
        bodyLarge = base.bodyLarge.copy(fontFamily = InterFamily, fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = base.bodyMedium.copy(fontFamily = InterFamily, fontSize = 13.5.sp, lineHeight = 20.sp),
        bodySmall = base.bodySmall.copy(fontFamily = InterFamily, fontSize = 12.sp, lineHeight = 17.sp),
        labelLarge = base.labelLarge.copy(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
        labelMedium = base.labelMedium.copy(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 11.5.sp, letterSpacing = 0.4.sp),
        labelSmall = base.labelSmall.copy(fontFamily = JakartaFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.2.sp),
    )
}

data class StudioGlass(val borderWidth: androidx.compose.ui.unit.Dp = 1.dp)

val LocalStudioDark = staticCompositionLocalOf { true }

private val DarkScheme = darkColorScheme(
    primary = StudioColors.Sapphire, onPrimary = Color.White,
    secondary = StudioColors.SpruceAmber, onSecondary = Color(0xFF1A1206),
    background = StudioColors.Canvas, onBackground = StudioColors.TextPrimary,
    surface = StudioColors.SurfacePrimary, onSurface = StudioColors.TextPrimary,
    surfaceVariant = StudioColors.SurfaceElevated, onSurfaceVariant = StudioColors.TextSecondary,
    outline = StudioColors.GlassBorder, error = StudioColors.Error,
)
private val LightScheme = lightColorScheme(
    primary = StudioColors.Sapphire, onPrimary = Color.White,
    secondary = StudioColors.SpruceAmber, onSecondary = Color(0xFF1A1206),
    background = StudioColors.LightCanvas, onBackground = StudioColors.LightText,
    surface = StudioColors.LightSurface, onSurface = StudioColors.LightText,
    surfaceVariant = Color(0xFFE8ECF2), onSurfaceVariant = StudioColors.LightSecondary,
    outline = Color(0x142A3448), error = StudioColors.Error,
)

@Composable
fun FretFlowTheme(mode: AppThemeMode, content: @Composable () -> Unit) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (mode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }
    CompositionLocalProvider(LocalStudioDark provides dark) {
        MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, typography = studioTypography(), content = content)
    }
}

@Composable
fun isStudioDark(): Boolean = LocalStudioDark.current

/** Tabular numerals style for BPM / cents / Hz readouts. */
fun tabularStyle(size: Float = 14f, weight: FontWeight = FontWeight.SemiBold) = TextStyle(
    fontFamily = MonoFamily, fontSize = size.sp, fontWeight = weight,
    fontFeatureSettings = "tnum",
)

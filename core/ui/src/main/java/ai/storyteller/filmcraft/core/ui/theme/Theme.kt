package ai.storyteller.filmcraft.core.ui.theme

import ai.storyteller.filmcraft.core.model.AppThemeMode
import ai.storyteller.filmcraft.core.ui.R
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object FilmCraftColors {
    val BgObsidian = Color(0xFF0E0E13)
    val BgAmoled = Color(0xFF000000)
    val BgPanel = Color(0xFF171720)
    val BgElevated = Color(0xFF22222E)
    val BgTrack = Color(0xFF121219)
    val BorderSubtle = Color(0xFF2E2E3D)

    val VioletPrimary = Color(0xFF8B5CF6)
    val VioletBright = Color(0xFFA78BFA)
    val VioletDeep = Color(0xFF5B21B6)

    val TealAudio = Color(0xFF2DD4BF)
    val AmberMarker = Color(0xFFF59E0B)
    val RoseDanger = Color(0xFFF43F5E)
    val EmeraldOk = Color(0xFF10B981)

    val TextPrimary = Color(0xFFF4F4F8)
    val TextSecondary = Color(0xFFA8A8BD)
    val TextMuted = Color(0xFF72728A)
}

val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

val JetBrainsMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal)
)

val NotoSerifFamily = FontFamily(
    Font(R.font.noto_serif, FontWeight.Normal)
)

private val FallbackDarkScheme = darkColorScheme(
    primary = FilmCraftColors.VioletPrimary,
    onPrimary = Color.White,
    primaryContainer = FilmCraftColors.VioletDeep,
    onPrimaryContainer = Color.White,
    secondary = FilmCraftColors.TealAudio,
    onSecondary = Color(0xFF052420),
    tertiary = FilmCraftColors.AmberMarker,
    background = FilmCraftColors.BgObsidian,
    onBackground = FilmCraftColors.TextPrimary,
    surface = FilmCraftColors.BgPanel,
    onSurface = FilmCraftColors.TextPrimary,
    surfaceVariant = FilmCraftColors.BgElevated,
    onSurfaceVariant = FilmCraftColors.TextSecondary,
    outline = FilmCraftColors.BorderSubtle,
    error = FilmCraftColors.RoseDanger
)

private val FallbackLightScheme = lightColorScheme(
    primary = Color(0xFF6D28D9),
    onPrimary = Color.White,
    secondary = Color(0xFF0D9488),
    background = Color(0xFFF8F8FC),
    surface = Color.White,
    surfaceVariant = Color(0xFFEEEEF6)
)

private val FilmCraftTypography = Typography(
    titleLarge = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Normal, fontSize = 13.sp),
    labelLarge = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
    labelSmall = TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp)
)

@Composable
fun FilmCraftTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.DARK, AppThemeMode.AMOLED -> true
        AppThemeMode.LIGHT -> false
    }

    val context = LocalContext.current
    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        useDark -> FallbackDarkScheme
        else -> FallbackLightScheme
    }

    val finalScheme = if (themeMode == AppThemeMode.AMOLED && useDark) {
        baseScheme.copy(background = Color.Black, surface = Color(0xFF0A0A0E))
    } else if (useDark) {
        baseScheme.copy(background = FilmCraftColors.BgObsidian, surface = FilmCraftColors.BgPanel)
    } else {
        baseScheme
    }

    MaterialTheme(
        colorScheme = finalScheme,
        typography = FilmCraftTypography,
        content = content
    )
}

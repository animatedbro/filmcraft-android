package ai.storyteller.filmcraft.ui.theme

import ai.storyteller.filmcraft.R
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object FilmCraftColors {
    val BgObsidian = Color(0xFF0E0E13)
    val BgPanel = Color(0xFF171720)
    val BgElevated = Color(0xFF22222E)
    val BgTrack = Color(0xFF13131B)
    val BorderSubtle = Color(0xFF2C2C3A)

    val VioletPrimary = Color(0xFF8B5CF6)
    val VioletBright = Color(0xFFA78BFA)
    val VioletDeep = Color(0xFF5B21B6)

    val TealAudio = Color(0xFF2DD4BF)
    val AmberMarker = Color(0xFFF59E0B)
    val RoseDanger = Color(0xFFF43F5E)
    val EmeraldOk = Color(0xFF10B981)

    val TextPrimary = Color(0xFFF4F4F8)
    val TextSecondary = Color(0xFFA1A1B5)
    val TextMuted = Color(0xFF6B6B80)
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

private val FilmCraftDarkScheme = darkColorScheme(
    primary = FilmCraftColors.VioletPrimary,
    onPrimary = Color.White,
    primaryContainer = FilmCraftColors.VioletDeep,
    onPrimaryContainer = Color.White,
    secondary = FilmCraftColors.TealAudio,
    onSecondary = Color(0xFF062420),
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

private val FilmCraftTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp
    )
)

@Composable
fun FilmCraftTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FilmCraftDarkScheme,
        typography = FilmCraftTypography,
        content = content
    )
}

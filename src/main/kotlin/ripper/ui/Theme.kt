package ripper.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.sp
import ripper.domain.Appearance

/** Petrol like the coating of a disc, violet like the 405 nm laser that writes it. */
@Immutable
data class Palette(
    val isDark: Boolean,
    val ground: Color,
    val well: Color,
    val raised: Color,
    val track: Color,
    val episode: Color,
    val laser: Color,
    val onLaser: Color,
    val text: Color,
    val soft: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val sheen: Color,
)

val DarkPalette =
    Palette(
        isDark = true,
        ground = Color(0xFF0C3036),
        well = Color(0xFF08262B),
        raised = Color(0xFF15434A),
        track = Color(0xFF1B4D54),
        episode = Color(0xFF2F7078),
        laser = Color(0xFFBBA2FF),
        onLaser = Color(0xFF22124F),
        text = Color(0xFFEAF6F3),
        soft = Color(0xFFA3C4C3),
        success = Color(0xFF9BE3B4),
        warning = Color(0xFFFFD27D),
        error = Color(0xFFFFA396),
        sheen = Color.White.copy(alpha = 0.13f),
    )

/** The label side of the disc: pale mint, white wells, and accents dark enough to read. */
val LightPalette =
    Palette(
        isDark = false,
        ground = Color(0xFFE3EEEC),
        well = Color(0xFFFFFFFF),
        raised = Color(0xFFCBDFDD),
        track = Color(0xFFCADAD9),
        episode = Color(0xFF8DBDBF),
        laser = Color(0xFF6540C9),
        onLaser = Color(0xFFFFFFFF),
        text = Color(0xFF0C3036),
        soft = Color(0xFF42646A),
        success = Color(0xFF13683F),
        warning = Color(0xFF7F4E00),
        error = Color(0xFFB0281C),
        sheen = Color.White.copy(alpha = 0.45f),
    )

private val LocalPalette = staticCompositionLocalOf { DarkPalette }

val palette: Palette
    @Composable @ReadOnlyComposable
    get() = LocalPalette.current

private val Display =
    FontFamily(
        Font("font/red-hat-display-600.ttf", FontWeight.SemiBold),
        Font("font/red-hat-display-700.ttf", FontWeight.Bold),
    )
private val Body =
    FontFamily(
        Font("font/red-hat-text-400.ttf", FontWeight.Normal),
        Font("font/red-hat-text-500.ttf", FontWeight.Medium),
        Font("font/red-hat-text-600.ttf", FontWeight.SemiBold),
    )
private const val TABULAR = "tnum"

private val Type =
    Typography().run {
        copy(
            displayMedium =
                TextStyle(
                    fontFamily = Display,
                    fontWeight = FontWeight.Bold,
                    fontSize = 50.sp,
                    lineHeight = 52.sp,
                    fontFeatureSettings = TABULAR,
                ),
            headlineMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 27.sp, lineHeight = 33.sp),
            headlineSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 27.sp),
            titleLarge =
                TextStyle(
                    fontFamily = Display,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 22.sp,
                    lineHeight = 26.sp,
                    fontFeatureSettings = TABULAR,
                ),
            bodyLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 21.sp),
            bodyMedium = TextStyle(fontFamily = Body, fontSize = 14.sp, lineHeight = 20.sp),
            bodySmall = TextStyle(fontFamily = Body, fontSize = 13.sp, lineHeight = 17.sp, fontFeatureSettings = TABULAR),
            labelLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
        )
    }

@Composable
fun RipperTheme(
    appearance: Appearance = Appearance.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark =
        when (appearance) {
            Appearance.SYSTEM -> isSystemInDarkTheme()
            Appearance.LIGHT -> false
            Appearance.DARK -> true
        }
    val palette = if (dark) DarkPalette else LightPalette
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = palette.toColorScheme(), typography = Type, content = content)
    }
}

private fun Palette.toColorScheme() =
    (if (isDark) darkColorScheme() else lightColorScheme()).copy(
        primary = laser,
        onPrimary = onLaser,
        background = ground,
        onBackground = text,
        surface = ground,
        onSurface = text,
        onSurfaceVariant = soft,
        // Menus and dialogs: lighter than the ground in both appearances
        surfaceContainer = if (isDark) raised else well,
        surfaceContainerHigh = if (isDark) raised else well,
        inverseSurface = text,
        inverseOnSurface = ground,
        error = error,
        outline = episode,
    )

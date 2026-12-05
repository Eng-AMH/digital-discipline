package app.kerno.digitaldiscipline.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Kerno's visual language: warm paper in light, near-black in dark, one
 * confident indigo used only where it carries meaning (the score, the primary
 * action, an app that is still inside its limit) and red reserved for a limit
 * that is actually reached. Numbers are large and tight; labels are small,
 * quiet and set in the same weight as the data they describe.
 */
private val Indigo = Color(0xFF1E3AE0)
private val IndigoDim = Color(0xFFA9B7FF)

private val LightColors = lightColorScheme(
    primary = Indigo,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE3E7FF),
    onPrimaryContainer = Color(0xFF0B1B66),
    secondary = Color(0xFF4A4F5C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8E8E4),
    onSecondaryContainer = Color(0xFF1B1D21),
    tertiary = Color(0xFF00696B),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F6F3),
    onBackground = Color(0xFF14161A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF14161A),
    surfaceVariant = Color(0xFFEDEDE8),
    onSurfaceVariant = Color(0xFF5C616B),
    surfaceContainerLow = Color(0xFFFBFBF8),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF1F1EC),
    outline = Color(0xFFB9BCC4),
    outlineVariant = Color(0xFFE3E3DE),
    error = Color(0xFFC0271F),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBE4E2),
    onErrorContainer = Color(0xFF5C0F0B)
)

private val DarkColors = darkColorScheme(
    primary = IndigoDim,
    onPrimary = Color(0xFF071A6B),
    primaryContainer = Color(0xFF1A2A7A),
    onPrimaryContainer = Color(0xFFDDE2FF),
    secondary = Color(0xFFC3C6D0),
    onSecondary = Color(0xFF2A2E37),
    secondaryContainer = Color(0xFF23262D),
    onSecondaryContainer = Color(0xFFE4E5EA),
    tertiary = Color(0xFF4CDADC),
    onTertiary = Color(0xFF003737),
    background = Color(0xFF0D0E11),
    onBackground = Color(0xFFECEDF1),
    surface = Color(0xFF15171C),
    onSurface = Color(0xFFECEDF1),
    surfaceVariant = Color(0xFF23262D),
    onSurfaceVariant = Color(0xFFA8ACB6),
    surfaceContainerLow = Color(0xFF12141A),
    surfaceContainer = Color(0xFF15171C),
    surfaceContainerHigh = Color(0xFF1C1F26),
    outline = Color(0xFF4A4E58),
    outlineVariant = Color(0xFF2A2E36),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF5C0F0B),
    errorContainer = Color(0xFF3B1512),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val BaseTypography = Typography()

private val KernoTypography = BaseTypography.copy(
    displayLarge = TextStyle(fontSize = 56.sp, lineHeight = 58.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1.5).sp),
    displayMedium = TextStyle(fontSize = 44.sp, lineHeight = 46.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp)
)

private val KernoShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

/** The single theme every screen uses. */
@Composable
fun KernoTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = KernoTypography,
        shapes = KernoShapes,
        content = content
    )
}

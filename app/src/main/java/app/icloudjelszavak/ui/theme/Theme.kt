package app.icloudjelszavak.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Teal = Color(0xFF0E6E6A)
private val TealDark = Color(0xFF7DCEC8)
private val Ink = Color(0xFF14201F)
private val Paper = Color(0xFFF3F7F6)
private val Night = Color(0xFF101414)

private val LightColors = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB7E6E2),
    onPrimaryContainer = Color(0xFF00201E),
    background = Paper,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Color(0xFFE1ECEA),
    onSurfaceVariant = Color(0xFF3C4A48),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFF9DEDC),
)

private val DarkColors = darkColorScheme(
    primary = TealDark,
    onPrimary = Color(0xFF003735),
    primaryContainer = Color(0xFF0E4F4C),
    onPrimaryContainer = Color(0xFFB7E6E2),
    background = Night,
    onBackground = Color(0xFFE4EEEC),
    surface = Color(0xFF1A2222),
    onSurface = Color(0xFFE4EEEC),
    surfaceVariant = Color(0xFF2A3534),
    onSurfaceVariant = Color(0xFFB7C7C4),
    error = Color(0xFFF2B8B5),
    errorContainer = Color(0xFF8C1D18),
)

@Composable
fun IcloudJelszavakTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}

package ch.wolffson.tandoor2bring

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Farbpalette aus dem Tandoor-Logo und PWA-Manifest
val TandoorOrange = Color(0xFFFF6F00)
val TandoorAmber = Color(0xFFFFCB76)
val TandoorSand = Color(0xFFDDBF86)
val TandoorYellow = Color(0xFFFFD100)
val TandoorDark = Color(0xFF161616)

private val LightScheme = lightColorScheme(
    primary = TandoorOrange,
    onPrimary = TandoorDark,
    primaryContainer = TandoorAmber,
    onPrimaryContainer = Color(0xFF4A2800),
    secondary = TandoorSand,
    onSecondary = TandoorDark,
    secondaryContainer = Color(0xFFF3E3C3),
    onSecondaryContainer = Color(0xFF3E2E12),
    tertiary = TandoorYellow,
    onTertiary = TandoorDark,
    background = Color(0xFFFFFBF2),
    onBackground = Color(0xFF1C1B17),
    surface = Color(0xFFFFFBF2),
    onSurface = Color(0xFF1C1B17),
    surfaceVariant = Color(0xFFF0E4CC),
    onSurfaceVariant = Color(0xFF4F4636),
    outline = Color(0xFF817567)
)

private val DarkScheme = darkColorScheme(
    primary = TandoorAmber,
    onPrimary = Color(0xFF3F2500),
    primaryContainer = Color(0xFF8A4A00),
    onPrimaryContainer = Color(0xFFFFDCBB),
    secondary = TandoorSand,
    onSecondary = Color(0xFF3A2F16),
    secondaryContainer = Color(0xFF52452A),
    onSecondaryContainer = Color(0xFFF8E2B8),
    tertiary = TandoorYellow,
    onTertiary = Color(0xFF3A3000),
    background = TandoorDark,
    onBackground = Color(0xFFE8E1D9),
    surface = Color(0xFF1E1C18),
    onSurface = Color(0xFFE8E1D9),
    surfaceVariant = Color(0xFF4F4636),
    onSurfaceVariant = Color(0xFFD3C6B0),
    outline = Color(0xFF9C8F7C)
)

@Composable
fun TandoorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkScheme else LightScheme,
        content = content
    )
}

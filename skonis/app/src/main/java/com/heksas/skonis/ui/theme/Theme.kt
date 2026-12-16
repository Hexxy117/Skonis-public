package com.heksas.skonis.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightBistro = lightColorScheme(
    primary = BistroNavy, onPrimary = BistroCream,
    primaryContainer = Color(0xFFE0E7EB), onPrimaryContainer = BistroNavy,
    secondary = BistroBrass, onSecondary = Color.White,
    secondaryContainer = Color(0xFFEEE3D0), onSecondaryContainer = Color(0xFF3A2F20),
    tertiary = BistroNavy, onTertiary = BistroCream,
    background = BistroCream, onBackground = BistroInk,
    surface = BistroCream, onSurface = BistroInk,
    surfaceVariant = Color(0xFFEEE9DF), onSurfaceVariant = BistroMuted,
    surfaceTint = Color.Transparent,
    surfaceDim = Color(0xFFE9E3D8), surfaceBright = Color(0xFFFCF9F2),
    surfaceContainerLowest = Color(0xFFFCF9F2), surfaceContainerLow = BistroCream,
    surfaceContainer = Color(0xFFF2EDE3), surfaceContainerHigh = Color(0xFFEEE8DE),
    surfaceContainerHighest = Color(0xFFE8E1D6),
    outline = Color(0xFF897B65), outlineVariant = BistroRule,
    error = Color(0xFF9D302C), onError = Color.White,
    errorContainer = Color(0xFFF8DEDA), onErrorContainer = Color(0xFF6F211D)
)
private val DarkBistro = darkColorScheme(
    primary = Color(0xFFC8DCEB), onPrimary = BistroNavy,
    primaryContainer = Color(0xFF2B4357), onPrimaryContainer = BistroCream,
    secondary = Color(0xFFD4B986), onSecondary = Color(0xFF30291D),
    secondaryContainer = Color(0xFF453B2B), onSecondaryContainer = Color(0xFFF0DFBE),
    tertiary = Color(0xFFC8DCEB), onTertiary = BistroNavy,
    background = Color(0xFF18232D), onBackground = BistroCream,
    surface = Color(0xFF18232D), onSurface = BistroCream,
    surfaceVariant = Color(0xFF293642), onSurfaceVariant = Color(0xFFBDC8D0),
    surfaceTint = Color.Transparent,
    surfaceDim = Color(0xFF121C25), surfaceBright = Color(0xFF34404B),
    surfaceContainerLowest = Color(0xFF121C25), surfaceContainerLow = Color(0xFF1C2833),
    surfaceContainer = Color(0xFF22303B), surfaceContainerHigh = Color(0xFF293642),
    surfaceContainerHighest = Color(0xFF32404C),
    outline = Color(0xFFBBA887), outlineVariant = Color(0xFF726853),
    error = Color(0xFFFFB4A9), onError = Color(0xFF601B16),
    errorContainer = Color(0xFF73302A), onErrorContainer = Color(0xFFFFDAD3)
)
private val BistroShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp), small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp), large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(12.dp)
)

@Suppress("UNUSED_PARAMETER")
@Composable
fun SkonisTheme(
    darkTheme: Boolean = isSystemInDarkTheme(), dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    // Wallpaper-driven palettes would change the selected design; retain the named argument for old callers.
    MaterialTheme(colorScheme = if (darkTheme) DarkBistro else LightBistro,
        typography = Typography, shapes = BistroShapes) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
    }
}

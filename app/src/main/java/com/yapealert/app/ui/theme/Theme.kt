package com.yapealert.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val YapePurple = Color(0xFF742284)
val YapePurpleDark = Color(0xFF531460)
val YapePurpleLight = Color(0xFFF3E5F5)
val YapeTeal = Color(0xFF00BFA5)
val YapeTealDark = Color(0xFF008E76)
val StatusGreen = Color(0xFF1B873F)
val StatusAmber = Color(0xFFC27803)
val StatusRed = Color(0xFFC62828)

private val LightColors = lightColorScheme(
    primary = YapePurple,
    onPrimary = Color.White,
    primaryContainer = YapePurpleLight,
    onPrimaryContainer = Color(0xFF2D0036),
    secondary = YapeTealDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F5EF),
    onSecondaryContainer = Color(0xFF00201A),
    background = Color(0xFFF8F6FA),
    onBackground = Color(0xFF1D1B20),
    surface = Color.White,
    onSurface = Color(0xFF1D1B20),
    surfaceVariant = Color(0xFFEEE8F2),
    onSurfaceVariant = Color(0xFF4A4452)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFD89CE6),
    onPrimary = Color(0xFF3E004D),
    primaryContainer = YapePurpleDark,
    onPrimaryContainer = Color(0xFFF8D8FF),
    secondary = YapeTeal,
    onSecondary = Color(0xFF003730),
    secondaryContainer = Color(0xFF005046),
    onSecondaryContainer = Color(0xFFA7F3E5),
    background = Color(0xFF141118),
    onBackground = Color(0xFFE7E0EC),
    surface = Color(0xFF1D1922),
    onSurface = Color(0xFFE7E0EC),
    surfaceVariant = Color(0xFF2B2433),
    onSurfaceVariant = Color(0xFFCCC2D6)
)

@Composable
fun YapeAlertTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}

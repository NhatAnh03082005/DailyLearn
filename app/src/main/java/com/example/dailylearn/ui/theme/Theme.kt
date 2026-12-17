package com.example.dailylearn.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Indigo,
    onPrimary = White,
    primaryContainer = Lavender,
    onPrimaryContainer = Color(0xFF30246B),
    secondary = Color(0xFF425675),
    onSecondary = White,
    secondaryContainer = Color(0xFFDFE8FB),
    onSecondaryContainer = Color(0xFF243655),
    tertiary = Color(0xFF1B6B54),
    onTertiary = White,
    tertiaryContainer = Mint,
    onTertiaryContainer = Color(0xFF185342),
    background = Mist,
    onBackground = Ink,
    surface = White,
    onSurface = Ink,
    onSurfaceVariant = Slate,
    surfaceVariant = Color(0xFFE8EBF4),
    surfaceContainerLowest = White,
    surfaceContainerLow = Color(0xFFF8F9FD),
    surfaceContainer = Color(0xFFEDF0F8),
    surfaceContainerHigh = Color(0xFFE6EAF5),
    surfaceContainerHighest = Color(0xFFE0E5F0),
    outline = Color(0xFF69758E),
    outlineVariant = Color(0xFFD4DAE8),
    error = Color(0xFFA6263C),
    onError = White,
    errorContainer = Color(0xFFFCE3E7),
    onErrorContainer = Color(0xFF75162A),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFC6BEFF),
    onPrimary = Color(0xFF281D6B),
    primaryContainer = Color(0xFF3F3483),
    onPrimaryContainer = Color(0xFFEBE5FF),
    secondary = Color(0xFFBCCCEC),
    onSecondary = Color(0xFF203450),
    secondaryContainer = Color(0xFF324765),
    onSecondaryContainer = Color(0xFFDFE8FB),
    tertiary = Color(0xFF9CE1C7),
    onTertiary = Color(0xFF123C2F),
    tertiaryContainer = Color(0xFF214D40),
    onTertiaryContainer = Color(0xFFC1F5E0),
    background = Color(0xFF111625),
    onBackground = Color(0xFFE6E9F5),
    surface = Color(0xFF1A2234),
    onSurface = Color(0xFFE6E9F5),
    onSurfaceVariant = Color(0xFFBAC5DC),
    surfaceVariant = Color(0xFF303B52),
    surfaceContainerLowest = Color(0xFF101524),
    surfaceContainerLow = Color(0xFF171E30),
    surfaceContainer = Color(0xFF202A40),
    surfaceContainerHigh = Color(0xFF28334A),
    surfaceContainerHighest = Color(0xFF323E56),
    outline = Color(0xFF929DB8),
    outlineVariant = Color(0xFF3D4860),
    error = Color(0xFFFFB2BC),
    onError = Color(0xFF600C23),
    errorContainer = Color(0xFF71182D),
    onErrorContainer = Color(0xFFFFDBE0),
)

private val StudyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun DailyLearnTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = StudyTypography,
        shapes = StudyShapes,
        content = content,
    )
}

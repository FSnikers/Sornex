package dev.phoneagent.ui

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

val DeepBlue = Color(0xFF4D6BFE)
val DeepBlueDark = Color(0xFF7C93FF)

private val LightColors = lightColorScheme(
    primary = DeepBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8EDFF),
    onPrimaryContainer = Color(0xFF14308C),
    secondary = Color(0xFF5B6B8C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEEF2FF),
    onSecondaryContainer = Color(0xFF22315A),
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    surfaceVariant = Color(0xFFEEF1F6),
    onSurfaceVariant = Color(0xFF667085),
    surfaceDim = Color(0xFFDCE1E9),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFCFD),
    surfaceContainer = Color(0xFFF3F5F8),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFEEF1F6),
    inverseSurface = Color(0xFF1F2937),
    inverseOnSurface = Color(0xFFF9FAFB),
    inversePrimary = Color(0xFFAFC0FF),
    scrim = Color.Black,
    outline = Color(0xFFE4E7EC),
    outlineVariant = Color(0xFFEEF0F3),
    error = Color(0xFFE5484D),
    onError = Color.White,
    errorContainer = Color(0xFFFDECEC),
    onErrorContainer = Color(0xFF8B1A1D)
)

private val DarkColors = darkColorScheme(
    primary = DeepBlueDark,
    onPrimary = Color(0xFF0B1533),
    primaryContainer = Color(0xFF1E2C5C),
    onPrimaryContainer = Color(0xFFDCE3FF),
    secondary = Color(0xFFAAB8D8),
    onSecondary = Color(0xFF16213A),
    secondaryContainer = Color(0xFF222B40),
    onSecondaryContainer = Color(0xFFDCE3FF),
    background = Color(0xFF0E1117),
    onBackground = Color(0xFFF2F4F7),
    surface = Color(0xFF171B23),
    onSurface = Color(0xFFF2F4F7),
    surfaceVariant = Color(0xFF222836),
    onSurfaceVariant = Color(0xFF98A2B3),
    surfaceDim = Color(0xFF0B0E13),
    surfaceBright = Color(0xFF2A3140),
    surfaceContainerLowest = Color(0xFF0B0E13),
    surfaceContainerLow = Color(0xFF12161D),
    surfaceContainer = Color(0xFF171B23),
    surfaceContainerHigh = Color(0xFF1C212B),
    surfaceContainerHighest = Color(0xFF252C38),
    inverseSurface = Color(0xFFF2F4F7),
    inverseOnSurface = Color(0xFF1F2937),
    inversePrimary = Color(0xFF2E4CD6),
    scrim = Color.Black,
    outline = Color(0xFF2A3140),
    outlineVariant = Color(0xFF232936),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2A0A0B),
    errorContainer = Color(0xFF3A1B1D),
    onErrorContainer = Color(0xFFFFD6D6)
)

private val AppTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp
    ),
    titleLarge = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium
    )
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PhoneAgentTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}

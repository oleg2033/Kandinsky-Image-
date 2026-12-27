package ru.kandinsky.generator.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val KandinskyColors = darkColorScheme(
    primary = Color(0xFF8B5CF6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2E2352),
    onPrimaryContainer = Color(0xFFE9E1FF),
    secondary = Color(0xFF22D3EE),
    onSecondary = Color(0xFF06222B),
    secondaryContainer = Color(0xFF12303A),
    onSecondaryContainer = Color(0xFFCFF6FF),
    tertiary = Color(0xFFFFB454),
    onTertiary = Color(0xFF3A2200),
    background = Color(0xFF0E1014),
    onBackground = Color(0xFFE8EAF0),
    surface = Color(0xFF151821),
    onSurface = Color(0xFFE8EAF0),
    surfaceVariant = Color(0xFF1E2230),
    onSurfaceVariant = Color(0xFFA9B0C3),
    outline = Color(0xFF3A4154),
    outlineVariant = Color(0xFF2A3040),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2B0000),
    errorContainer = Color(0xFF3A1616),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val KandinskyTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun KandinskyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KandinskyColors,
        typography = KandinskyTypography,
        content = content
    )
}

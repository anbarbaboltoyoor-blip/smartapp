package ir.cmbtools.ledger.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Tiznet palette: signature emerald green on warm cream — «پول و سلامت مالی».
val PrimaryBrand = Color(0xFF067647)
val EmeraldSoft = Color(0xFF10B981)
val Cream = Color(0xFFFBF8F1)
val CreamDeep = Color(0xFFF3EFE4)
val AccentGreen = Color(0xFF16804A)
val AccentAmber = Color(0xFFB45F06)
val AccentRed = Color(0xFFCB3348)
val TextMuted = Color(0xFF5C665E)

private val LightColors = lightColorScheme(
    primary = Color(0xFF067647),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC7F2DF),
    onPrimaryContainer = Color(0xFF003824),
    secondary = Color(0xFF186B52),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD9F0E6),
    onSecondaryContainer = Color(0xFF0B2E22),
    tertiary = Color(0xFF8A6410),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE9C9),
    onTertiaryContainer = Color(0xFF2C1A00),
    background = Color(0xFFFBF8F1),
    onBackground = Color(0xFF191C1A),
    surface = Color(0xFFFFFDF9),
    onSurface = Color(0xFF191C1A),
    surfaceVariant = Color(0xFFEFF1EA),
    onSurfaceVariant = Color(0xFF555B54),
    outline = Color(0xFFC3C8BF),
    outlineVariant = Color(0xFFE3E6DE),
    error = Color(0xFFCB3348),
    onError = Color.White,
    errorContainer = Color(0xFFFFE5E8),
    onErrorContainer = Color(0xFF781D2C)
)

private fun base(size: Float, weight: FontWeight = FontWeight.Normal, lineHeightExtra: Float = 6f) =
    TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = (size + lineHeightExtra).sp
    )

private val AppTypography = Typography(
    displaySmall = base(34f, FontWeight.Bold),
    headlineMedium = base(29f, FontWeight.Bold),
    headlineSmall = base(25f, FontWeight.Bold),
    titleLarge = base(23f, FontWeight.Bold),
    titleMedium = base(19f, FontWeight.SemiBold),
    titleSmall = base(17f, FontWeight.SemiBold),
    bodyLarge = base(18f),
    bodyMedium = base(16f),
    bodySmall = base(14.5f),
    labelLarge = base(16f, FontWeight.SemiBold),
    labelMedium = base(14f),
    labelSmall = base(13f)
)

@Composable
fun CmbTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        content = content
    )
}

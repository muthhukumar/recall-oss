package com.muthukumar.recall.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muthukumar.recall.R

object RecallColors {
    val Bg = Color(0xFF0D0E14)
    val Surface = Color(0xFF161821)
    val SurfaceHigh = Color(0xFF20232F)
    val SurfaceHighest = Color(0xFF2A2E3C)
    val Outline = Color(0xFF2F3345)
    val OutlineStrong = Color(0xFF454A60)
    val Text = Color(0xFFECEDF4)
    val TextDim = Color(0xFFA2A6BB)
    val Primary = Color(0xFF8B7CFF)
    val Teal = Color(0xFF4DD7C0)
    val Amber = Color(0xFFFFB84D)
    val Danger = Color(0xFFFF5C6C)
    val Sage = Color(0xFF8DB89A)
}

val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_regular, FontWeight.Medium),
    Font(R.font.inter_bold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_bold, FontWeight.ExtraBold),
    Font(R.font.inter_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.inter_bold_italic, FontWeight.Bold, FontStyle.Italic),
)

private fun TextStyle.inter(weight: FontWeight? = null) =
    copy(fontFamily = Inter, fontWeight = weight ?: fontWeight)

private val base = Typography()

val RecallTypography = Typography(
    displayLarge = base.displayLarge.inter(FontWeight.Light),
    displayMedium = base.displayMedium.inter(FontWeight.Bold),
    displaySmall = base.displaySmall.inter(FontWeight.Bold),
    headlineLarge = base.headlineLarge.inter(FontWeight.Bold),
    headlineMedium = base.headlineMedium.inter(FontWeight.Bold),
    headlineSmall = base.headlineSmall.inter(FontWeight.SemiBold),
    titleLarge = base.titleLarge.inter(FontWeight.SemiBold),
    titleMedium = base.titleMedium.inter(FontWeight.SemiBold),
    titleSmall = base.titleSmall.inter(FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.inter(),
    bodyMedium = base.bodyMedium.inter(),
    bodySmall = base.bodySmall.inter(),
    labelLarge = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
    labelMedium = base.labelMedium.inter(FontWeight.Medium),
    labelSmall = base.labelSmall.inter(FontWeight.Medium),
)

val RecallShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Dark ink or white, whichever reads better on [c]. */
fun readableOn(c: Color): Color = if (c.luminance() > 0.4f) Color(0xFF111218) else Color.White

fun recallColorScheme(primary: Color = RecallColors.Sage): ColorScheme = darkColorScheme(
    primary = primary,
    onPrimary = readableOn(primary),
    primaryContainer = primary.copy(alpha = 0.22f).compositeOn(RecallColors.Surface),
    onPrimaryContainer = RecallColors.Text,
    secondary = RecallColors.Teal,
    onSecondary = Color(0xFF062520),
    secondaryContainer = RecallColors.SurfaceHighest,
    onSecondaryContainer = RecallColors.Text,
    tertiary = RecallColors.Amber,
    onTertiary = Color(0xFF2B1A00),
    tertiaryContainer = RecallColors.Amber.copy(alpha = 0.2f).compositeOn(RecallColors.Surface),
    onTertiaryContainer = RecallColors.Text,
    background = RecallColors.Bg,
    onBackground = RecallColors.Text,
    surface = RecallColors.Bg,
    onSurface = RecallColors.Text,
    surfaceVariant = RecallColors.SurfaceHigh,
    onSurfaceVariant = RecallColors.TextDim,
    surfaceTint = primary,
    surfaceBright = RecallColors.SurfaceHighest,
    surfaceDim = RecallColors.Bg,
    surfaceContainerLowest = RecallColors.Bg,
    surfaceContainerLow = RecallColors.Surface,
    surfaceContainer = RecallColors.Surface,
    surfaceContainerHigh = RecallColors.SurfaceHigh,
    surfaceContainerHighest = RecallColors.SurfaceHighest,
    inverseSurface = RecallColors.Text,
    inverseOnSurface = RecallColors.Bg,
    inversePrimary = primary,
    outline = RecallColors.OutlineStrong,
    outlineVariant = RecallColors.Outline,
    error = RecallColors.Danger,
    onError = Color.White,
    errorContainer = RecallColors.Danger.copy(alpha = 0.2f).compositeOn(RecallColors.Surface),
    onErrorContainer = RecallColors.Text,
    scrim = Color.Black,
)

private fun Color.compositeOn(bg: Color): Color {
    val a = alpha
    return Color(
        red = red * a + bg.red * (1 - a),
        green = green * a + bg.green * (1 - a),
        blue = blue * a + bg.blue * (1 - a),
        alpha = 1f,
    )
}

/** Standard back arrow. */
@Composable
fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
}

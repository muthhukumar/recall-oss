package com.muthukumar.recall.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muthukumar.recall.data.CardFormat
import com.muthukumar.recall.data.Source
import com.muthukumar.recall.data.SourceKind
import com.muthukumar.recall.design.RecallColors
import com.muthukumar.recall.design.RecallShapes
import com.muthukumar.recall.design.RecallTypography
import com.muthukumar.recall.design.recallColorScheme

val Accent get() = RecallColors.Sage

/**
 * Recall's muted palette: warm graphite surfaces, warm ink, and desaturated accents.
 */
object Flash {
    val Bg = Color(0xFF131417)
    val Surface = Color(0xFF191A1E)
    val SurfaceHigh = Color(0xFF202227)
    val SurfaceHighest = Color(0xFF2A2C31)
    val Outline = Color(0xFF2A2D33)
    val OutlineStrong = Color(0xFF3A3E46)
    val Text = Color(0xFFE9E7E2)
    val TextDim = Color(0xFF9C9FA6)
    val TextMuted = Color(0xFF6A6E76)
    val Red = Color(0xFFE7826D)
    val Danger = Color(0xFFEC5B44)
    val Green = Color(0xFF7DBE92)
    val Amber = Color(0xFFD9A847)
    val Sky = Color(0xFF8FA7BE)
    val Teal = Color(0xFF6CC2C2)
    val Flame = Color(0xFFE39A62)
    val Gold = Color(0xFFC9AE74)
    val Lime = Color(0xFFA9C27A)
    val Plum = Color(0xFFA996D6)
}

@Composable
fun FlashTheme(content: @Composable () -> Unit) {
    val scheme = recallColorScheme(Accent).copy(
        background = Flash.Bg, onBackground = Flash.Text, surface = Flash.Bg, onSurface = Flash.Text,
        surfaceVariant = Flash.SurfaceHigh, onSurfaceVariant = Flash.TextDim,
        surfaceContainerLowest = Flash.Bg, surfaceContainerLow = Flash.Surface, surfaceContainer = Flash.Surface,
        surfaceContainerHigh = Flash.SurfaceHigh, surfaceContainerHighest = Flash.SurfaceHighest,
        surfaceBright = Flash.SurfaceHighest, surfaceDim = Flash.Bg,
        primaryContainer = Accent.copy(alpha = 0.2f).compositeOver(Flash.Surface), onPrimaryContainer = Flash.Text,
        secondary = Flash.Teal, secondaryContainer = Flash.SurfaceHighest, onSecondaryContainer = Flash.Text,
        outline = Flash.OutlineStrong, outlineVariant = Flash.Outline,
        error = Flash.Danger, inverseSurface = Flash.Text, inverseOnSurface = Flash.Bg,
    )
    MaterialTheme(colorScheme = scheme, typography = RecallTypography, shapes = RecallShapes, content = content)
}

fun Color.compositeOver(bg: Color): Color = Color(
    red = red * alpha + bg.red * (1 - alpha), green = green * alpha + bg.green * (1 - alpha),
    blue = blue * alpha + bg.blue * (1 - alpha), alpha = 1f,
)

@OptIn(ExperimentalMaterial3Api::class)
private val SoftRipple = RippleConfiguration(
    color = Color.White,
    rippleAlpha = RippleAlpha(draggedAlpha = 0.04f, focusedAlpha = 0.04f, hoveredAlpha = 0.02f, pressedAlpha = 0.05f),
)

/** A surface that dips slightly while pressed: tactile feedback for every tap target. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PressSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    color: Color = Flash.Surface,
    border: BorderStroke? = BorderStroke(1.dp, Flash.Outline),
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "press")
    CompositionLocalProvider(LocalRippleConfiguration provides SoftRipple) {
        Surface(
            onClick = onClick, enabled = enabled, interactionSource = source, shape = shape, color = color, border = border,
            contentColor = Flash.Text,
            modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
            content = content,
        )
    }
}

@Composable
fun Chip(text: String, selected: Boolean, color: Color = Accent, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg by androidx.compose.animation.animateColorAsState(if (selected) color.copy(alpha = 0.22f) else Flash.Surface, tween(180), label = "chip")
    PressSurface(
        onClick = onClick, modifier = modifier, shape = CircleShape, color = bg,
        border = BorderStroke(1.dp, if (selected) color else Flash.Outline),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), color = if (selected) Flash.Text else Flash.TextDim,
            maxLines = 1, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
    }
}

/** Deck mastery: a ring that sweeps to its value. */
@Composable
fun MasteryRing(progress: Float, color: Color, size: Dp = 44.dp, stroke: Dp = 4.dp, content: @Composable () -> Unit = {}) {
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val p by animateFloatAsState(if (started) progress.coerceIn(0f, 1f) else 0f, tween(700), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val arc = Size(this.size.width - w, this.size.height - w)
            val tl = Offset(w / 2, w / 2)
            drawArc(Flash.SurfaceHighest, 0f, 360f, false, tl, arc, style = Stroke(w))
            if (p > 0f) drawArc(color, -90f, 360f * p, false, tl, arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }
}

/** A number that rolls up or down when it changes. */
@Composable
fun RollingNumber(value: Int, style: TextStyle, color: Color = Color.Unspecified) {
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            val up = targetState > initialState
            (slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { if (up) it else -it } + fadeIn(tween(180))) togetherWith
                (slideOutVertically(tween(180)) { if (up) -it else it } + fadeOut(tween(120)))
        },
        label = "number",
    ) { Text("$it", style = style, color = color) }
}

fun kindIcon(k: SourceKind): ImageVector = when (k) {
    SourceKind.VIDEO -> Icons.Outlined.PlayCircle
    SourceKind.ARTICLE -> Icons.AutoMirrored.Outlined.Article
    SourceKind.POST -> Icons.Outlined.ChatBubbleOutline
    SourceKind.PODCAST -> Icons.Outlined.Headphones
    SourceKind.BOOK -> Icons.AutoMirrored.Outlined.MenuBook
    SourceKind.NOTE -> Icons.AutoMirrored.Outlined.StickyNote2
    SourceKind.OTHER -> Icons.Outlined.Link
}

fun kindColor(k: SourceKind): Color = when (k) {
    SourceKind.VIDEO -> Flash.Red
    SourceKind.ARTICLE -> Flash.Sky
    SourceKind.POST -> Flash.Teal
    SourceKind.PODCAST -> Flash.Plum
    SourceKind.BOOK -> Flash.Amber
    SourceKind.NOTE -> Flash.Green
    SourceKind.OTHER -> Flash.TextDim
}

fun Source.label(): String = title.ifBlank { author.ifBlank { url.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/') } }

/** Where a card came from; tap to open it (at the right moment for YouTube). */
@Composable
fun SourceChip(source: Source, timestamp: String = "", modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val url = CardFormat.openUrl(source, timestamp)
    val c = kindColor(source.kind)
    PressSurface(
        onClick = { url?.let { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } },
        enabled = url != null, shape = CircleShape, color = c.copy(alpha = 0.12f), border = BorderStroke(1.dp, c.copy(alpha = 0.35f)),
        modifier = modifier,
    ) {
        Row(Modifier.padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(kindIcon(source.kind), null, tint = c, modifier = Modifier.size(16.dp))
            Text(
                "  " + source.label() + if (timestamp.isNotBlank()) " · $timestamp" else "",
                style = MaterialTheme.typography.labelMedium, color = Flash.Text,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 260.dp),
            )
        }
    }
}

/** Fades and lifts content in once, staggered by [index], so lists settle in rather than pop. */
@Composable
fun Modifier.appear(index: Int = 0): Modifier {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay((index.coerceAtMost(8) * 35).toLong()); shown = true }
    val t by animateFloatAsState(if (shown) 1f else 0f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow), label = "appear")
    return graphicsLayer { alpha = t; translationY = (1f - t) * 24.dp.toPx() }
}

/** Small uppercase section label in the muted palette. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = Flash.TextMuted, letterSpacing = 1.sp,
        modifier = modifier.padding(start = 4.dp, top = 8.dp, bottom = 6.dp), maxLines = 1)
}

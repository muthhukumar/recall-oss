package com.muthukumar.recall.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.recall.data.Card
import com.muthukumar.recall.data.Deck
import com.muthukumar.recall.data.Rating
import com.muthukumar.recall.data.Srs

private fun ratingColor(r: Rating) = when (r) {
    Rating.AGAIN -> Flash.Red
    Rating.HARD -> Flash.Amber
    Rating.GOOD -> Flash.Green
    Rating.EASY -> Flash.Sky
}

@Composable
fun ReviewScreen(vm: FlashViewModel, onClose: () -> Unit) {
    val session by vm.session.collectAsStateWithLifecycle()
    val decks by vm.decks.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val s = session ?: run { LaunchedEffect(Unit) { onClose() }; return }
    val byDeck = decks.orEmpty().associateBy { it.id }
    val title = when (val sc = s.scope) {
        Scope.All -> "All decks"
        is Scope.OfDeck -> byDeck[sc.id]?.title ?: "Deck"
        is Scope.OfTag -> "#${sc.tag}"
    }
    val progress by animateFloatAsState(if (s.queue.isEmpty()) 0f else s.index / s.queue.size.toFloat(), tween(300), label = "progress")

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close") }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                if (s.practice) Text("Practice · doesn't change the schedule", style = MaterialTheme.typography.labelSmall, color = Flash.TextMuted)
            }
            if (!s.done) Text("${s.index + 1} / ${s.queue.size}", color = Flash.TextDim, style = MaterialTheme.typography.labelLarge)
            IconButton(onClick = vm::undo, enabled = s.last != null) {
                Icon(Icons.AutoMirrored.Outlined.Undo, "Undo", tint = if (s.last != null) Flash.TextDim else Flash.Outline)
            }
        }
        LinearProgressIndicator(
            progress = { progress }, color = Accent, trackColor = Flash.SurfaceHigh, drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )

        AnimatedContent(
            targetState = if (s.done) null else s.index to s.currentId,
            transitionSpec = {
                if (targetState == null) (fadeIn(tween(250)) + scaleIn(tween(300), initialScale = 0.9f)) togetherWith fadeOut(tween(150))
                else {
                    val back = (initialState?.first ?: -1) > (targetState?.first ?: 0)
                    (slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { w -> if (back) -w else w / 3 } + fadeIn(tween(200)) +
                        scaleIn(tween(250), initialScale = 0.94f)) togetherWith
                        (slideOutHorizontally(tween(220)) { w -> if (back) w else -w } + fadeOut(tween(200)))
                }
            },
            label = "review-card",
            modifier = Modifier.weight(1f),
        ) { state ->
            if (state == null) {
                Finished(s, vm, onClose)
            } else {
                val card = cards.firstOrNull { it.id == state.second }
                if (card == null) {
                    LaunchedEffect(state) { vm.rate(Rating.GOOD) }
                } else {
                    CardTurn(card, byDeck[card.deckId], s.practice, onRate = vm::rate,
                        onDeepDive = { text -> vm.saveDeepDive(card.id, text) })
                }
            }
        }
    }
}

/** One card: tap to flip, then rate. */
@Composable
private fun CardTurn(card: Card, deck: Deck?, practice: Boolean, onRate: (Rating) -> Unit, onDeepDive: (String) -> Unit) {
    var flipped by rememberSaveable(card.id) { mutableStateOf(false) }
    var deep by rememberSaveable(card.id) { mutableStateOf(false) }
    if (deep) DeepDiveSheet(card, deck, onSave = onDeepDive, onDismiss = { deep = false })
    val haptic = LocalHapticFeedback.current
    Column(Modifier.fillMaxSize()) {
        FlipCard(card, deck, flipped, Modifier.weight(1f).padding(horizontal = 20.dp, vertical = 16.dp), onDeep = { deep = true }) {
            if (!flipped) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            flipped = !flipped
        }
        AnimatedContent(
            flipped,
            transitionSpec = { (slideInVertically(tween(220)) { it / 2 } + fadeIn(tween(200))) togetherWith (slideOutVertically(tween(160)) { it / 2 } + fadeOut(tween(120))) },
            label = "answer-bar",
        ) { open ->
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                if (!open) {
                    Button(onClick = { flipped = true }, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Show answer") }
                } else {
                    val ratings = if (practice) listOf(Rating.AGAIN, Rating.GOOD) else Rating.entries
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ratings.forEach { r ->
                            RateButton(
                                label = if (practice && r == Rating.GOOD) "Got it" else r.label,
                                hint = if (practice) null else Srs.preview(card, r),
                                color = ratingColor(r), modifier = Modifier.weight(1f),
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRate(r)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RateButton(label: String, hint: String?, color: Color, modifier: Modifier, onClick: () -> Unit) {
    PressSurface(
        onClick = onClick, modifier = modifier.height(60.dp), shape = RoundedCornerShape(16.dp), pressedScale = 0.92f,
        color = color.copy(alpha = 0.14f), border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = Flash.Text, maxLines = 1)
            if (hint != null) Text(hint, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlipCard(card: Card, deck: Deck?, flipped: Boolean, modifier: Modifier, onDeep: () -> Unit, onFlip: () -> Unit) {
    val rotation by animateFloatAsState(if (flipped) 180f else 0f, spring(dampingRatio = 0.72f, stiffness = 260f), label = "flip")
    val showBack = rotation > 90f
    PressSurface(
        onClick = onFlip, pressedScale = 0.985f,
        shape = RoundedCornerShape(28.dp),
        color = if (showBack) Flash.SurfaceHigh else Flash.Surface,
        border = BorderStroke(1.dp, if (showBack) Accent.copy(alpha = 0.5f) else Flash.Outline),
        modifier = modifier.fillMaxSize().graphicsLayer {
            rotationY = rotation
            cameraDistance = 14f * density
        },
    ) {
        // The back is drawn mirrored so it reads correctly once the card has turned over.
        BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { rotationY = if (showBack) 180f else 0f }) {
            // Fills the card when short (so weights can centre), scrolls when long.
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(26.dp)) {
                Text((deck?.title ?: "").uppercase(), style = MaterialTheme.typography.labelSmall, color = Accent,
                    letterSpacing = 1.2.sp, maxLines = 1)
                if (!showBack) {
                    Spacer(Modifier.weight(1f))
                    Text(card.question, style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 34.sp, fontWeight = FontWeight.SemiBold))
                    Spacer(Modifier.weight(1f))
                    if (card.isNew) Text("NEW", style = MaterialTheme.typography.labelSmall, color = Flash.Teal, letterSpacing = 1.sp)
                    Text("Tap to turn over", style = MaterialTheme.typography.labelMedium, color = Flash.TextMuted,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = TextAlign.Center)
                } else {
                    Spacer(Modifier.height(14.dp))
                    Text(card.question, style = MaterialTheme.typography.bodyMedium, color = Flash.TextDim)
                    HorizontalDivider(Modifier.padding(vertical = 16.dp), color = Flash.Outline)
                    Text(card.answer, style = MaterialTheme.typography.titleLarge.copy(lineHeight = 30.sp, fontWeight = FontWeight.SemiBold))
                    if (card.explanation.isNotBlank()) {
                        Spacer(Modifier.height(14.dp))
                        Text(card.explanation, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp), color = Flash.TextDim)
                    }
                    Spacer(Modifier.height(16.dp))
                    DeepDiveButton(card, onClick = onDeep)
                    Spacer(Modifier.weight(1f).height(18.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        (card.source ?: deck?.source)?.let { SourceChip(it, card.timestamp) }
                        card.tags.take(3).forEach { Text("#$it", style = MaterialTheme.typography.labelMedium, color = Flash.TextMuted,
                            modifier = Modifier.align(Alignment.CenterVertically)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Finished(s: Session, vm: FlashViewModel, onClose: () -> Unit) {
    val ov by vm.overview.collectAsStateWithLifecycle()
    var popped by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { popped = true }
    val scale by animateFloatAsState(if (popped) 1f else 0.3f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "pop")
    val firstTry = if (s.reviewed == 0) 0 else ((s.reviewed - s.again).coerceAtLeast(0) * 100 / s.reviewed)
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(if (s.again == 0) "🎉" else "✨", fontSize = 64.sp, modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
        Spacer(Modifier.height(12.dp))
        Text(if (s.practice) "Practice done" else "Session complete", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Stat("${s.reviewed}", "reviewed")
            Stat("$firstTry%", "first try")
            if (!s.practice) Stat("${ov?.streak ?: 0}", "day streak")
        }
        Spacer(Modifier.height(28.dp))
        Button(onClick = onClose, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Done") }
        val more = remember(ov) { vm.dueIn(s.scope) }
        if (!s.practice && more > 0) {
            OutlinedButton(onClick = { vm.start(s.scope) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp)) {
                Text("Keep going · $more more")
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineMedium)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Flash.TextMuted)
    }
}

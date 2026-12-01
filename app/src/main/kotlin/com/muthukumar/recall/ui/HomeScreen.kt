package com.muthukumar.recall.ui

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.recall.data.Deck
import com.muthukumar.recall.data.ScheduledTopic

private const val SHOW_SCHEDULE = false

@Composable
fun HomeScreen(
    vm: FlashViewModel,
    onDeck: (String) -> Unit,
    onReview: (Scope, Boolean) -> Unit,
    onImport: () -> Unit,
    onPrompt: () -> Unit,
    onNewCard: () -> Unit,
    onSettings: () -> Unit,
    onSchedule: () -> Unit,
    listState: LazyListState,
) {
    val decks by vm.decks.collectAsStateWithLifecycle()
    val topics by vm.topics.collectAsStateWithLifecycle()
    val ov by vm.overview.collectAsStateWithLifecycle()
    val syncing by vm.syncing.collectAsStateWithLifecycle()

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        state = listState,
        contentPadding = PaddingValues(bottom = 40.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Recall", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                IconButton(onClick = { vm.sync() }, enabled = !syncing) { SyncIcon(syncing) }
                IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, "Settings", tint = Flash.TextDim) }
            }
        }
        item {
            val o = ov
            Box(Modifier.padding(horizontal = 16.dp).appear(0)) {
                CardStackHero(
                    due = o?.due ?: 0, reviews = o?.dueReviews ?: 0, fresh = o?.newToday ?: 0, nextDueAt = o?.nextDueAt,
                    hasCards = (o?.total ?: 0) > 0,
                    onStart = { onReview(Scope.All, false) },
                    onPractice = { onReview(Scope.All, true) },
                )
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp).appear(1), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(Icons.Outlined.LocalFireDepartment, Flash.Flame, ov?.streak ?: 0, "day streak", Modifier.weight(1f))
                StatTile(Icons.Outlined.TaskAlt, Flash.Green, ov?.reviewedToday ?: 0, "reviewed today", Modifier.weight(1f))
                StatTile(Icons.Outlined.Style, Accent, ov?.total ?: 0, "cards", Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).appear(2), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionTile(Icons.Outlined.AutoAwesome, "Ask an AI", "Copy the prompt", Modifier.weight(1f), onPrompt)
                ActionTile(Icons.Outlined.Download, "Import", "Paste or file", Modifier.weight(1f), onImport)
                ActionTile(Icons.Default.Add, "New card", "Write your own", Modifier.weight(1f), onNewCard)
            }
        }
        if (SHOW_SCHEDULE) {
            item {
                ScheduleRow(topics, Modifier.padding(horizontal = 16.dp).padding(top = 10.dp).appear(3), onSchedule)
            }
        }
        val tags = ov?.tags.orEmpty()
        if (tags.isNotEmpty()) {
            item { SectionLabel("Study by tag", Modifier.padding(start = 16.dp, top = 18.dp)) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tags.take(30), key = { it.first }) { (t, n) ->
                        Chip("#$t  $n", false, Flash.Sky) {
                            val scope = Scope.OfTag(t)
                            onReview(scope, vm.dueIn(scope) == 0)
                        }
                    }
                }
            }
        }
        val list = decks
        item {
            SectionLabel(if (list == null) "Decks" else "Decks · ${list.size}", Modifier.padding(start = 16.dp, top = 18.dp))
        }
        if (list != null && list.isEmpty()) {
            item { EmptyDecks(onPrompt, onImport) }
        }
        itemsIndexed(list.orEmpty(), key = { _, d -> d.id }) { i, d ->
            DeckRow(d, ov?.stats?.get(d.id), Modifier.animateItem().padding(horizontal = 16.dp, vertical = 5.dp).appear(i + 3)) { onDeck(d.id) }
        }
        item { Spacer(Modifier.navigationBarsPadding()) }
    }
}

@Composable
fun SyncIcon(syncing: Boolean) {
    // Only spins while a sync runs; nothing animates when idle.
    if (!syncing) { Icon(Icons.Outlined.Sync, "Sync", tint = Flash.TextDim); return }
    val spin = rememberInfiniteTransition(label = "sync")
    val angle by spin.animateFloat(0f, -360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "spin")
    Icon(Icons.Outlined.Sync, "Syncing", tint = Accent, modifier = Modifier.graphicsLayer { rotationZ = angle })
}

/** Today's work drawn as a small stack of index cards. */
@Composable
private fun CardStackHero(due: Int, reviews: Int, fresh: Int, nextDueAt: Long?, hasCards: Boolean, onStart: () -> Unit, onPractice: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)) {
        // The cards underneath: fanned slightly, just visible at the edges.
        if (due > 1) Surface(
            Modifier.matchParentSize().padding(horizontal = 18.dp).graphicsLayer { rotationZ = 3.5f; translationY = 14f },
            shape = RoundedCornerShape(26.dp), color = Flash.SurfaceHigh, border = BorderStroke(1.dp, Flash.Outline),
        ) {}
        if (due > 0) Surface(
            Modifier.matchParentSize().padding(horizontal = 9.dp).graphicsLayer { rotationZ = -2f; translationY = 7f },
            shape = RoundedCornerShape(26.dp), color = Flash.SurfaceHigh, border = BorderStroke(1.dp, Flash.Outline),
        ) {}
        PressSurface(
            onClick = { if (due > 0) onStart() else if (hasCards) onPractice() },
            shape = RoundedCornerShape(26.dp), pressedScale = 0.985f,
            color = Accent.copy(alpha = 0.16f).compositeOver(Flash.Surface),
            border = BorderStroke(1.dp, Accent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(22.dp)) {
                Text("DUE TODAY", style = MaterialTheme.typography.labelSmall, color = Accent, letterSpacing = 1.5.sp)
                Row(verticalAlignment = Alignment.Bottom) {
                    RollingNumber(due, MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold), Flash.Text)
                    Text(if (due == 1) "  card" else "  cards", style = MaterialTheme.typography.titleMedium, color = Flash.TextDim,
                        modifier = Modifier.padding(bottom = 10.dp))
                }
                AnimatedContent(due > 0, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }, label = "hero") { any ->
                    Column {
                        Text(
                            when {
                                any -> listOfNotNull(
                                    if (reviews > 0) "$reviews to review" else null,
                                    if (fresh > 0) "$fresh new" else null,
                                ).joinToString(" · ")
                                !hasCards -> "Import a deck or write a card to begin."
                                nextDueAt != null -> "All caught up. Next card ${DateUtils.getRelativeTimeSpanString(nextDueAt)}."
                                else -> "All caught up."
                            },
                            style = MaterialTheme.typography.bodyMedium, color = Flash.TextDim,
                        )
                        Spacer(Modifier.height(16.dp))
                        if (any) {
                            Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("Start review") }
                        } else if (hasCards) {
                            Button(
                                onClick = onPractice, modifier = Modifier.fillMaxWidth().height(50.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Flash.SurfaceHighest, contentColor = Flash.Text),
                            ) { Text("Practice anyway") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(icon: ImageVector, color: Color, value: Int, label: String, modifier: Modifier) {
    Surface(modifier, shape = RoundedCornerShape(18.dp), color = Flash.Surface, border = BorderStroke(1.dp, Flash.Outline)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            Icon(icon, null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(6.dp))
            RollingNumber(value, MaterialTheme.typography.titleLarge, Flash.Text)
            Text(label, style = MaterialTheme.typography.labelSmall, color = Flash.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ActionTile(icon: ImageVector, title: String, hint: String, modifier: Modifier, onClick: () -> Unit) {
    PressSurface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(12.dp)) {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                Surface(Modifier.matchParentSize(), shape = CircleShape, color = Accent.copy(alpha = 0.16f)) {}
                Icon(icon, null, tint = Accent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(hint, style = MaterialTheme.typography.labelSmall, color = Flash.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The way into scheduled topics (hidden until a worker targets Recall). */
@Composable
private fun ScheduleRow(topics: List<ScheduledTopic>?, modifier: Modifier, onClick: () -> Unit) {
    val list = topics.orEmpty()
    val working = list.count { it.working }
    val failed = list.count { it.failed }
    val queued = list.size - working - failed
    PressSurface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                Surface(Modifier.matchParentSize(), shape = CircleShape, color = Accent.copy(alpha = 0.16f)) {}
                Icon(Icons.Outlined.Schedule, null, tint = Accent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Scheduled topics", style = MaterialTheme.typography.titleSmall)
                AnimatedContent(Triple(queued, working, failed), transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }, label = "sched") { (q, w, f) ->
                    Text(
                        listOfNotNull(
                            w.takeIf { it > 0 }?.let { "$it writing" },
                            q.takeIf { it > 0 }?.let { "$it queued" },
                            f.takeIf { it > 0 }?.let { "$it failed" },
                        ).joinToString(" · ").ifBlank { "Your Mac writes cards on any topic for free" },
                        style = MaterialTheme.typography.labelSmall, color = if (f > 0) Flash.Red else Flash.TextMuted,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun DeckRow(d: Deck, s: DeckStats?, modifier: Modifier, onClick: () -> Unit) {
    PressSurface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            MasteryRing(s?.mastery ?: 0f, Accent) {
                Text("${((s?.mastery ?: 0f) * 100).toInt()}%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Flash.TextDim)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(d.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    d.source?.let { Icon(kindIcon(it.kind), null, tint = kindColor(it.kind), modifier = Modifier.size(14.dp).padding(end = 2.dp)) }
                    Text(
                        listOfNotNull(
                            "${s?.total ?: 0} cards",
                            s?.new?.takeIf { it > 0 }?.let { "$it new" },
                            d.source?.author?.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = Flash.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if ((s?.due ?: 0) > 0) {
                Surface(shape = CircleShape, color = Accent) {
                    Text("${s!!.due}", style = MaterialTheme.typography.labelLarge, color = Flash.Bg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
                }
            }
        }
    }
}

@Composable
private fun EmptyDecks(onPrompt: () -> Unit, onImport: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("🗂️", fontSize = 40.sp)
        Spacer(Modifier.height(8.dp))
        Text("No decks yet", style = MaterialTheme.typography.titleMedium)
        Text("Ask any AI to turn a video, post or article into cards, then import them here.",
            style = MaterialTheme.typography.bodySmall, color = Flash.TextDim, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onPrompt) { Text("Ask an AI") }
            OutlinedButton(onClick = onImport) { Text("Import") }
        }
    }
}

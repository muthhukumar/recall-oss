package com.muthukumar.recall.ui

import android.content.Intent
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.recall.data.Card
import com.muthukumar.recall.data.CardFormat
import com.muthukumar.recall.data.Deck
import com.muthukumar.recall.data.Source
import com.muthukumar.recall.design.BackButton
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeckScreen(
    vm: FlashViewModel,
    deckId: String,
    onBack: () -> Unit,
    onStudy: (practice: Boolean) -> Unit,
    onEditCard: (String) -> Unit,
    onNewCard: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val decks by vm.decks.collectAsStateWithLifecycle()
    val all by vm.cards.collectAsStateWithLifecycle()
    val ov by vm.overview.collectAsStateWithLifecycle()
    val deck = decks?.firstOrNull { it.id == deckId }
    if (decks != null && deck == null) { LaunchedEffect(Unit) { onBack() }; return }
    deck ?: return
    val cards = all.filter { it.deckId == deckId }.sortedBy { it.createdAt }
    val stats = ov?.stats?.get(deckId)
    val due = remember(all, ov) { vm.dueIn(Scope.OfDeck(deckId)) }

    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var deepFor by rememberSaveable { mutableStateOf<String?>(null) }
    cards.firstOrNull { it.id == deepFor }?.let { c ->
        DeepDiveSheet(c, deck, onSave = { vm.saveDeepDive(c.id, it) }, onDismiss = { deepFor = null })
    }

    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val text = vm.exportDeck(deck)
            runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) } }
                .onSuccess { vm.say("Saved ${cards.size} cards") }.onFailure { vm.say("Couldn't save the file") }
        }
    }

    val shown = if (query.isBlank()) cards else cards.filter { c ->
        val q = query.lowercase()
        q in c.question.lowercase() || q in c.answer.lowercase() || c.tags.any { q in it }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 110.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    BackButton(onBack)
                    Spacer(Modifier.weight(1f))
                    if (cards.size > 8) IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                        Icon(Icons.Outlined.Search, "Search", tint = Flash.TextDim)
                    }
                    IconButton(onClick = {
                        scope.launch {
                            val text = vm.exportDeck(deck)
                            context.startActivity(Intent.createChooser(
                                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                                    .putExtra(Intent.EXTRA_SUBJECT, deck.title), "Share deck"))
                        }
                    }) { Icon(Icons.Outlined.Share, "Share deck", tint = Flash.TextDim) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More", tint = Flash.TextDim) }
                        DropdownMenu(menu, { menu = false }, containerColor = Flash.SurfaceHigh) {
                            DropdownMenuItem({ Text("Edit deck") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) }, onClick = { menu = false; editing = true })
                            DropdownMenuItem({ Text("Save as file") }, leadingIcon = { Icon(Icons.Outlined.Save, null) }, onClick = {
                                menu = false
                                saver.launch(deck.title.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').lowercase() + CardFormat.FILE_SUFFIX)
                            })
                            DropdownMenuItem({ Text("Delete deck", color = Flash.Danger) }, leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = Flash.Danger) },
                                onClick = { menu = false; confirmDelete = true })
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 20.dp).appear(0)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MasteryRing(stats?.mastery ?: 0f, Accent, size = 58.dp, stroke = 5.dp) {
                            Text("${((stats?.mastery ?: 0f) * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = Flash.TextDim)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(deck.title, style = MaterialTheme.typography.headlineSmall)
                            Text("${cards.size} cards · ${stats?.new ?: 0} new · $due to study now", style = MaterialTheme.typography.bodySmall, color = Flash.TextMuted)
                        }
                    }
                    if (deck.description.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(deck.description, style = MaterialTheme.typography.bodyMedium, color = Flash.TextDim)
                    }
                    if (deck.source != null || deck.tags.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            deck.source?.let { SourceChip(it) }
                            deck.tags.forEach { Text("#$it", style = MaterialTheme.typography.labelMedium, color = Flash.Sky, modifier = Modifier.align(Alignment.CenterVertically)) }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = { onStudy(due == 0) }, enabled = cards.isNotEmpty(), modifier = Modifier.weight(1f).height(50.dp)) {
                            Text(if (due > 0) "Study $due" else "Practice all")
                        }
                        if (due > 0) OutlinedButton(onClick = { onStudy(true) }, modifier = Modifier.weight(1f).height(50.dp)) { Text("Practice all") }
                    }
                    AnimatedVisibility(searching, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Search cards") },
                            leadingIcon = { Icon(Icons.Outlined.Search, null) },
                            trailingIcon = { IconButton(onClick = { query = ""; searching = false }) { Icon(Icons.Default.Close, "Close") } },
                            shape = CircleShape, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            if (cards.isEmpty()) item {
                Text("No cards yet. Tap Add card, or import cards an AI made for this source.",
                    style = MaterialTheme.typography.bodySmall, color = Flash.TextDim, modifier = Modifier.padding(24.dp))
            }
            items(shown, key = { it.id }) { c ->
                CardRow(c, deck, open == c.id, Modifier.animateItem().padding(horizontal = 16.dp, vertical = 4.dp),
                    onClick = { open = if (open == c.id) null else c.id },
                    onEdit = { onEditCard(c.id) },
                    onDeepDive = { deepFor = c.id },
                    onDelete = { vm.deleteCard(c) })
            }
        }
        ExtendedFloatingActionButton(
            onClick = onNewCard, containerColor = Accent, contentColor = Flash.Bg,
            icon = { Icon(Icons.Default.Add, null) }, text = { Text("Add card") },
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp),
        )
    }

    if (editing) DeckEditorDialog(deck, onDismiss = { editing = false }) { vm.saveDeck(it); editing = false }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false }, containerColor = Flash.Surface,
            title = { Text("Delete “${deck.title}”?") },
            text = { Text("Its ${cards.size} cards and their progress go too. You can undo right after.") },
            confirmButton = { Button(onClick = { confirmDelete = false; vm.deleteDeck(deck); onBack() },
                colors = ButtonDefaults.buttonColors(containerColor = Flash.Danger)) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

private fun dueLabel(c: Card): String {
    val now = System.currentTimeMillis()
    return when {
        c.isNew -> "new"
        c.dueAt <= now -> "due"
        else -> DateUtils.getRelativeTimeSpanString(c.dueAt, now, DateUtils.MINUTE_IN_MILLIS).toString()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardRow(c: Card, deck: Deck, open: Boolean, modifier: Modifier, onClick: () -> Unit, onEdit: () -> Unit, onDeepDive: () -> Unit, onDelete: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    PressSurface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), pressedScale = 0.985f) {
        Column(Modifier.animateContentSize(spring(stiffness = Spring.StiffnessMediumLow)).padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(c.question, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
                    maxLines = if (open) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(10.dp))
                if (c.deepDive.isNotBlank()) {
                    Icon(Icons.AutoMirrored.Outlined.MenuBook, "Has a deep dive", Modifier.padding(end = 6.dp, top = 2.dp).size(15.dp), tint = Accent)
                }
                val label = dueLabel(c)
                Surface(shape = CircleShape, color = when (label) { "new" -> Flash.Teal.copy(alpha = 0.16f); "due" -> Accent.copy(alpha = 0.2f); else -> Flash.SurfaceHigh }) {
                    Text(label, fontSize = 11.sp, color = when (label) { "new" -> Flash.Teal; "due" -> Accent; else -> Flash.TextMuted },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), maxLines = 1)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(c.answer, style = MaterialTheme.typography.bodyMedium, color = Flash.TextDim,
                maxLines = if (open) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
            if (open) {
                if (c.explanation.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(c.explanation, style = MaterialTheme.typography.bodySmall, color = Flash.TextMuted)
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (c.source ?: deck.source)?.let { SourceChip(it, c.timestamp) }
                    c.tags.forEach { Text("#$it", style = MaterialTheme.typography.labelMedium, color = Flash.TextMuted, modifier = Modifier.align(Alignment.CenterVertically)) }
                }
                if (!c.isNew) {
                    Spacer(Modifier.height(8.dp))
                    Text("Reviewed ${c.reps}× in a row · every ${"%.0f".format(c.intervalDays)} days · ${c.lapses} lapses",
                        style = MaterialTheme.typography.labelSmall, color = Flash.TextMuted)
                }
                Spacer(Modifier.height(10.dp))
                DeepDiveButton(c, onClick = onDeepDive)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, null, Modifier.size(16.dp)); Text("  Edit") }
                    OutlinedButton(onClick = { confirm = true }) {
                        Icon(Icons.Outlined.Delete, null, Modifier.size(16.dp), tint = Flash.Danger); Text("  Delete", color = Flash.Danger)
                    }
                }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false }, containerColor = Flash.Surface,
            title = { Text("Delete this card?") },
            text = { Text(c.question, maxLines = 4, overflow = TextOverflow.Ellipsis) },
            confirmButton = { Button(onClick = { confirm = false; onDelete() }, colors = ButtonDefaults.buttonColors(containerColor = Flash.Danger)) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

/** Title, description and source of a deck. */
@Composable
fun DeckEditorDialog(deck: Deck?, onDismiss: () -> Unit, onSave: (Deck) -> Unit) {
    var title by rememberSaveable { mutableStateOf(deck?.title ?: "") }
    var description by rememberSaveable { mutableStateOf(deck?.description ?: "") }
    var source by remember { mutableStateOf(deck?.source ?: Source()) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Flash.Surface,
        title = { Text(if (deck == null) "New deck" else "Edit deck") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(description, { description = it }, label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                Text("Source", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                SourceFields(source) { source = it }
            }
        },
        confirmButton = {
            Button(enabled = title.isNotBlank(), onClick = {
                val base = deck ?: Deck(id = "", title = title)
                onSave(base.copy(title = title.trim(), description = description.trim(), source = source.takeUnless { it.isEmpty }))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

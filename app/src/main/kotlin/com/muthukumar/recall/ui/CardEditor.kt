package com.muthukumar.recall.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.recall.data.Card
import com.muthukumar.recall.data.CardFormat
import com.muthukumar.recall.data.Source
import com.muthukumar.recall.data.SourceKind
import com.muthukumar.recall.design.BackButton

/** Write or edit a card by hand. */
@Composable
fun CardEditor(vm: FlashViewModel, cardId: String?, initialDeckId: String?, onDone: () -> Unit) {
    val decks by vm.decks.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val existing = remember(cardId) { cardId?.let { id -> cards.firstOrNull { it.id == id } } }

    var deckId by rememberSaveable { mutableStateOf(existing?.deckId ?: initialDeckId ?: decks?.firstOrNull()?.id) }
    var question by rememberSaveable { mutableStateOf(existing?.question ?: "") }
    var answer by rememberSaveable { mutableStateOf(existing?.answer ?: "") }
    var explanation by rememberSaveable { mutableStateOf(existing?.explanation ?: "") }
    var tags by rememberSaveable { mutableStateOf(existing?.tags?.joinToString(", ") ?: "") }
    var timestamp by rememberSaveable { mutableStateOf(existing?.timestamp ?: "") }
    var ownSource by rememberSaveable { mutableStateOf(existing?.source != null) }
    var source by remember { mutableStateOf(existing?.source ?: Source()) }
    var pickDeck by remember { mutableStateOf(false) }
    var newDeck by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var savedCount by remember { mutableStateOf(0) }
    val focus = remember { FocusRequester() }

    val deck = decks?.firstOrNull { it.id == deckId }
    val effectiveKind = (if (ownSource) source else deck?.source)?.kind
    val timed = effectiveKind == SourceKind.VIDEO || effectiveKind == SourceKind.PODCAST
    val valid = deck != null && question.isNotBlank() && answer.isNotBlank()

    fun save(): Boolean {
        val d = deck ?: return false
        val t = CardFormat.normalizeTimestamp(timestamp)
        val parsedTags = tags.split(',').map(CardFormat::normalizeTag).filter { it.isNotEmpty() }.distinct()
        val base = existing ?: Card(id = CardFormat.cardId(d.id, question), deckId = d.id, question = question, answer = answer)
        vm.saveCard(base.copy(
            deckId = d.id, question = question.trim(), answer = answer.trim(), explanation = explanation.trim(),
            tags = parsedTags, timestamp = if (timed) t else "", source = if (ownSource) source.takeUnless { it.isEmpty } else null,
        ))
        return true
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onDone)
            Text(if (existing == null) "New card" else "Edit card", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (savedCount > 0) Text("$savedCount added", style = MaterialTheme.typography.labelMedium, color = Flash.Green, modifier = Modifier.padding(end = 12.dp))
            if (existing != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, "Delete", tint = Flash.Danger) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text("Deck", style = MaterialTheme.typography.labelLarge, color = Flash.TextDim)
            Spacer(Modifier.height(6.dp))
            Box {
                PressSurface(onClick = { pickDeck = true }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(deck?.title ?: "Pick a deck", style = MaterialTheme.typography.bodyLarge, color = if (deck == null) Flash.TextMuted else Flash.Text,
                            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Icon(Icons.Outlined.ExpandMore, null, tint = Flash.TextDim)
                    }
                }
                DropdownMenu(pickDeck, { pickDeck = false }, containerColor = Flash.SurfaceHigh) {
                    decks.orEmpty().forEach { d -> DropdownMenuItem({ Text(d.title, maxLines = 1) }, onClick = { deckId = d.id; pickDeck = false }) }
                    HorizontalDivider(color = Flash.Outline)
                    DropdownMenuItem({ Text("New deck…", color = Accent) }, leadingIcon = { Icon(Icons.Default.Add, null, tint = Accent) },
                        onClick = { pickDeck = false; newDeck = true })
                }
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(question, { question = it }, label = { Text("Question") }, minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().focusRequester(focus))
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(answer, { answer = it }, label = { Text("Answer") }, minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(explanation, { explanation = it }, label = { Text("Why (optional)") }, minLines = 2,
                placeholder = { Text("Context or an example, shown under the answer") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(tags, { tags = it }, label = { Text("Tags") }, singleLine = true,
                placeholder = { Text("caching, databases") }, modifier = Modifier.fillMaxWidth())
            AnimatedVisibility(timed, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                OutlinedTextField(timestamp, { timestamp = it }, label = { Text("Timestamp (optional)") }, singleLine = true,
                    placeholder = { Text("12:34") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Its own source", style = MaterialTheme.typography.titleSmall)
                    Text(deck?.source?.let { "Otherwise: ${it.label()}" } ?: "This deck has no source", style = MaterialTheme.typography.bodySmall,
                        color = Flash.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Switch(ownSource, { ownSource = it })
            }
            AnimatedVisibility(ownSource, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column(Modifier.padding(top = 8.dp)) { SourceFields(source) { source = it } }
            }
            Spacer(Modifier.height(16.dp))
        }
        Row(Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (existing == null) {
                OutlinedButton(enabled = valid, onClick = {
                    if (save()) {
                        savedCount++
                        question = ""; answer = ""; explanation = ""; timestamp = ""
                        runCatching { focus.requestFocus() }
                    }
                }, modifier = Modifier.weight(1f).height(52.dp)) { Text("Save & next") }
            }
            Button(enabled = valid, onClick = { if (save()) onDone() }, modifier = Modifier.weight(1f).height(52.dp)) { Text("Save") }
        }
    }

    if (newDeck) DeckEditorDialog(null, onDismiss = { newDeck = false }) { d ->
        val id = vm.newDeckId(d.title)
        vm.saveDeck(d.copy(id = id, createdAt = System.currentTimeMillis()))
        deckId = id
        newDeck = false
    }
    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false }, containerColor = Flash.Surface,
            title = { Text("Delete this card?") },
            confirmButton = { Button(onClick = { confirmDelete = false; vm.deleteCard(existing); onDone() },
                colors = ButtonDefaults.buttonColors(containerColor = Flash.Danger)) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

/** Kind, title, link and author of a source. */
@Composable
fun SourceFields(source: Source, onChange: (Source) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SourceKind.entries.forEach { k ->
            Chip(k.label, source.kind == k, kindColor(k)) { onChange(source.copy(kind = k)) }
        }
    }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(source.url, { url ->
        onChange(source.copy(url = url, kind = if (source.kind == SourceKind.OTHER && url.startsWith("http")) SourceKind.guess(url) else source.kind))
    }, label = { Text("Link") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(source.title, { onChange(source.copy(title = it)) }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(source.author, { onChange(source.copy(author = it)) }, label = { Text("Author / channel / @handle") }, singleLine = true, modifier = Modifier.fillMaxWidth())
}

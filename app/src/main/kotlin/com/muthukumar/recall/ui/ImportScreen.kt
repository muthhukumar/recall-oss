package com.muthukumar.recall.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.recall.design.BackButton
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportScreen(vm: FlashViewModel, initialText: String, onBack: () -> Unit, onPrompt: () -> Unit, onImported: (String?) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var text by rememberSaveable { mutableStateOf(initialText) }
    val titles = remember { mutableStateMapOf<Int, String>() }
    val preview by vm.preview.collectAsStateWithLifecycle()
    var done by remember { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf(false) }

    LaunchedEffect(text) { titles.clear(); vm.previewImport(text) }
    LaunchedEffect(done) { if (done != null) { delay(700); onImported(done!!.ifBlank { null }) } }

    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { context.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() } }
            .onSuccess { text = it }.onFailure { vm.say("Couldn't read that file") }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text("Import cards", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onPrompt) {
                    Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(16.dp)); Text("  Get the prompt")
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    text, { text = it }, minLines = 5, maxLines = 10, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Paste the AI's whole answer here. Code fences and chatter around the JSON are fine.") },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { clipboard.getText()?.text?.let { text = it } ?: vm.say("The clipboard is empty") }) {
                        Icon(Icons.Outlined.ContentPaste, null, Modifier.size(18.dp)); Text("  Paste")
                    }
                    OutlinedButton(onClick = { opener.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }) {
                        Icon(Icons.Outlined.FileOpen, null, Modifier.size(18.dp)); Text("  Open file")
                    }
                    if (text.isNotEmpty()) TextButton(onClick = { text = "" }) { Text("Clear") }
                }
                Spacer(Modifier.height(18.dp))
                AnimatedContent(
                    targetState = preview,
                    contentKey = { p -> when { p == null -> 0; p.error != null -> 1; else -> 2 } },
                    transitionSpec = { (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 8 }) togetherWith fadeOut(tween(120)) },
                    label = "preview",
                ) { p ->
                    when {
                        p == null -> HowTo()
                        p.error != null -> Problem(p.error, onPrompt)
                        else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            p.decks.forEachIndexed { i, d ->
                                Surface(shape = RoundedCornerShape(20.dp), color = Flash.Surface, border = BorderStroke(1.dp, Accent.copy(alpha = 0.4f))) {
                                    Column(Modifier.padding(16.dp)) {
                                        OutlinedTextField(
                                            titles[i] ?: d.title, { titles[i] = it; vm.previewImport(text, titles.toMap()) },
                                            label = { Text(if (d.plan.deckIsNew) "New deck" else "Adds to your existing deck") },
                                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Pill("${d.plan.added.size} new", Flash.Green)
                                            if (d.plan.updated.isNotEmpty()) Pill("${d.plan.updated.size} updated", Flash.Amber)
                                            if (d.plan.unchanged > 0) Pill("${d.plan.unchanged} already saved", Flash.TextMuted)
                                        }
                                        d.draft.source?.let { Spacer(Modifier.height(10.dp)); SourceChip(it) }
                                        Spacer(Modifier.height(10.dp))
                                        d.draft.cards.take(4).forEach { c ->
                                            Row(Modifier.padding(vertical = 3.dp)) {
                                                Box(Modifier.padding(top = 7.dp).size(5.dp).background(Accent, CircleShape))
                                                Text("  " + c.question, style = MaterialTheme.typography.bodySmall, color = Flash.TextDim,
                                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        if (d.draft.cards.size > 4) Text("  …and ${d.draft.cards.size - 4} more", style = MaterialTheme.typography.labelSmall, color = Flash.TextMuted)
                                    }
                                }
                            }
                            if (p.skipped.isNotEmpty()) {
                                Text("Skipped ${p.skipped.size}: " + p.skipped.take(3).joinToString("; ") + if (p.skipped.size > 3) "…" else "",
                                    style = MaterialTheme.typography.bodySmall, color = Flash.Amber)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            val total = preview?.total ?: 0
            val nothingNew = preview?.error == null && (preview?.decks?.isNotEmpty() == true) && total == 0
            Button(
                enabled = total > 0 && !importing,
                onClick = { importing = true; vm.confirmImport { id -> done = id ?: "" } },
                modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding().height(54.dp),
            ) { Text(if (nothingNew) "Everything here is already saved" else if (total > 0) "Import $total card${if (total == 1) "" else "s"}" else "Import") }
        }

        // A short confirmation before moving on to the deck.
        AnimatedVisibility(done != null, enter = fadeIn(tween(150)), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Flash.Bg.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
                Box(Modifier.size(96.dp).background(Accent, CircleShape), contentAlignment = Alignment.Center) {
                    val pop = remember { MutableTransitionState(false).apply { targetState = true } }
                    AnimatedVisibility(pop, enter = scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium))) {
                        Icon(Icons.Default.Check, "Imported", tint = Flash.Bg, modifier = Modifier.size(52.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, color: Color) {
    Surface(shape = CircleShape, color = color.copy(alpha = 0.15f)) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (color == Flash.TextMuted) Flash.TextDim else color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
private fun HowTo() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(
            "Copy the prompt (top right) and paste it into any AI: Gemini, ChatGPT, Claude…",
            "Copy the AI's answer, or share it straight to Recall → Import flash cards.",
            "Paste it here. You'll see what gets added before anything is saved.",
        ).forEachIndexed { i, step ->
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.size(24.dp).background(Accent.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = Accent)
                }
                Text("  $step", style = MaterialTheme.typography.bodyMedium, color = Flash.TextDim)
            }
        }
    }
}

@Composable
private fun Problem(message: String, onPrompt: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = Flash.Danger.copy(alpha = 0.1f), border = BorderStroke(1.dp, Flash.Danger.copy(alpha = 0.35f))) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.ErrorOutline, null, tint = Flash.Danger, modifier = Modifier.size(18.dp))
                Text("  $message", style = MaterialTheme.typography.bodyMedium)
            }
            Text("The AI may not have followed the format. Send it the prompt again.",
                style = MaterialTheme.typography.bodySmall, color = Flash.TextDim, modifier = Modifier.padding(top = 6.dp))
            TextButton(onClick = onPrompt) { Text("Get the prompt") }
        }
    }
}

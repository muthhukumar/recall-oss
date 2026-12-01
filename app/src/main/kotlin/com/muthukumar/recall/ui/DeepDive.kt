package com.muthukumar.recall.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.muthukumar.recall.data.Card
import com.muthukumar.recall.data.CardFormat
import com.muthukumar.recall.data.Deck
import com.muthukumar.recall.markdown.Markdown
import com.muthukumar.recall.markdown.MdBlockView
import com.muthukumar.recall.markdown.MdColors
import kotlinx.coroutines.delay

private const val CHATGPT = "com.openai.chatgpt"

/** "Go deeper" / "In depth" button for a card: filled once the card has a deep dive. */
@Composable
fun DeepDiveButton(card: Card, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val has = card.deepDive.isNotBlank()
    PressSurface(
        onClick = onClick, modifier = modifier, shape = CircleShape, pressedScale = 0.94f,
        color = if (has) Accent.copy(alpha = 0.16f) else Flash.SurfaceHighest.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, if (has) Accent.copy(alpha = 0.5f) else Flash.OutlineStrong),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (has) Icons.AutoMirrored.Outlined.MenuBook else Icons.Outlined.TravelExplore, null, Modifier.size(16.dp),
                tint = if (has) Accent else Flash.TextDim)
            Text(if (has) "  In depth" else "  Go deeper", style = MaterialTheme.typography.labelLarge,
                color = if (has) Flash.Text else Flash.TextDim)
        }
    }
}

/**
 * Reads a card's deep dive, or walks through getting one: copy a prompt into ChatGPT (or any AI),
 * then paste its Markdown reply back. The reply is stored on the card and syncs with it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeepDiveSheet(card: Card, deck: Deck?, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var writing by rememberSaveable(card.id) { mutableStateOf(card.deepDive.isBlank()) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = Flash.Surface, contentColor = Flash.Text) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text(if (writing) "GO DEEPER" else "IN DEPTH", style = MaterialTheme.typography.labelSmall, color = Accent, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(4.dp))
                Text(card.question, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            AnimatedContent(
                writing,
                transitionSpec = { (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 12 }) togetherWith fadeOut(tween(140)) },
                label = "deep-mode",
            ) { w ->
                if (w) {
                    DeepDiveWriter(card, deck, onCancel = if (card.deepDive.isNotBlank()) ({ writing = false }) else null) {
                        onSave(it)
                        writing = false
                    }
                } else {
                    DeepDiveReader(card.deepDive, onReplace = { writing = true }, onRemove = { onSave(""); writing = true })
                }
            }
        }
    }
}

private val deepColors get() = MdColors(text = Flash.Text, secondaryText = Flash.TextDim, subtle = Flash.SurfaceHigh, divider = Flash.Outline, accent = Accent)

@Composable
private fun DeepDiveReader(text: String, onReplace: () -> Unit, onRemove: () -> Unit) {
    val blocks = remember(text) { Markdown.parse(text) }
    var confirm by remember { mutableStateOf(false) }
    Column {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            blocks.forEach { MdBlockView(it, 16.sp, deepColors, lineHeight = 1.55f) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onReplace) { Icon(Icons.Outlined.Edit, null, Modifier.size(16.dp)); Text("  Replace") }
            TextButton(onClick = { confirm = true }) {
                Icon(Icons.Outlined.Delete, null, Modifier.size(16.dp), tint = Flash.TextMuted); Text("  Remove", color = Flash.TextMuted)
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false }, containerColor = Flash.Surface,
            title = { Text("Remove the deep dive?") },
            text = { Text("The card itself stays. You can get a new write-up any time.") },
            confirmButton = { Button(onClick = { confirm = false; onRemove() }, colors = ButtonDefaults.buttonColors(containerColor = Flash.Danger)) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DeepDiveWriter(card: Card, deck: Deck?, onCancel: (() -> Unit)?, onSave: (String) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val prompt = remember(card, deck) { CardFormat.deepDivePrompt(card, deck) }
    var reply by rememberSaveable(card.id) { mutableStateOf("") }
    var sentAway by rememberSaveable(card.id) { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(1600); copied = false } }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (sentAway && reply.isBlank()) {
            val clip = clipboard.getText()?.text?.trim().orEmpty()
            if (clip.isNotEmpty() && clip != prompt.trim()) reply = clip
        }
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 16.dp)) {
        Step(1, "Ask an AI")
        Text("A ready-made prompt asks for a clear write-up on this card, laid out to read well here.",
            style = MaterialTheme.typography.bodySmall, color = Flash.TextMuted, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    clipboard.setText(AnnotatedString(prompt))
                    sentAway = true
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, prompt)
                    try {
                        context.startActivity(Intent(send).setPackage(CHATGPT))
                    } catch (_: ActivityNotFoundException) {
                        context.startActivity(Intent.createChooser(send, "Send to an AI app"))
                    }
                },
                modifier = Modifier.weight(1f).height(48.dp),
            ) { Icon(Icons.AutoMirrored.Outlined.Send, null, Modifier.size(16.dp)); Text("  Ask ChatGPT", maxLines = 1) }
            OutlinedButton(
                onClick = { clipboard.setText(AnnotatedString(prompt)); copied = true; sentAway = true },
                modifier = Modifier.weight(1f).height(48.dp),
            ) {
                AnimatedContent(copied, transitionSpec = { (fadeIn(tween(150)) + scaleIn(tween(200), 0.8f)) togetherWith fadeOut(tween(100)) }, label = "copy") { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (c) Icons.Default.Check else Icons.Outlined.ContentCopy, null, Modifier.size(16.dp))
                        Text(if (c) "  Copied" else "  Copy prompt", maxLines = 1)
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Step(2, "Paste the reply") }
            TextButton(onClick = { clipboard.getText()?.text?.let { reply = it } }) {
                Icon(Icons.Outlined.ContentPaste, null, Modifier.size(16.dp)); Text("  Paste")
            }
        }
        Text("In ChatGPT, tap the copy button under its answer, then come back. It's pasted for you.",
            style = MaterialTheme.typography.bodySmall, color = Flash.TextMuted, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
        OutlinedTextField(
            value = reply, onValueChange = { reply = it },
            placeholder = { Text("## In short\n…", fontFamily = FontFamily.Monospace, color = Flash.TextMuted) },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp, max = 280.dp),
        )
        AnimatedVisibility(reply.isNotBlank(), enter = fadeIn(tween(200)) + expandVertically(tween(220)), exit = fadeOut(tween(120)) + shrinkVertically(tween(180))) {
            Text("${reply.split(Regex("\\s+")).count { it.isNotBlank() }} words",
                style = MaterialTheme.typography.labelSmall, color = Flash.TextMuted, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onCancel != null) OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(50.dp)) { Text("Cancel") }
            Button(
                enabled = reply.isNotBlank(),
                onClick = { onSave(CardFormat.cleanDeepDive(reply)) },
                modifier = Modifier.weight(1f).height(50.dp),
            ) { Text("Save to card") }
        }
    }
}

@Composable
private fun Step(n: Int, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = CircleShape, color = Accent.copy(alpha = 0.18f), modifier = Modifier.size(22.dp)) {
            Box(contentAlignment = Alignment.Center) { Text("$n", style = MaterialTheme.typography.labelMedium, color = Accent) }
        }
        Text("  $title", style = MaterialTheme.typography.titleSmall)
    }
}

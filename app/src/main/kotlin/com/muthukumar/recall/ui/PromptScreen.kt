package com.muthukumar.recall.ui

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muthukumar.recall.data.CardFormat
import com.muthukumar.recall.design.BackButton
import kotlinx.coroutines.delay

private const val SHOW_SCHEDULE = false

/** Builds the prompt that makes any AI answer in Recall's flash-card format. */
@Composable
fun PromptScreen(vm: FlashViewModel, onBack: () -> Unit, onImport: () -> Unit, onScheduled: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var url by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }
    var withText by rememberSaveable { mutableStateOf(false) }
    var topicMode by rememberSaveable { mutableStateOf(false) }
    var topic by rememberSaveable { mutableStateOf("") }
    var focus by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(1600); copied = false } }
    val prompt = remember(url, content, withText, topicMode, topic, focus) {
        if (topicMode) CardFormat.topicPrompt(topic, focus) else CardFormat.prompt(url, if (withText) content else "")
    }
    val ready = if (topicMode) topic.isNotBlank() else url.isNotBlank() || (withText && content.isNotBlank())

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text("Ask an AI", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = onImport) { Icon(Icons.Outlined.Download, null, Modifier.size(16.dp)); Text("  Import answer") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("From a link", selected = !topicMode) { topicMode = false }
                Chip("On a topic", selected = topicMode) { topicMode = true }
            }
            Spacer(Modifier.height(12.dp))
            AnimatedContent(topicMode, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "mode") { onTopic ->
                Column {
                    if (onTopic) TopicFields(topic, { topic = it }, focus, { focus = it })
                    else LinkFields(url, { url = it }, content, { content = it }, withText, { withText = !withText }, onPasteLink = { clipboard.getText()?.text?.trim()?.let { url = it } })
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("THE PROMPT", style = MaterialTheme.typography.labelSmall, color = Flash.TextMuted, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Show less" else "Show all") }
            }
            Surface(onClick = { expanded = !expanded }, shape = RoundedCornerShape(16.dp), color = Flash.Surface, border = BorderStroke(1.dp, Flash.Outline)) {
                Text(
                    prompt, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, lineHeight = 16.sp),
                    color = Flash.TextDim, maxLines = if (expanded) Int.MAX_VALUE else 9, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.animateContentSize(tween(250)).padding(14.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        Column(Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = ready,
                onClick = { clipboard.setText(AnnotatedString(prompt)); copied = true },
                modifier = Modifier.fillMaxWidth().height(54.dp),
            ) {
                AnimatedContent(copied, transitionSpec = { (fadeIn(tween(150)) + scaleIn(tween(200), 0.8f)) togetherWith fadeOut(tween(100)) }, label = "copy") { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (c) Icons.Default.Check else Icons.Outlined.ContentCopy, null, Modifier.size(18.dp))
                        Text(if (c) "  Copied. Paste it into your AI" else "  Copy prompt")
                    }
                }
            }
            OutlinedButton(
                enabled = ready,
                onClick = {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, prompt), "Send to an AI app"))
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) { Icon(Icons.AutoMirrored.Outlined.Send, null, Modifier.size(18.dp)); Text("  Send to an AI app") }
            if (SHOW_SCHEDULE) {
                AnimatedVisibility(topicMode, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    TextButton(
                        enabled = ready,
                        onClick = { vm.scheduleTopic(topic, focus); onScheduled() },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp)); Text("  Schedule it for my Mac instead") }
                }
            }
        }
    }
}

@Composable
private fun TopicFields(topic: String, onTopic: (String) -> Unit, focus: String, onFocus: (String) -> Unit) {
    Text("The AI teaches the topic from what it knows. Asking again for the same topic adds to the same deck.",
        style = MaterialTheme.typography.bodyMedium, color = Flash.TextDim)
    Spacer(Modifier.height(14.dp))
    OutlinedTextField(topic, onTopic, label = { Text("Topic") }, placeholder = { Text("e.g. SQL indexes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(10.dp))
    OutlinedTextField(focus, onFocus, label = { Text("Focus (optional)") }, placeholder = { Text("Your level, an angle, or \"30 cards\"") },
        minLines = 1, maxLines = 3, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun LinkFields(
    url: String, onUrl: (String) -> Unit, content: String, onContent: (String) -> Unit,
    withText: Boolean, onToggleText: () -> Unit, onPasteLink: () -> Unit,
) {
    Text("Works with Gemini, ChatGPT, Claude or any other AI. Paste a link to a video, article, post, thread or comment.",
        style = MaterialTheme.typography.bodyMedium, color = Flash.TextDim)
    Spacer(Modifier.height(14.dp))
    OutlinedTextField(
        url, { onUrl(it.trim()) }, label = { Text("Link to the source") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        trailingIcon = { IconButton(onClick = onPasteLink) { Icon(Icons.Outlined.ContentPaste, "Paste link") } },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(10.dp))
    PressSurface(onClick = onToggleText, shape = RoundedCornerShape(14.dp), color = if (withText) Accent.copy(alpha = 0.12f) else Flash.Surface,
        border = BorderStroke(1.dp, if (withText) Accent.copy(alpha = 0.5f) else Flash.Outline), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Add the text too", style = MaterialTheme.typography.titleSmall)
                Text("For AIs that can't open the link: paste the transcript, post or thread.",
                    style = MaterialTheme.typography.bodySmall, color = Flash.TextMuted)
            }
            Icon(if (withText) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = Flash.TextDim)
        }
    }
    AnimatedVisibility(withText, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        OutlinedTextField(content, onContent, minLines = 4, maxLines = 10, label = { Text("Content") },
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
    }
}

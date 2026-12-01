package com.muthukumar.recall.ui

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.recall.data.ScheduledTopic
import com.muthukumar.recall.design.BackButton
import kotlinx.coroutines.delay

/** Topics queued for a worker to turn into cards and add as decks. */
@Composable
fun ScheduleScreen(vm: FlashViewModel, onBack: () -> Unit) {
    val topics by vm.topics.collectAsStateWithLifecycle()
    val error by vm.topicsError.collectAsStateWithLifecycle()
    var topic by rememberSaveable { mutableStateOf("") }
    var focus by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) { while (true) { vm.refreshTopics(); delay(8_000) } }

    fun submit() {
        if (topic.isBlank()) return
        vm.scheduleTopic(topic, focus)
        topic = ""; focus = ""
        focusManager.clearFocus()
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text("Scheduled topics", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { vm.refreshTopics() }) { Icon(Icons.Outlined.Refresh, "Refresh", tint = Flash.TextDim) }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            item {
                Text(
                    "Topics queued here wait for a worker to generate cards and sync them back as decks.",
                    style = MaterialTheme.typography.bodyMedium, color = Flash.TextDim,
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    topic, { topic = it }, label = { Text("Topic") }, placeholder = { Text("e.g. Bloom filters") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    focus, { focus = it }, label = { Text("Focus (optional)") }, placeholder = { Text("Your level, an angle, or \"30 cards\"") },
                    singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }), modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = ::submit, enabled = topic.isNotBlank(), modifier = Modifier.fillMaxWidth().height(50.dp)) {
                    Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp)); Text("  Schedule")
                }
                AnimatedVisibility(error != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Surface(shape = RoundedCornerShape(12.dp), color = Flash.Danger.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Flash.Red, modifier = Modifier.padding(12.dp))
                    }
                }
                val list = topics
                SectionLabel(if (list == null) "Queue" else "Queue · ${list.size}", Modifier.padding(top = 18.dp))
            }
            val list = topics
            when {
                list == null && error == null -> item {
                    Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = Accent)
                    }
                }
                list.isNullOrEmpty() -> item {
                    Text(
                        "Nothing queued. Add a topic above.",
                        style = MaterialTheme.typography.bodySmall, color = Flash.TextMuted, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp).animateItem(),
                    )
                }
                else -> items(list, key = { it.id }) { t ->
                    TopicRow(t, onRetry = { vm.retryTopic(t) }, onRemove = { vm.removeTopic(t) },
                        modifier = Modifier.animateItem().padding(vertical = 5.dp))
                }
            }
            item { Spacer(Modifier.navigationBarsPadding().height(24.dp)) }
        }
    }
}

@Composable
private fun TopicRow(t: ScheduledTopic, onRetry: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val border by animateColorAsState(
        when { t.failed -> Flash.Danger.copy(alpha = 0.5f); t.working -> Accent.copy(alpha = 0.5f); else -> Flash.Outline },
        tween(250), label = "topic-border",
    )
    Surface(shape = RoundedCornerShape(18.dp), color = Flash.Surface, border = BorderStroke(1.dp, border), modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp).animateContentSize(tween(220)), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.topic, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (t.failed) {
                    Text(t.error, style = MaterialTheme.typography.bodySmall, color = Flash.Red, maxLines = 3, overflow = TextOverflow.Ellipsis)
                } else {
                    Text(
                        listOfNotNull(t.focus.ifBlank { null }, "added " + if (System.currentTimeMillis() - t.createdAt < 60_000) "just now" else DateUtils.getRelativeTimeSpanString(t.createdAt)).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = Flash.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            AnimatedContent(t.status, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }, label = "status") { s ->
                when (s) {
                    ScheduledTopic.WORKING -> StatusPill("Writing", Accent) {
                        CircularProgressIndicator(Modifier.size(10.dp), strokeWidth = 1.5.dp, color = Accent)
                        Spacer(Modifier.width(6.dp))
                    }
                    ScheduledTopic.FAILED -> TextButton(onClick = onRetry) { Text("Retry", color = Flash.Red) }
                    else -> StatusPill("Queued", Flash.TextDim)
                }
            }
            IconButton(onClick = onRemove) { Icon(Icons.Outlined.Close, "Remove from the queue", tint = Flash.TextMuted, modifier = Modifier.size(18.dp)) }
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color, lead: @Composable () -> Unit = {}) {
    Surface(shape = CircleShape, color = color.copy(alpha = 0.14f)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            lead()
            Text(text, style = MaterialTheme.typography.labelMedium, color = color)
        }
    }
}

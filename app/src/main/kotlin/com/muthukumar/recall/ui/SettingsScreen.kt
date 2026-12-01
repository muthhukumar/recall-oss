package com.muthukumar.recall.ui

import android.Manifest
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muthukumar.recall.design.BackButton
import com.muthukumar.recall.notify.ReviewReminder
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: FlashViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val syncing by vm.syncing.collectAsStateWithLifecycle()
    var perDay by remember { mutableFloatStateOf(vm.repo.newPerDay.toFloat()) }
    var reminder by remember { mutableStateOf(vm.repo.reminderOn) }
    var at by remember { mutableIntStateOf(vm.repo.reminderAt) }
    var picking by remember { mutableStateOf(false) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        reminder = true
        vm.setReminder(true, at)
        if (!granted) vm.say("Notifications are off for Recall, so the reminder can't show")
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val text = vm.exportAll()
            runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) } }
                .onSuccess { vm.say("Backup saved") }.onFailure { vm.say("Couldn't save the file") }
        }
    }

    fun timeLabel(m: Int) = DateUtils.formatDateTime(context, java.time.LocalDate.now().atTime(m / 60, m % 60)
        .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), DateUtils.FORMAT_SHOW_TIME)

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text("Settings", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            SectionLabel("Daily review")
            FlashCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("New cards per day", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    RollingNumber(perDay.roundToInt(), MaterialTheme.typography.titleMedium, Accent)
                }
                Slider(perDay, { perDay = it }, valueRange = 5f..60f, steps = 10,
                    onValueChangeFinished = { vm.setNewPerDay(perDay.roundToInt()) })
                Text("Fewer new cards keep daily reviews short. Cards you've seen come back on their own schedule.",
                    style = MaterialTheme.typography.bodySmall, color = Flash.TextMuted)
            }
            Spacer(Modifier.height(10.dp))
            FlashCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Daily reminder", style = MaterialTheme.typography.titleSmall)
                        Text("Only when cards are due", style = MaterialTheme.typography.bodySmall, color = Flash.TextMuted)
                    }
                    Switch(reminder, { on ->
                        if (on && Build.VERSION.SDK_INT >= 33 && !ReviewReminder.canPost(context)) {
                            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            reminder = on
                            vm.setReminder(on, at)
                        }
                    })
                }
                AnimatedVisibility(reminder, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    OutlinedButton(onClick = { picking = true }, modifier = Modifier.padding(top = 10.dp)) { Text("At ${timeLabel(at)}") }
                }
            }

            SectionLabel("Sync", Modifier.padding(top = 14.dp))
            FlashCard {
                Text(vm.repo.backendLabel(), style = MaterialTheme.typography.titleSmall)
                val last = vm.repo.lastSync()
                Text(if (last > 0) "Last synced ${DateUtils.getRelativeTimeSpanString(last)}" else "Not synced yet",
                    style = MaterialTheme.typography.bodySmall, color = Flash.TextMuted)
                Button(onClick = { vm.sync() }, enabled = !syncing, modifier = Modifier.padding(top = 10.dp)) {
                    Text(if (syncing) "Syncing…" else "Sync now")
                }
            }

            SectionLabel("Backup", Modifier.padding(top = 14.dp))
            FlashCard {
                Text("Every deck in one file, in the same format the importer reads.", style = MaterialTheme.typography.bodySmall, color = Flash.TextDim)
                OutlinedButton(onClick = { saver.launch("recall-backup.flashcards.json") }, modifier = Modifier.padding(top = 10.dp)) {
                    Text("Export all decks")
                }
            }

            SectionLabel("Account", Modifier.padding(top = 14.dp))
            FlashCard {
                Text(vm.userEmail.ifBlank { "Signed in" }, style = MaterialTheme.typography.titleSmall)
                Text("Synced per account to Cloud Firestore.", style = MaterialTheme.typography.bodySmall, color = Flash.TextMuted)
                TextButton(onClick = { vm.signOut() }, modifier = Modifier.padding(top = 4.dp)) {
                    Text("Sign out", color = Flash.Red)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (picking) {
        val state = rememberTimePickerState(at / 60, at % 60)
        AlertDialog(
            onDismissRequest = { picking = false }, containerColor = Flash.Surface,
            text = { TimePicker(state) },
            confirmButton = {
                Button(onClick = {
                    at = state.hour * 60 + state.minute
                    vm.setReminder(true, at)
                    picking = false
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FlashCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = Flash.Surface, contentColor = Flash.Text,
        border = BorderStroke(1.dp, Flash.Outline), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

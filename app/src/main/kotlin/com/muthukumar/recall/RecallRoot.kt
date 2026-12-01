package com.muthukumar.recall

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muthukumar.recall.data.AuthState
import com.muthukumar.recall.data.FlashRepository
import com.muthukumar.recall.nav.DeepLink
import com.muthukumar.recall.ui.Accent
import com.muthukumar.recall.ui.AuthScreen
import com.muthukumar.recall.ui.CardEditor
import com.muthukumar.recall.ui.DeckScreen
import com.muthukumar.recall.ui.Flash
import com.muthukumar.recall.ui.FlashTheme
import com.muthukumar.recall.ui.FlashViewModel
import com.muthukumar.recall.ui.HomeScreen
import com.muthukumar.recall.ui.ImportScreen
import com.muthukumar.recall.ui.PromptScreen
import com.muthukumar.recall.ui.ReviewScreen
import com.muthukumar.recall.ui.ScheduleScreen
import com.muthukumar.recall.ui.Scope
import com.muthukumar.recall.ui.SettingsScreen

sealed interface FlashScreen {
    data object Home : FlashScreen
    data class Deck(val id: String) : FlashScreen
    data object Review : FlashScreen
    data class Import(val text: String = "") : FlashScreen
    data object Prompt : FlashScreen
    data class EditCard(val cardId: String?, val deckId: String?) : FlashScreen
    data object Settings : FlashScreen
    data object Schedule : FlashScreen
}

/** Root composable for Recall, gating the flashcard workspace behind Firebase Auth. */
@Composable
fun RecallRoot() {
    val vm: FlashViewModel = viewModel()
    val authState by vm.authState.collectAsStateWithLifecycle()

    FlashTheme {
        Surface(Modifier.fillMaxSize(), color = Flash.Bg, contentColor = Flash.Text) {
            AnimatedContent(
                targetState = authState,
                contentKey = { it::class },
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                label = "auth-gate",
            ) { state ->
                when (state) {
                    AuthState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.5.dp, color = Accent)
                    }
                    AuthState.SignedOut -> AuthScreen(vm.auth)
                    is AuthState.SignedIn -> RecallApp(vm)
                }
            }
        }
    }
}

@Composable
private fun RecallApp(vm: FlashViewModel) {
    val stack = remember { mutableStateListOf<FlashScreen>(FlashScreen.Home) }
    val screen = stack.last()
    fun push(s: FlashScreen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun replace(s: FlashScreen) { stack[stack.lastIndex] = s }
    // Held here, not in HomeScreen, so the dashboard keeps its scroll position while a deck is open.
    val homeList = rememberLazyListState()

    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        vm.consumeMessage()
        val undoable = m.startsWith("Deleted “")
        val r = snackbar.showSnackbar(m, actionLabel = if (undoable) "Undo" else null, duration = SnackbarDuration.Short)
        if (undoable && r == SnackbarResult.ActionPerformed) vm.undoDeleteDeck()
    }

    // Shared in from an AI app → straight to the import preview.
    val pending by FlashRepository.pendingImport.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        val text = pending ?: return@LaunchedEffect
        FlashRepository.pendingImport.value = null
        if (screen is FlashScreen.Import) replace(FlashScreen.Import(text)) else push(FlashScreen.Import(text))
    }

    // Opened from the daily reminder notification → start reviewing.
    val decks by vm.decks.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val openReview by DeepLink.openReview.collectAsStateWithLifecycle()
    LaunchedEffect(decks != null, cards.isNotEmpty(), openReview) {
        if (decks == null || cards.isEmpty() || !openReview) return@LaunchedEffect
        DeepLink.consumeReview()
        if (screen !is FlashScreen.Review && vm.start(Scope.All)) {
            push(FlashScreen.Review)
        }
    }

    BackHandler(enabled = stack.size > 1) {
        if (screen is FlashScreen.Review) vm.endSession()
        pop()
    }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = stack.size to screen,
            transitionSpec = {
                val forward = targetState.first >= initialState.first
                val review = targetState.second is FlashScreen.Review || initialState.second is FlashScreen.Review
                if (review) {
                    (fadeIn(tween(220)) + scaleIn(tween(260), initialScale = if (forward) 0.94f else 1.04f)) togetherWith
                        (fadeOut(tween(160)) + scaleOut(tween(220), targetScale = if (forward) 1.04f else 0.94f))
                } else {
                    (slideInHorizontally(tween(260)) { w -> if (forward) w / 4 else -w / 4 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220)) { w -> if (forward) -w / 6 else w / 6 } + fadeOut(tween(160)))
                }
            },
            contentKey = { it.second },
            label = "flash-nav",
        ) { (_, s) ->
            when (s) {
                FlashScreen.Home -> HomeScreen(
                    vm,
                    onDeck = { push(FlashScreen.Deck(it)) },
                    onReview = { scope, practice -> if (vm.start(scope, practice)) push(FlashScreen.Review) else vm.say("Nothing due right now") },
                    onImport = { push(FlashScreen.Import()) },
                    onPrompt = { push(FlashScreen.Prompt) },
                    onNewCard = { push(FlashScreen.EditCard(null, null)) },
                    onSettings = { push(FlashScreen.Settings) },
                    onSchedule = { push(FlashScreen.Schedule) },
                    listState = homeList,
                )
                is FlashScreen.Deck -> DeckScreen(
                    vm, s.id,
                    onBack = ::pop,
                    onStudy = { practice -> if (vm.start(Scope.OfDeck(s.id), practice)) push(FlashScreen.Review) else vm.say("Nothing due in this deck") },
                    onEditCard = { push(FlashScreen.EditCard(it, s.id)) },
                    onNewCard = { push(FlashScreen.EditCard(null, s.id)) },
                )
                FlashScreen.Review -> ReviewScreen(vm, onClose = { vm.endSession(); pop() })
                is FlashScreen.Import -> ImportScreen(
                    vm, s.text,
                    onBack = { vm.clearPreview(); pop() },
                    onPrompt = { replace(FlashScreen.Prompt) },
                    onImported = { id -> vm.clearPreview(); if (id != null) replace(FlashScreen.Deck(id)) else pop() },
                )
                FlashScreen.Prompt -> PromptScreen(vm, onBack = ::pop, onImport = { replace(FlashScreen.Import()) }, onScheduled = { replace(FlashScreen.Schedule) })
                is FlashScreen.EditCard -> CardEditor(vm, s.cardId, s.deckId, onDone = ::pop)
                FlashScreen.Settings -> SettingsScreen(vm, onBack = ::pop)
                FlashScreen.Schedule -> ScheduleScreen(vm, onBack = ::pop)
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

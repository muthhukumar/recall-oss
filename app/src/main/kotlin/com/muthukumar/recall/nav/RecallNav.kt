package com.muthukumar.recall.nav

import android.content.Context
import android.content.Intent
import com.muthukumar.recall.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Deep-link helper for notification taps and share intents. */
object RecallNav {
    const val EXTRA_REVIEW = "com.muthukumar.recall.REVIEW"

    fun open(context: Context, review: Boolean = false): Intent =
        Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_REVIEW, review)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
}

/** Coordinates review deep-links from reminder notifications into the active UI stack. */
object DeepLink {
    private val _openReview = MutableStateFlow(false)
    val openReview: StateFlow<Boolean> = _openReview.asStateFlow()

    fun requestReview() { _openReview.value = true }
    fun consumeReview() { _openReview.value = false }
}

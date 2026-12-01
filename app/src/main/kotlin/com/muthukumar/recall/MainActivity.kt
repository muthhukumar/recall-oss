package com.muthukumar.recall

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.muthukumar.recall.nav.DeepLink
import com.muthukumar.recall.nav.RecallNav
import com.muthukumar.recall.notify.ReviewReminder

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        handleIntent(intent)
        // Alarms are cleared by force-stop, app updates, and clock changes; restore when enabled.
        ReviewReminder.syncIfEnabled(this)
        setContent { RecallRoot() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(RecallNav.EXTRA_REVIEW, false) == true) {
            DeepLink.requestReview()
        }
    }
}

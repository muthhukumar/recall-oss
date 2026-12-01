package com.muthukumar.recall.share

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import com.muthukumar.recall.data.FlashRepository
import com.muthukumar.recall.nav.RecallNav

/**
 * Share target: hands the shared text (an AI's answer) or .json file to Recall,
 * which opens its import preview. Nothing is saved until you confirm there.
 */
class ImportShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
            ?: stream()?.let { uri -> runCatching { contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull() }
        if (text.isNullOrBlank()) {
            Toast.makeText(this, "Nothing to import", Toast.LENGTH_SHORT).show()
        } else {
            FlashRepository.pendingImport.value = text
            startActivity(RecallNav.open(this))
        }
        finish()
    }

    private fun stream(): Uri? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
}

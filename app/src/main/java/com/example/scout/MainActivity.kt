package com.example.scout

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.scout.domain.model.DealIngestionOutcome
import com.example.scout.domain.model.DealSource
import com.example.scout.ui.navigation.ScoutApp
import com.example.scout.ui.theme.ScoutTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val shareStatusMessage = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingShareIntent(intent)

        setContent {
            val statusMessage by shareStatusMessage.collectAsStateWithLifecycle()
            ScoutTheme {
                ScoutApp(
                    externalStatusMessage = statusMessage,
                    onExternalStatusShown = { shareStatusMessage.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val mimeType = intent.type ?: return
        if (!mimeType.startsWith("text/")) return

        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val sharedSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)

        // Consume extras so configuration changes (e.g. rotation) do not re-ingest the share.
        intent.removeExtra(Intent.EXTRA_TEXT)
        intent.removeExtra(Intent.EXTRA_SUBJECT)
        intent.action = Intent.ACTION_MAIN

        val appContainer = (application as ScoutApplication).appContainer
        lifecycleScope.launch {
            val outcome = appContainer.ingestRawDealUseCase(
                source = DealSource.SHARE_SHEET,
                rawTitle = sharedSubject,
                rawText = sharedText
            )
            shareStatusMessage.value = when (outcome) {
                is DealIngestionOutcome.Saved -> getString(R.string.home_deal_saved)
                is DealIngestionOutcome.Duplicate -> getString(R.string.home_deal_duplicate)
                DealIngestionOutcome.IgnoredEmpty -> getString(R.string.home_deal_empty)
            }
        }
    }
}

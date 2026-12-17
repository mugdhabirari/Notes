package com.oursecretnotes.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.oursecretnotes.app.data.PendingPlay
import com.oursecretnotes.app.sync.Jobs
import com.oursecretnotes.app.ui.AppRoot
import com.oursecretnotes.app.ui.theme.OurSecretNotesTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleWidgetTap(intent)
        setContent {
            OurSecretNotesTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppRoot()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleWidgetTap(intent)
    }

    /** The widget's 🎤 bubble was tapped: play that voice note. */
    private fun handleWidgetTap(intent: Intent?) {
        intent?.getStringExtra("play_voice")?.takeIf { it.isNotBlank() }?.let { PendingPlay.itemId.value = it }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app: make sure the widget shows the latest.
        Jobs.refreshWidgetNow(applicationContext)
    }
}

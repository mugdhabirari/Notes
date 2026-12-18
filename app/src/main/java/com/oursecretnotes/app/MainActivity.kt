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
import androidx.lifecycle.lifecycleScope
import com.oursecretnotes.app.data.PendingOpen
import com.oursecretnotes.app.data.PendingPlay
import com.oursecretnotes.app.data.Prefs
import com.oursecretnotes.app.sync.Jobs
import com.oursecretnotes.app.ui.AppRoot
import com.oursecretnotes.app.ui.theme.OurSecretNotesTheme
import com.oursecretnotes.app.widget.OurWidget
import com.oursecretnotes.app.widget.WidgetCache
import kotlinx.coroutines.launch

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

    /** Something on the widget was tapped: a 🎤 bubble (play it) or a button (Record / Note / photo). */
    private fun handleWidgetTap(intent: Intent?) {
        intent?.getStringExtra("play_voice")?.takeIf { it.isNotBlank() }?.let { PendingPlay.itemId.value = it }
        intent?.getStringExtra("open")?.takeIf { it.isNotBlank() }?.let { PendingOpen.what.value = it }
        // Handle each tap once, even if the activity is recreated (e.g. after rotating).
        intent?.removeExtra("play_voice")
        intent?.removeExtra("open")
    }

    override fun onResume() {
        super.onResume()
        // Opening the app counts as seeing what's new; clear the locked widget's unread dot.
        val prefs = Prefs(this)
        if (prefs.pairId == null) return
        val seen = maxOf(System.currentTimeMillis(), WidgetCache.load(this).lastFromThem() ?: 0L)
        if (seen > prefs.lastSeenTheirs) {
            prefs.lastSeenTheirs = seen
            lifecycleScope.launch { OurWidget.redraw(applicationContext) }
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app: make sure the widget shows the latest.
        Jobs.refreshWidgetNow(applicationContext)
    }
}

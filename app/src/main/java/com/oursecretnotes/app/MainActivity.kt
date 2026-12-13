package com.oursecretnotes.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.oursecretnotes.app.sync.Jobs
import com.oursecretnotes.app.ui.AppRoot
import com.oursecretnotes.app.ui.theme.OurSecretNotesTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OurSecretNotesTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppRoot()
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app: make sure the widget shows the latest.
        Jobs.refreshWidgetNow(applicationContext)
    }
}

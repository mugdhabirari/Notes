package com.oursecretnotes.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.oursecretnotes.app.data.Prefs
import com.oursecretnotes.app.sync.Jobs

class OurApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Jobs.createChannel(this)
        Jobs.schedulePeriodic(this)
        // Widget privacy: lock the widget again as soon as the screen turns off.
        ContextCompat.registerReceiver(
            this,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val prefs = Prefs(context)
                    if (prefs.privateWidget && prefs.revealUntil > System.currentTimeMillis()) {
                        prefs.revealUntil = 0L
                        Jobs.refreshWidgetNow(context)
                    }
                }
            },
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }
}

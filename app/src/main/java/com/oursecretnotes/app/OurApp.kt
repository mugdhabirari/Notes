package com.oursecretnotes.app

import android.app.Application
import com.oursecretnotes.app.sync.Jobs

class OurApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Jobs.createChannel(this)
        Jobs.schedulePeriodic(this)
    }
}

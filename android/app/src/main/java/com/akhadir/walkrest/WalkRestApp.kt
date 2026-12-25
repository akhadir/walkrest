package com.akhadir.walkrest

import android.app.Application
import com.akhadir.walkrest.notify.Notifier

class WalkRestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.ensureChannels(this)
    }
}

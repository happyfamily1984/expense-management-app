package com.happyfamily.jichulnote

import android.app.Application
import com.happyfamily.jichulnote.capture.Notifier
import com.happyfamily.jichulnote.engine.Engine

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Engine.app = this
        Notifier.createChannel(this)
    }
}

package com.azharprojects.mictospeakerpro

import android.content.Context

object AudioSessionHolder {
    private var engineInstance: AudioEngine? = null
    var onServiceStateChanged: ((Boolean) -> Unit)? = null
    var onMuteStateChanged: ((Boolean) -> Unit)? = null

    fun getEngine(context: Context): AudioEngine {
        if (engineInstance == null) {
            engineInstance = AudioEngine(context.applicationContext)
        }
        return engineInstance!!
    }
}

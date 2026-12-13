package com.azharprojects.mictospeakerpro

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        AppPreferences(this).applyAll()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        val engine = AudioSessionHolder.getEngine(this)
        val delay = if (engine.isRunning) 0L else 1200L

        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }, delay)
    }
}

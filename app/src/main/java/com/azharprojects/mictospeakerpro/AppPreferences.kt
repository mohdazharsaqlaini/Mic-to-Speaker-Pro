package com.azharprojects.mictospeakerpro

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

class AppPreferences(private val context: Context) {

    private val prefs = context.getSharedPreferences("mic_pro_settings", Context.MODE_PRIVATE)

    var autoRecordSessions: Boolean
        get() = prefs.getBoolean("auto_record_sessions", true)
        set(value) = prefs.edit().putBoolean("auto_record_sessions", value).apply()

    var keepScreenAwake: Boolean
        get() = prefs.getBoolean("keep_screen_awake", true)
        set(value) = prefs.edit().putBoolean("keep_screen_awake", value).apply()

    var vibrateOnActions: Boolean
        get() = prefs.getBoolean("vibrate_on_actions", true)
        set(value) = prefs.edit().putBoolean("vibrate_on_actions", value).apply()

    var languageCode: String
        get() = prefs.getString("language_code", "en") ?: "en"
        set(value) {
            prefs.edit().putString("language_code", value).apply()
            applyLanguage(value)
        }

    var themeMode: String
        get() = prefs.getString("theme_mode", "dark") ?: "dark"
        set(value) {
            prefs.edit().putString("theme_mode", value).apply()
            applyTheme(value)
        }

    fun applyAll() {
        applyTheme(themeMode)
        applyLanguage(languageCode)
    }

    fun applyLanguage(code: String) {
        val locales = LocaleListCompat.forLanguageTags(code)
        AppCompatDelegate.setApplicationLocales(locales)
    }

    fun applyTheme(mode: String) {
        val nightMode = when (mode) {
            "light" -> AppCompatDelegate.MODE_NIGHT_NO
            "system" -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            else -> AppCompatDelegate.MODE_NIGHT_YES
        }
        AppCompatDelegate.setDefaultNightMode(nightMode)
    }

    @Suppress("DEPRECATION")
    fun triggerHaptic() {
        if (!vibrateOnActions) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(
                    VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                v.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (_: Exception) {
        }
    }
}

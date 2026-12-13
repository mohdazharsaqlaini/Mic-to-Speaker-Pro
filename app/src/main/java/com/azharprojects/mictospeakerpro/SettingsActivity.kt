package com.azharprojects.mictospeakerpro

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.azharprojects.mictospeakerpro.databinding.ActivitySettingsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var prefs: AppPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = AppPreferences(this)
        updateSummaries()
        setupListeners()
    }

    private fun updateSummaries() {
        binding.switchAutoRecord.isChecked = prefs.autoRecordSessions
        binding.switchKeepAwake.isChecked = prefs.keepScreenAwake
        binding.switchVibrate.isChecked = prefs.vibrateOnActions

        binding.tvCurrentLanguage.text = if (prefs.languageCode == "hi") {
            "हिन्दी (Hindi)"
        } else {
            "English"
        }

        binding.tvCurrentTheme.text = when (prefs.themeMode) {
            "light" -> "Light"
            "system" -> "System"
            else -> "Dark"
        }
    }

    private fun setupListeners() {
        binding.btnBackSettings.setOnClickListener {
            finish()
        }

        binding.switchAutoRecord.setOnCheckedChangeListener { _, isChecked ->
            prefs.autoRecordSessions = isChecked
            AudioSessionHolder.getEngine(this).autoRecordEnabled = isChecked
            prefs.triggerHaptic()
        }

        binding.switchKeepAwake.setOnCheckedChangeListener { _, isChecked ->
            prefs.keepScreenAwake = isChecked
            prefs.triggerHaptic()
        }

        binding.switchVibrate.setOnCheckedChangeListener { _, isChecked ->
            prefs.vibrateOnActions = isChecked
            if (isChecked) prefs.triggerHaptic()
        }

        binding.rowLanguage.setOnClickListener {
            val languages = arrayOf("English", "हिन्दी (Hindi)")
            val codes = arrayOf("en", "hi")
            val checkedIndex = if (prefs.languageCode == "hi") 1 else 0

            MaterialAlertDialogBuilder(this)
                .setTitle("Choose language / भाषा चुनें")
                .setSingleChoiceItems(languages, checkedIndex) { dialog, which ->
                    prefs.triggerHaptic()
                    prefs.languageCode = codes[which]
                    dialog.dismiss()
                    recreate()
                }
                .setNegativeButton("Close", null)
                .show()
        }

        binding.rowTheme.setOnClickListener {
            val themes = arrayOf("System", "Dark", "Light")
            val modeKeys = arrayOf("system", "dark", "light")
            val checkedIndex = modeKeys.indexOf(prefs.themeMode).coerceAtLeast(1)

            MaterialAlertDialogBuilder(this)
                .setTitle("Choose theme")
                .setSingleChoiceItems(themes, checkedIndex) { dialog, which ->
                    prefs.triggerHaptic()
                    prefs.themeMode = modeKeys[which]
                    updateSummaries()
                    dialog.dismiss()
                }
                .setNegativeButton("Close", null)
                .show()
        }

        binding.rowPrivacy.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("Privacy Policy")
                .setMessage(
                    "100% Offline & Private:\n\n" +
                    "• Microphone audio is processed in real time only on your device.\n" +
                    "• No audio, analytics, or personal data is ever uploaded to any server.\n" +
                    "• Saved recordings stay inside your phone's private storage unless you choose to export or share them."
                )
                .setPositiveButton("OK", null)
                .show()
        }

        binding.rowAbout.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle("About Mic to Speaker Pro")
                .setMessage(
                    "Version: v1.0.0\n\n" +
                    "Low-latency real-time microphone to speaker routing with Echo/Reverb, Voice Changer, Background Music Mixer, Noise Reduction, and Lock-Screen support."
                )
                .setPositiveButton("CLOSE", null)
                .show()
        }
    }
}

package com.azharprojects.mictospeakerpro

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.azharprojects.mictospeakerpro.databinding.ActivityMainBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var audioEngine: AudioEngine
    private lateinit var deviceHelper: AudioDeviceHelper
    private lateinit var prefs: AppPreferences

    private var selectedInput: AudioDeviceItem? = null
    private var selectedOutput: AudioDeviceItem? = null
    private var bgMusicPlayer: MediaPlayer? = null
    private var bgMusicVolume: Float = 0.4f

    private val timerHandler = Handler(Looper.getMainLooper())
    private val timerRunnable = object : Runnable {
        override fun run() {
            if (audioEngine.isRunning && audioEngine.sessionStartTimeMs > 0L) {
                val elapsedSec = ((SystemClock.elapsedRealtime() - audioEngine.sessionStartTimeMs) / 1000L).coerceAtLeast(0L)
                val hrs = elapsedSec / 3600
                val mins = (elapsedSec % 3600) / 60
                val secs = elapsedSec % 60
                binding.tvSessionTimer.text = String.format(Locale.getDefault(), "%02d:%02d:%02d", hrs, mins, secs)
                timerHandler.postDelayed(this, 500L)
            }
        }
    }

    private val pickBgAudioLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            setupBackgroundMusic(uri)
        }
    }

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val micGranted = permissions[Manifest.permission.RECORD_AUDIO] == true ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        if (micGranted) {
            startLiveMicService()
        } else {
            Toast.makeText(this, "Microphone permission is required", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        prefs = AppPreferences(this)
        prefs.applyAll()
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        audioEngine = AudioSessionHolder.getEngine(this)
        audioEngine.autoRecordEnabled = prefs.autoRecordSessions
        deviceHelper = AudioDeviceHelper(this)

        syncUiWithCurrentEngineState()
        refreshDefaultDevices()
        setupListeners()
    }

    override fun onStart() {
        super.onStart()
        audioEngine.autoRecordEnabled = prefs.autoRecordSessions
        syncUiWithCurrentEngineState()
        deviceHelper.onDevicesChanged = {
            runOnUiThread {
                refreshDefaultDevices()
            }
        }
        deviceHelper.registerListener()

        AudioSessionHolder.onServiceStateChanged = { isLive ->
            runOnUiThread {
                updateUiState(isLive)
            }
        }
        AudioSessionHolder.onMuteStateChanged = { isMuted ->
            runOnUiThread {
                updateMuteButtonUi(isMuted)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        deviceHelper.unregisterListener()
        timerHandler.removeCallbacks(timerRunnable)
    }

    private fun syncUiWithCurrentEngineState() {
        updateUiState(audioEngine.isRunning)
        updateMuteButtonUi(audioEngine.isMuted)

        binding.sliderGain.value = audioEngine.dsp.gain.coerceIn(0.3f, 3.0f)
        binding.tvGainValue.text = "${String.format("%.1f", audioEngine.dsp.gain)}x"

        val echoOn = audioEngine.dsp.echoEnabled
        binding.switchLiveEcho.isChecked = echoOn
        binding.layoutLiveEchoControls.visibility = if (echoOn) View.VISIBLE else View.GONE

        binding.sliderLiveEchoDelay.value = audioEngine.dsp.echoDelayMs.toFloat().coerceIn(50f, 500f)
        binding.tvLiveEchoDelay.text = "${audioEngine.dsp.echoDelayMs} ms"
        val echoPct = (audioEngine.dsp.echoFeedback * 100).toInt().coerceIn(10, 70)
        binding.sliderLiveEchoLevel.value = echoPct.toFloat()
        binding.tvLiveEchoPercent.text = "$echoPct%"

        binding.switchFeedbackGuard.isChecked = audioEngine.dsp.feedbackGuardEnabled
    }

    private fun refreshDefaultDevices() {
        val inputs = deviceHelper.getAvailableInputDevices()
        val outputs = deviceHelper.getAvailableOutputDevices()

        if (selectedInput == null || inputs.none { it.name == selectedInput?.name }) {
            selectedInput = inputs.first()
        }
        if (selectedOutput == null || outputs.none { it.name == selectedOutput?.name }) {
            selectedOutput = outputs.firstOrNull { it.subtitle != "Built-in" } ?: outputs.first()
        }

        applySelectedDevices()
    }

    private fun applySelectedDevices() {
        selectedInput?.let { input ->
            binding.tvInputDevice.text = input.name
            binding.tvInputSubtitle.text = "${input.subtitle} • Selected"
            binding.tvLiveInputName.text = "${input.name} (${input.subtitle})"
            audioEngine.preferredInputDevice = input.deviceInfo
        }

        selectedOutput?.let { output ->
            binding.tvOutputDevice.text = output.name
            binding.tvOutputSubtitle.text = "${output.subtitle} • Selected"
            binding.tvLiveOutputName.text = "↓  ${output.name} (${output.subtitle})"
            audioEngine.preferredOutputDevice = output.deviceInfo
        }
    }

    private fun setupListeners() {
        binding.layoutSelectInput.setOnClickListener {
            prefs.triggerHaptic()
            showInputPickerDialog()
        }

        binding.layoutSelectOutput.setOnClickListener {
            prefs.triggerHaptic()
            showOutputPickerDialog()
        }

        binding.btnSettings.setOnClickListener {
            prefs.triggerHaptic()
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.btnRecordings.setOnClickListener {
            prefs.triggerHaptic()
            if (audioEngine.isRunning) {
                stopLiveMicService()
            }
            startActivity(Intent(this, RecordingsActivity::class.java))
        }

        binding.btnMuteOutput.setOnClickListener {
            prefs.triggerHaptic()
            if (audioEngine.isRunning) {
                val intent = Intent(this, AudioForegroundService::class.java).apply {
                    action = AudioForegroundService.ACTION_TOGGLE_MUTE
                }
                startService(intent)
            } else {
                audioEngine.isMuted = !audioEngine.isMuted
                updateMuteButtonUi(audioEngine.isMuted)
            }
        }

        binding.sliderGain.addOnChangeListener { _, value, _ ->
            val rounded = String.format("%.1f", value)
            binding.tvGainValue.text = "${rounded}x"
            audioEngine.dsp.gain = value
        }

        binding.toggleVoiceChanger.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            prefs.triggerHaptic()
            audioEngine.dsp.voiceMode = when (checkedId) {
                R.id.btnVoiceBass -> VoiceEffectMode.DEEP_BASS
                R.id.btnVoicePitch -> VoiceEffectMode.HIGH_PITCH
                R.id.btnVoiceRobot -> VoiceEffectMode.ROBOT
                else -> VoiceEffectMode.NORMAL
            }
        }

        binding.btnPickBgMusic.setOnClickListener {
            prefs.triggerHaptic()
            pickBgAudioLauncher.launch("audio/*")
        }

        binding.btnRemoveBgMusic.setOnClickListener {
            prefs.triggerHaptic()
            clearBackgroundMusic()
        }

        binding.btnPlayPauseBgMusic.setOnClickListener {
            val mp = bgMusicPlayer ?: return@setOnClickListener
            if (mp.isPlaying) {
                mp.pause()
                binding.btnPlayPauseBgMusic.text = "Play"
            } else {
                mp.start()
                binding.btnPlayPauseBgMusic.text = "Pause"
            }
        }

        binding.sliderBgMusicVol.addOnChangeListener { _, value, _ ->
            bgMusicVolume = value
            bgMusicPlayer?.setVolume(value, value)
        }

        binding.switchLiveEcho.setOnCheckedChangeListener { _, isChecked ->
            audioEngine.dsp.echoEnabled = isChecked
            binding.layoutLiveEchoControls.visibility = if (isChecked) View.VISIBLE else View.GONE
        }

        binding.sliderLiveEchoDelay.addOnChangeListener { _, value, _ ->
            val ms = value.toInt()
            binding.tvLiveEchoDelay.text = "$ms ms"
            audioEngine.dsp.echoDelayMs = ms
        }

        binding.sliderLiveEchoLevel.addOnChangeListener { _, value, _ ->
            val percent = value.toInt()
            binding.tvLiveEchoPercent.text = "$percent%"
            audioEngine.dsp.echoFeedback = percent / 100f
        }

        binding.toggleNoiseReduction.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            audioEngine.dsp.noiseMode = when (checkedId) {
                R.id.btnNoiseOff -> NoiseReductionMode.OFF
                R.id.btnNoiseStrong -> NoiseReductionMode.STRONG
                else -> NoiseReductionMode.NORMAL
            }
            audioEngine.updateHardwareEffects()
        }

        binding.switchFeedbackGuard.setOnCheckedChangeListener { _, isChecked ->
            audioEngine.dsp.feedbackGuardEnabled = isChecked
            audioEngine.updateHardwareEffects()
        }

        binding.btnStartMic.setOnClickListener {
            prefs.triggerHaptic()
            checkPermissionsAndStart()
        }

        binding.btnStopMicCircle.setOnClickListener {
            prefs.triggerHaptic()
            stopLiveMicService()
        }

        audioEngine.onAudioLevelChanged = { level ->
            runOnUiThread {
                val pct = (level * 100).toInt()
                binding.waveformView.updateAmplitude(if (audioEngine.isMuted) 0f else level)
                binding.tvVoiceHealth.text = when {
                    audioEngine.isMuted -> "Output is muted"
                    pct > 88 -> "Voice is very loud (High gain)"
                    else -> "Voice level is okay"
                }
            }
        }
    }

    private fun setupBackgroundMusic(uri: Uri) {
        try {
            bgMusicPlayer?.stop()
            bgMusicPlayer?.release()
            bgMusicPlayer = MediaPlayer.create(this, uri)?.apply {
                isLooping = true
                setVolume(bgMusicVolume, bgMusicVolume)
                start()
            }
            binding.tvBgMusicName.text = getFileNameFromUri(uri)
            binding.layoutBgMusicControls.visibility = View.VISIBLE
            binding.btnRemoveBgMusic.visibility = View.VISIBLE
            binding.btnPlayPauseBgMusic.text = "Pause"
        } catch (e: Exception) {
            Toast.makeText(this, "Cannot play audio: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun clearBackgroundMusic() {
        try {
            bgMusicPlayer?.stop()
            bgMusicPlayer?.release()
        } catch (_: Exception) {
        }
        bgMusicPlayer = null
        binding.tvBgMusicName.text = "No track selected"
        binding.layoutBgMusicControls.visibility = View.GONE
        binding.btnRemoveBgMusic.visibility = View.GONE
    }

    private fun getFileNameFromUri(uri: Uri): String {
        var name = "Selected Audio Track"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && index >= 0) {
                name = cursor.getString(index)
            }
        }
        return name
    }

    private fun updateMuteButtonUi(isMuted: Boolean) {
        if (isMuted) {
            binding.btnMuteOutput.text = "Output muted"
            binding.btnMuteOutput.setTextColor(ContextCompat.getColor(this, R.color.orange_primary))
        } else {
            binding.btnMuteOutput.text = "Mute output"
            binding.btnMuteOutput.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        }
    }

    private fun showInputPickerDialog() {
        val inputs = deviceHelper.getAvailableInputDevices()
        val labels = inputs.map { "${it.name} (${it.subtitle})" }.toTypedArray()
        val checkedIndex = inputs.indexOfFirst { it.name == selectedInput?.name }.coerceAtLeast(0)

        MaterialAlertDialogBuilder(this)
            .setTitle("Choose input microphone")
            .setSingleChoiceItems(labels, checkedIndex) { dialog, which ->
                selectedInput = inputs[which]
                applySelectedDevices()
                dialog.dismiss()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showOutputPickerDialog() {
        val outputs = deviceHelper.getAvailableOutputDevices()
        val labels = outputs.map { "${it.name} (${it.subtitle})" }.toTypedArray()
        val checkedIndex = outputs.indexOfFirst { it.name == selectedOutput?.name }.coerceAtLeast(0)

        MaterialAlertDialogBuilder(this)
            .setTitle("Choose output speaker")
            .setSingleChoiceItems(labels, checkedIndex) { dialog, which ->
                selectedOutput = outputs[which]
                applySelectedDevices()
                dialog.dismiss()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun checkPermissionsAndStart() {
        val needed = mutableListOf<String>()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (needed.isEmpty()) {
            startLiveMicService()
        } else {
            requestPermissionsLauncher.launch(needed.toTypedArray())
        }
    }

    private fun startLiveMicService() {
        audioEngine.autoRecordEnabled = prefs.autoRecordSessions
        applySelectedDevices()
        val intent = Intent(this, AudioForegroundService::class.java).apply {
            action = AudioForegroundService.ACTION_START
        }
        ContextCompat.startForegroundService(this, intent)
    }

    private fun stopLiveMicService() {
        val intent = Intent(this, AudioForegroundService::class.java).apply {
            action = AudioForegroundService.ACTION_STOP
        }
        startService(intent)

        try {
            if (bgMusicPlayer?.isPlaying == true) {
                bgMusicPlayer?.pause()
                binding.btnPlayPauseBgMusic.text = "Play"
            }
        } catch (_: Exception) {
        }
    }

    private fun updateUiState(isLive: Boolean) {
        if (isLive) {
            binding.layoutSetupView.visibility = View.GONE
            binding.layoutLiveView.visibility = View.VISIBLE

            binding.tvLiveBadgeIndicator.text = if (audioEngine.autoRecordEnabled) {
                "● LIVE • REC"
            } else {
                "● LIVE"
            }

            val noiseLabel = when (audioEngine.dsp.noiseMode) {
                NoiseReductionMode.OFF -> "Off"
                NoiseReductionMode.STRONG -> "Strong"
                NoiseReductionMode.NORMAL -> "Normal"
            }
            binding.tvActiveNoiseStatus.text = "Noise reduction active: $noiseLabel"

            timerHandler.removeCallbacks(timerRunnable)
            timerHandler.post(timerRunnable)

            if (prefs.keepScreenAwake) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        } else {
            binding.layoutLiveView.visibility = View.GONE
            binding.layoutSetupView.visibility = View.VISIBLE
            binding.tvSessionTimer.text = "00:00:00"
            binding.waveformView.updateAmplitude(0f)

            timerHandler.removeCallbacks(timerRunnable)
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        clearBackgroundMusic()
    }
}

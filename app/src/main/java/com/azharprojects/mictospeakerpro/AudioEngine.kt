package com.azharprojects.mictospeakerpro

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Process
import android.os.SystemClock
import kotlin.concurrent.thread
import kotlin.math.max

class AudioEngine(context: Context) {

    private val sampleRate = 48000
    private val channelIn = AudioFormat.CHANNEL_IN_MONO
    private val channelOut = AudioFormat.CHANNEL_OUT_MONO
    private val encoding = AudioFormat.ENCODING_PCM_16BIT

    val dsp = AudioDspProcessor(sampleRate)
    val recordingManager = WavRecordingManager(context)

    @Volatile
    var isRunning = false
        private set

    @Volatile
    var sessionStartTimeMs: Long = 0L
        private set

    @Volatile
    var isMuted: Boolean = false

    @Volatile
    var autoRecordEnabled: Boolean = true

    var preferredInputDevice: AudioDeviceInfo? = null
        set(value) {
            field = value
            audioRecord?.preferredDevice = value
        }

    var preferredOutputDevice: AudioDeviceInfo? = null
        set(value) {
            field = value
            audioTrack?.preferredDevice = value
        }

    var onAudioLevelChanged: ((Float) -> Unit)? = null

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var streamingThread: Thread? = null

    @SuppressLint("MissingPermission")
    fun start(onError: (String) -> Unit) {
        if (isRunning) return

        val minInBuffer = AudioRecord.getMinBufferSize(sampleRate, channelIn, encoding)
        val minOutBuffer = AudioTrack.getMinBufferSize(sampleRate, channelOut, encoding)

        if (minInBuffer <= 0 || minOutBuffer <= 0) {
            onError("Device does not support 48kHz PCM audio")
            return
        }

        val bufferSizeInBytes = max(minInBuffer, minOutBuffer) * 2

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelIn,
                encoding,
                bufferSizeInBytes
            )

            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            val audioFormat = AudioFormat.Builder()
                .setSampleRate(sampleRate)
                .setEncoding(encoding)
                .setChannelMask(channelOut)
                .build()

            audioTrack = AudioTrack(
                audioAttributes,
                audioFormat,
                bufferSizeInBytes,
                AudioTrack.MODE_STREAM,
                AudioManager.AUDIO_SESSION_ID_GENERATE
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED ||
                audioTrack?.state != AudioTrack.STATE_INITIALIZED
            ) {
                stop()
                onError("Failed to initialize audio hardware")
                return
            }

            val sessionId = audioRecord!!.audioSessionId
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply {
                    enabled = dsp.noiseMode != NoiseReductionMode.OFF
                }
            }
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply {
                    enabled = dsp.feedbackGuardEnabled
                }
            }

            preferredInputDevice?.let { audioRecord?.preferredDevice = it }
            preferredOutputDevice?.let { audioTrack?.preferredDevice = it }

            dsp.reset()
            if (autoRecordEnabled) {
                recordingManager.startRecording(sampleRate)
            }

            sessionStartTimeMs = SystemClock.elapsedRealtime()
            isRunning = true
            audioRecord?.startRecording()
            audioTrack?.play()

            streamingThread = thread(start = true, name = "LiveAudioThread") {
                Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
                val shortBuffer = ShortArray(bufferSizeInBytes / 2)

                while (isRunning) {
                    val readCount = audioRecord?.read(shortBuffer, 0, shortBuffer.size) ?: 0
                    if (readCount > 0) {
                        val level = dsp.processBuffer(shortBuffer, readCount, isMuted)
                        onAudioLevelChanged?.invoke(level)

                        if (autoRecordEnabled && !isMuted) {
                            recordingManager.writeSamples(shortBuffer, readCount)
                        }

                        audioTrack?.write(shortBuffer, 0, readCount)
                    }
                }
            }
        } catch (e: Exception) {
            stop()
            onError(e.message ?: "Audio engine error")
        }
    }

    fun updateHardwareEffects() {
        try {
            noiseSuppressor?.enabled = dsp.noiseMode != NoiseReductionMode.OFF
            echoCanceler?.enabled = dsp.feedbackGuardEnabled
        } catch (_: Exception) {
        }
    }

    fun stop() {
        isRunning = false
        sessionStartTimeMs = 0L
        try {
            streamingThread?.join(300)
        } catch (_: InterruptedException) {
        }
        streamingThread = null

        recordingManager.stopRecording(sampleRate)

        try {
            noiseSuppressor?.release()
            echoCanceler?.release()
        } catch (_: Exception) {
        }
        noiseSuppressor = null
        echoCanceler = null

        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {
        }
        audioRecord = null

        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {
        }
        audioTrack = null

        onAudioLevelChanged?.invoke(0f)
    }
}

package com.azharprojects.mictospeakerpro

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.widget.Toast
import androidx.core.app.NotificationCompat

class AudioForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "mic_to_speaker_live_channel"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START = "com.azharprojects.mictospeakerpro.ACTION_START"
        const val ACTION_STOP = "com.azharprojects.mictospeakerpro.ACTION_STOP"
        const val ACTION_TOGGLE_MUTE = "com.azharprojects.mictospeakerpro.ACTION_TOGGLE_MUTE"
    }

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val engine = AudioSessionHolder.getEngine(this)
        val prefs = AppPreferences(this)

        when (intent?.action) {
            ACTION_START -> {
                engine.autoRecordEnabled = prefs.autoRecordSessions
                startForegroundWithType(buildNotification(engine.isMuted, engine.autoRecordEnabled))
                acquireWakeLock()

                if (!engine.isRunning) {
                    engine.start { errorMsg ->
                        Toast.makeText(applicationContext, errorMsg, Toast.LENGTH_LONG).show()
                        stopServiceAndAudio()
                    }
                }
                AudioSessionHolder.onServiceStateChanged?.invoke(engine.isRunning)
            }

            ACTION_TOGGLE_MUTE -> {
                engine.isMuted = !engine.isMuted
                AudioSessionHolder.onMuteStateChanged?.invoke(engine.isMuted)
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.notify(NOTIFICATION_ID, buildNotification(engine.isMuted, engine.autoRecordEnabled))
            }

            ACTION_STOP -> {
                stopServiceAndAudio()
            }
        }

        return START_STICKY
    }

    private fun startForegroundWithType(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(isMuted: Boolean, isRecording: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val muteIntent = Intent(this, AudioForegroundService::class.java).apply {
            action = ACTION_TOGGLE_MUTE
        }
        val mutePendingIntent = PendingIntent.getService(
            this, 1, muteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AudioForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 2, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = when {
            isMuted -> "Output Muted"
            isRecording -> "Live Mic & Recording Active"
            else -> "Live Mic Active (Recording Off)"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Mic to Speaker Pro")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(0, if (isMuted) "Unmute" else "Mute", mutePendingIntent)
            .addAction(0, "Stop Mic", stopPendingIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Live Microphone Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps live microphone-to-speaker active in background and lock screen"
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MicToSpeakerPro::LiveWakeLock")
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(4 * 60 * 60 * 1000L)
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
        wakeLock = null
    }

    private fun stopServiceAndAudio() {
        val engine = AudioSessionHolder.getEngine(this)
        val wasRecording = engine.autoRecordEnabled
        if (engine.isRunning) {
            engine.stop()
            val msg = if (wasRecording) {
                "Session saved to Recordings"
            } else {
                "Live mic stopped"
            }
            Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show()
        }
        AudioSessionHolder.onServiceStateChanged?.invoke(false)
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        releaseWakeLock()
    }
}

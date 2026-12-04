package com.example.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.EqraliApplication
import com.example.MainActivity
import com.example.R

class ReaderPlaybackService : Service() {

    companion object {
        const val ACTION_START_OR_UPDATE = "com.example.action.START_OR_UPDATE"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.example.action.TOGGLE_PLAY_PAUSE"
        const val ACTION_STOP = "com.example.action.STOP_PLAYBACK"
        const val EXTRA_TITLE = "extra_title"
        private const val NOTIFICATION_ID = 1001
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as EqraliApplication
        val ttsManager = app.container.ttsManager

        when (intent?.action) {
            ACTION_TOGGLE_PLAY_PAUSE -> {
                ttsManager.togglePlayPause()
                updateNotification(ttsManager.state.value)
            }
            ACTION_STOP -> {
                if (ttsManager.state.value.mode != PlaybackMode.IDLE) {
                    ttsManager.stop()
                }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE)
                    ?: ttsManager.state.value.activeTitle.ifBlank { getString(R.string.app_name) }
                val notification = buildNotification(title, ttsManager.state.value)
                startForeground(NOTIFICATION_ID, notification)
            }
        }
        return START_NOT_STICKY
    }

    private fun updateNotification(state: TtsPlaybackState) {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(
            NOTIFICATION_ID,
            buildNotification(state.activeTitle.ifBlank { getString(R.string.app_name) }, state)
        )
    }

    private fun buildNotification(title: String, state: TtsPlaybackState): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, ReaderPlaybackService::class.java).apply {
            action = ACTION_TOGGLE_PLAY_PAUSE
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            1,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ReaderPlaybackService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = if (state.isSpeaking) {
            if (state.totalSegments > 0) {
                "جاري القراءة • فقرة ${state.currentSegmentIndex + 1} من ${state.totalSegments}"
            } else {
                getString(R.string.notif_reading_now)
            }
        } else {
            "متوقف مؤقتاً"
        }

        val toggleLabel = if (state.isSpeaking) "إيقاف مؤقت" else "استئناف"

        return NotificationCompat.Builder(this, EqraliApplication.CHANNEL_PLAYBACK)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(statusText)
            .setContentIntent(contentPendingIntent)
            .setOngoing(state.isSpeaking)
            .setSilent(true)
            .addAction(android.R.drawable.ic_media_pause, toggleLabel, togglePendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إيقاف", stopPendingIntent)
            .build()
    }
}

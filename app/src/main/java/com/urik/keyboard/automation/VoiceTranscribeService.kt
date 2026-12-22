package com.urik.keyboard.automation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.urik.keyboard.R
import com.urik.keyboard.service.voice.VoiceMemoTranscriber
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * The foreground notification of a memo being transcribed (contract section 1: "under a foreground
 * notification of kxkb's") — and nothing more. The decode itself belongs to [VoiceMemoTranscriber]; this
 * service watches its progress, shows it, and leaves when there is nothing left to decode.
 */
class VoiceTranscribeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watching: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Foreground first, whatever follows: once startForegroundService was called the platform demands it.
        val shown = runCatching { startForeground(NOTIFICATION_ID, notification(null)) }.isSuccess
        if (!shown) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (watching == null) {
            val transcriber = EntryPointAccessors
                .fromApplication(applicationContext, VoiceMemoTranscriber.Access::class.java)
                .voiceMemoTranscriber()
            watching = scope.launch {
                var seen = false
                transcriber.running.collect { running ->
                    if (running != null) {
                        seen = true
                        getSystemService(NotificationManager::class.java)
                            ?.notify(NOTIFICATION_ID, notification(running))
                    } else if (seen || !transcriber.hasWork) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun notification(running: VoiceMemoTranscriber.Running?): Notification {
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.voice_memo_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val builder = Notification.Builder(this, CHANNEL)
            .setContentTitle(getString(R.string.voice_memo_transcribing))
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (running != null) {
            builder.setContentText(getString(R.string.voice_memo_progress, running.name, running.percent))
            builder.setProgress(100, running.percent, false)
        } else {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    override fun onDestroy() {
        scope.coroutineContext[Job]?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "voice_memo"
        private const val NOTIFICATION_ID = 9715

        /**
         * A refused start is swallowed: starting a foreground service from a binder call is a background
         * start and may be refused on API 31+. The transcription runs all the same; only its notification
         * is missing.
         */
        fun start(context: Context) {
            runCatching {
                context.startForegroundService(Intent(context, VoiceTranscribeService::class.java))
            }
        }
    }
}

package com.example.callrecorder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Manual, tap-to-record call recording.
 *
 * Flow:
 *  1. Call starts -> a plain notification appears with a "Start Recording" button.
 *     Nothing is recorded yet.
 *  2. You tap it -> recording begins, and the notification switches to a
 *     foreground-service notification with a "Stop Recording" button (required
 *     by Android whenever an app uses the mic in the background — cannot be
 *     hidden, kept quiet/low-priority instead).
 *  3. You tap "Stop Recording" (or the call ends) -> recording stops and saves.
 *
 * If you never tap "Start Recording", nothing is recorded.
 */
class CallRecordingService : Service() {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var isRecording = false

    companion object {
        const val ACTION_CALL_ACTIVE = "com.example.callrecorder.action.CALL_ACTIVE"
        const val ACTION_CALL_ENDED = "com.example.callrecorder.action.CALL_ENDED"
        const val ACTION_START = "com.example.callrecorder.action.START"
        const val ACTION_STOP = "com.example.callrecorder.action.STOP"

        private const val CHANNEL_ID = "call_recording_channel"
        private const val NOTIFICATION_ID = 1001
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CALL_ACTIVE -> showPromptNotification()
            ACTION_START -> startRecording()
            ACTION_STOP -> stopRecording(callEnded = false)
            ACTION_CALL_ENDED -> stopRecording(callEnded = true)
        }
        return START_NOT_STICKY
    }

    /** Call just started: show a plain, tappable "Start Recording" notification. Not recording yet. */
    private fun showPromptNotification() {
        createNotificationChannel()
        val startIntent = Intent(this, CallRecordingService::class.java).apply { action = ACTION_START }
        val startPending = PendingIntent.getForegroundService(
            this, 0, startIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Call in progress")
            .setContentText("Tap to start recording")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_btn_speak_now, "Start Recording", startPending)
            .build()

        val manager = getSystemService(NotificationManager::class.java)
        manager?.notify(NOTIFICATION_ID, notification)
    }

    /** Begin capturing audio and switch the notification to a Stop button. */
    private fun startRecording() {
        if (isRecording) return // already recording — avoid double-starting
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildRecordingNotification())

        val dir = File(getExternalFilesDir(Environment.DIRECTORY_MUSIC), "CallRecordings")
        if (!dir.exists()) dir.mkdirs()

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        outputFile = File(dir, "call_$timestamp.m4a")

        recorder = MediaRecorder().apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(128000)
            setAudioSamplingRate(44100)
            setOutputFile(outputFile?.absolutePath)
            try {
                prepare()
                start()
                isRecording = true
            } catch (e: Exception) {
                e.printStackTrace()
                stopSelf()
            }
        }
    }

    /** User tapped "Stop Recording", or the call ended while recording was active. */
    private fun stopRecording(callEnded: Boolean) {
        if (isRecording) {
            var stopFailed = false
            try {
                recorder?.stop()
            } catch (e: Exception) {
                // MediaRecorder throws this when stopped almost immediately
                // after starting (too little audio data was captured yet) —
                // the resulting file is broken and unplayable either way.
                e.printStackTrace()
                stopFailed = true
            }
            try {
                recorder?.reset()
                recorder?.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
            recorder = null
            isRecording = false

            if (stopFailed) {
                // Delete the broken file instead of leaving an unplayable
                // ghost recording in the list.
                outputFile?.delete()
            }
        }

        stopForeground(STOP_FOREGROUND_REMOVE)

        if (callEnded) {
            // Call is over entirely — clear the notification.
            val manager = getSystemService(NotificationManager::class.java)
            manager?.cancel(NOTIFICATION_ID)
            stopSelf()
        } else {
            // Call is still ongoing but recording was manually stopped —
            // show the "Start Recording" prompt again in case they want to resume.
            showPromptNotification()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Call Recording",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Lets you start/stop recording during a call"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildRecordingNotification(): android.app.Notification {
        val stopIntent = Intent(this, CallRecordingService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this, 0, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Recording call")
            .setContentText("Tap to stop")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_btn_speak_now, "Stop Recording", stopPending)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

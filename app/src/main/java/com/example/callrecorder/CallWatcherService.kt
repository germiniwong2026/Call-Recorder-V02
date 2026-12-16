package com.example.callrecorder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat

/**
 * A small, always-on foreground service whose only job is watching for call
 * state changes.
 *
 * WHY THIS EXISTS: since Android 8, the OS blocks apps from detecting calls
 * using a manifest-declared broadcast receiver (the simpler approach this
 * project originally used) — that broadcast is restricted regardless of
 * device brand. Listening at runtime from a live service, as done here, is
 * the method the OS still permits.
 *
 * This means the app needs a second, always-present notification (separate
 * from the "Start/Stop Recording" one) just so Android allows this service
 * to keep running. It's set to minimum priority so it's as unobtrusive as
 * possible, but like the recording notification, it cannot be hidden
 * entirely — that's intentional on Android's part.
 */
class CallWatcherService : Service() {

    private var telephonyManager: TelephonyManager? = null
    private var phoneStateListener: PhoneStateListener? = null

    companion object {
        private const val CHANNEL_ID = "call_watcher_channel"
        private const val NOTIFICATION_ID = 2001
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        startListening()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Ask Android to restart this service if it gets killed.
        return START_STICKY
    }

    private fun startListening() {
        telephonyManager = getSystemService(TELEPHONY_SERVICE) as TelephonyManager

        phoneStateListener = object : PhoneStateListener() {
            override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                when (state) {
                    TelephonyManager.CALL_STATE_OFFHOOK -> {
                        // Auto-start recording immediately — no tap needed.
                        // The Start/Stop notification still appears (Android
                        // requires this, it can't be hidden), but recording
                        // itself begins right away.
                        val serviceIntent = Intent(this@CallWatcherService, CallRecordingService::class.java)
                        serviceIntent.action = CallRecordingService.ACTION_START
                        startService(serviceIntent)
                    }
                    TelephonyManager.CALL_STATE_IDLE -> {
                        val serviceIntent = Intent(this@CallWatcherService, CallRecordingService::class.java)
                        serviceIntent.action = CallRecordingService.ACTION_CALL_ENDED
                        startService(serviceIntent)
                    }
                }
            }
        }

        @Suppress("DEPRECATION")
        telephonyManager?.listen(phoneStateListener, PhoneStateListener.LISTEN_CALL_STATE)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Call Recorder Active",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Keeps the app watching for incoming/outgoing calls"
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): android.app.Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Call Recorder is active")
            .setContentText("Watching for calls")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        @Suppress("DEPRECATION")
        telephonyManager?.listen(phoneStateListener, PhoneStateListener.LISTEN_NONE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

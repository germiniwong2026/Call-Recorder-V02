package com.example.callrecorder

import android.app.Notification
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Detects WhatsApp calls by watching for WhatsApp's own ongoing-call
 * notification — there is no official Android API for this, since WhatsApp
 * calls are just internet audio, invisible to TelephonyManager.
 *
 * WhatsApp (and WhatsApp Business) post a notification with
 * category == CATEGORY_CALL while a call is ringing or active. This service
 * starts recording when that notification appears and stops when it's
 * removed (call ended/declined).
 *
 * LIMITATIONS, please read:
 *  - This is a heuristic based on WhatsApp's current notification behavior,
 *    not a stable, documented API. If WhatsApp changes this in a future
 *    update, detection may silently stop working until this code is updated.
 *  - It may start recording a couple of seconds before the call is actually
 *    answered (while it's still ringing), since the notification appears
 *    for both ringing and active calls.
 *  - This only controls WHEN recording starts/stops. The actual audio is
 *    still captured from your phone's microphone (see CallRecordingService),
 *    same as a regular call — not a direct tap into WhatsApp's audio stream.
 *
 * REQUIRES "Notification access" to be turned on manually in Settings —
 * Android does not allow this permission to be requested via a normal popup,
 * because it lets an app see the content of all your notifications. Only
 * grant this if you understand and accept that.
 */
class WhatsAppCallListenerService : NotificationListenerService() {

    private val whatsAppPackages = setOf("com.whatsapp", "com.whatsapp.w4b")

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in whatsAppPackages) return
        if (!isCallNotification(sbn.notification)) return

        val intent = Intent(this, CallRecordingService::class.java)
        intent.action = CallRecordingService.ACTION_START
        startService(intent)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName !in whatsAppPackages) return
        if (!isCallNotification(sbn.notification)) return

        val intent = Intent(this, CallRecordingService::class.java)
        intent.action = CallRecordingService.ACTION_CALL_ENDED
        startService(intent)
    }

    private fun isCallNotification(notification: Notification): Boolean {
        return notification.category == Notification.CATEGORY_CALL
    }
}

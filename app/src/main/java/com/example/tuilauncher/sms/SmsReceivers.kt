package com.example.tuilauncher.sms

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.IBinder
import android.provider.Telephony
import com.example.tuilauncher.MainActivity
import com.example.tuilauncher.data.SmsLiveEvents
import com.example.tuilauncher.data.SmsRepository

private object SmsNotifier {
    private const val CHANNEL_ID = "sms_incoming"

    fun showIncomingNotification(
        context: Context,
        address: String,
        body: String,
        threadId: Long
    ) {
        val repo = SmsRepository(context)
        if (!repo.hasNotificationPermission()) return
            if (threadId > 0L && repo.isThreadMuted(threadId)) return

                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "СМС",
                    NotificationManager.IMPORTANCE_HIGH
                )
                nm.createNotificationChannel(channel)

                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("open_sms", true)
                    if (threadId > 0L) putExtra("sms_thread_id", threadId)
                }
                val reqCode = if (threadId > 0L) (threadId.toInt() and 0x7FFFFFFF) else (address.hashCode() and 0x7FFFFFFF)
                val pi = PendingIntent.getActivity(
                    context,
                    reqCode,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val notif = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.sym_action_chat)
                .setContentTitle(address)
                .setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()

                nm.notify(reqCode, notif)
    }

    fun resolveThreadId(context: Context, insertedUri: Uri?, address: String): Long {
        if (insertedUri != null) {
            val fromUri = runCatching {
                context.contentResolver.query(
                    insertedUri,
                    arrayOf(Telephony.Sms.THREAD_ID),
                                              null,
                                              null,
                                              null
                )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
            }.getOrNull()
            if (fromUri != null && fromUri > 0L) return fromUri
        }
        return SmsRepository(context).findThreadIdForAddress(address) ?: -1L
    }
}

class SmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_DELIVER_ACTION) return
            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
            val grouped = linkedMapOf<String, StringBuilder>()
            var timestamp = System.currentTimeMillis()
            messages.forEach { sms ->
                val addr = sms.displayOriginatingAddress ?: "Неизвестный"
                timestamp = sms.timestampMillis
                grouped.getOrPut(addr) { StringBuilder() }.append(sms.displayMessageBody ?: "")
            }
            grouped.forEach { (addr, body) ->
                val text = body.toString()
                val values = ContentValues().apply {
                    put(Telephony.Sms.ADDRESS, addr)
                    put(Telephony.Sms.BODY, text)
                    put(Telephony.Sms.DATE, timestamp)
                    put(Telephony.Sms.READ, 0)
                }
                val uri = runCatching {
                    context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
                }.getOrNull()
                val tid = SmsNotifier.resolveThreadId(context, uri, addr)
                SmsNotifier.showIncomingNotification(context, addr, text, tid)
            }
            SmsLiveEvents.tick += 1
    }
}

class SmsReceivedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
            if (SmsRepository(context).isDefaultSmsApp()) return
                val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
                val grouped = linkedMapOf<String, StringBuilder>()
                messages.forEach { sms ->
                    val addr = sms.displayOriginatingAddress ?: "Неизвестный"
                    grouped.getOrPut(addr) { StringBuilder() }.append(sms.displayMessageBody ?: "")
                }
                grouped.forEach { (addr, body) ->
                    val tid = SmsNotifier.resolveThreadId(context, null, addr)
                    SmsNotifier.showIncomingNotification(context, addr, body.toString(), tid)
                }
                SmsLiveEvents.tick += 1
    }
}

class MmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Unit
}

class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}

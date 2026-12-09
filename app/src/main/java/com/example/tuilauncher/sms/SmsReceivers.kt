package com.example.tuilauncher.sms

import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.provider.Telephony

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
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, addr)
                put(Telephony.Sms.BODY, body.toString())
                put(Telephony.Sms.DATE, timestamp)
                put(Telephony.Sms.READ, 0)
            }
            runCatching {
                context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
            }
        }
    }
}

class MmsDeliverReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Unit
}

class HeadlessSmsSendService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}

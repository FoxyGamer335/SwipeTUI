package com.example.tuilauncher.data

import android.Manifest
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

object SmsLiveEvents {
    var tick by mutableIntStateOf(0)
}

@Immutable
data class SmsMessageItem(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val dateMillis: Long,
    val isIncoming: Boolean
)

@Immutable
data class SmsThread(
    val threadId: Long,
    val address: String,
    val messages: List<SmsMessageItem>,
    val unreadCount: Int = 0,
    val isMuted: Boolean = false
)

class SmsRepository(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences("tui_sms_prefs", Context.MODE_PRIVATE)
    }

    fun hasSmsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isDefaultSmsApp(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            rm?.isRoleHeld(RoleManager.ROLE_SMS) == true
        } else {
            Telephony.Sms.getDefaultSmsPackage(context) == context.packageName
        }
    }

    fun getMutedThreadIds(): Set<Long> {
        return prefs.getStringSet("muted_threads", emptySet())
        .orEmpty()
        .mapNotNull { it.toLongOrNull() }
        .toSet()
    }

    fun isThreadMuted(threadId: Long): Boolean {
        if (threadId <= 0L) return false
            return threadId.toString() in prefs.getStringSet("muted_threads", emptySet()).orEmpty()
    }

    fun toggleThreadMuted(threadId: Long): Boolean {
        val current = prefs.getStringSet("muted_threads", emptySet()).orEmpty().toMutableSet()
        val key = threadId.toString()
        val nowMuted = if (key in current) {
            current.remove(key)
            false
        } else {
            current.add(key)
            true
        }
        prefs.edit().putStringSet("muted_threads", current).apply()
        return nowMuted
    }

    fun markThreadAsRead(threadId: Long) {
        if (threadId <= 0L) return
            runCatching {
                val nm = context.getSystemService(NotificationManager::class.java)
                nm?.cancel(threadId.toInt() and 0x7FFFFFFF)
            }
            if (!isDefaultSmsApp()) return
                runCatching {
                    val values = ContentValues().apply {
                        put(Telephony.Sms.READ, 1)
                    }
                    context.contentResolver.update(
                        Telephony.Sms.CONTENT_URI,
                        values,
                        "${Telephony.Sms.THREAD_ID} = ? AND ${Telephony.Sms.READ} = 0",
                        arrayOf(threadId.toString())
                    )
                }
    }

    fun findThreadIdForAddress(address: String): Long? {
        if (address.isBlank()) return null
            if (hasSmsPermission()) {
                val found = runCatching {
                    context.contentResolver.query(
                        Telephony.Sms.CONTENT_URI,
                        arrayOf(Telephony.Sms.THREAD_ID),
                                                  "${Telephony.Sms.ADDRESS} = ?",
                                                  arrayOf(address),
                                                  "${Telephony.Sms.DATE} DESC"
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getLong(0) else null
                    }
                }.getOrNull()
                if (found != null && found > 0L) return found
            }
            return runCatching {
                Telephony.Threads.getOrCreateThreadId(context, address)
            }.getOrNull()?.takeIf { it > 0L }
    }

    fun deleteThread(threadId: Long): Int {
        return runCatching {
            context.contentResolver.delete(
                Telephony.Sms.CONTENT_URI,
                "${Telephony.Sms.THREAD_ID} = ?",
                arrayOf(threadId.toString())
            )
        }.getOrDefault(0)
    }

    fun sendSms(address: String, text: String): Boolean {
        val clean = text.trim()
        if (clean.isEmpty() || address.isBlank()) return false
            return runCatching {
                val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
                val parts = manager.divideMessage(clean)
                if (parts.size > 1) {
                    manager.sendMultipartTextMessage(address, null, parts, null, null)
                } else {
                    manager.sendTextMessage(address, null, clean, null, null)
                }
                val values = ContentValues().apply {
                    put(Telephony.Sms.ADDRESS, address)
                    put(Telephony.Sms.BODY, clean)
                    put(Telephony.Sms.DATE, System.currentTimeMillis())
                    put(Telephony.Sms.READ, 1)
                }
                context.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, values)
                true
            }.getOrDefault(false)
    }

    fun loadThreads(): List<SmsThread> {
        if (!hasSmsPermission()) return emptyList()
            val grouped = linkedMapOf<Long, MutableList<SmsMessageItem>>()
            val threadAddress = mutableMapOf<Long, String>()
            val unreadCounts = mutableMapOf<Long, Int>()
            val mutedSet = getMutedThreadIds()
            val projection = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.THREAD_ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.TYPE,
                Telephony.Sms.READ
            )
            runCatching {
                context.contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${Telephony.Sms.DATE} DESC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
                    val threadIdx = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
                    val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
                    val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
                    val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
                    val typeIdx = cursor.getColumnIndex(Telephony.Sms.TYPE)
                    val readIdx = cursor.getColumnIndex(Telephony.Sms.READ)
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idIdx)
                        val threadId = cursor.getLong(threadIdx)
                        val addr = cursor.getString(addrIdx)?.takeIf { it.isNotBlank() }
                        if (addr != null && threadId !in threadAddress) {
                            threadAddress[threadId] = addr
                        }
                        val body = cursor.getString(bodyIdx) ?: ""
                        val date = cursor.getLong(dateIdx)
                        val type = cursor.getInt(typeIdx)
                        val isRead = if (readIdx >= 0) cursor.getInt(readIdx) != 0 else true
                        val isIncoming = type == Telephony.Sms.MESSAGE_TYPE_INBOX
                        if (isIncoming && !isRead) {
                            unreadCounts[threadId] = (unreadCounts[threadId] ?: 0) + 1
                        }
                        grouped.getOrPut(threadId) { mutableListOf() }.add(
                            SmsMessageItem(id, threadId, addr ?: "Неизвестный", body, date, isIncoming)
                        )
                    }
                }
            }
            return grouped.map { (tid, msgs) ->
                SmsThread(
                    threadId = tid,
                    address = threadAddress[tid] ?: "Чат #$tid",
                    messages = msgs.reversed(),
                          unreadCount = unreadCounts[tid] ?: 0,
                          isMuted = tid in mutedSet
                )
            }
    }
}

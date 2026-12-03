package com.example.callershieldapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import androidx.core.content.ContextCompat

/**
 * Кэш последнего входящего номера + чтение из журнала звонков.
 * Нужен, потому что EXTRA_INCOMING_NUMBER часто пустой в первом RINGING
 * или без роли Call Screening / READ_CALL_LOG.
 */
object IncomingNumberStore {

    private const val PREFS = "incoming_number_store"
    private const val KEY_LAST_NUMBER = "last_number"
    private const val KEY_LAST_AT = "last_at_ms"
    private const val FRESH_MS = 5 * 60 * 1000L

    fun save(context: Context, number: String) {
        val normalized = number.filter { it.isDigit() || it == '+' }
        if (normalized.none { it.isDigit() }) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAST_NUMBER, normalized)
            .putLong(KEY_LAST_AT, System.currentTimeMillis())
            .apply()
    }

    fun getRecent(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val number = prefs.getString(KEY_LAST_NUMBER, null) ?: return null
        val at = prefs.getLong(KEY_LAST_AT, 0L)
        if (System.currentTimeMillis() - at > FRESH_MS) return null
        return number.takeIf { it.any { ch -> ch.isDigit() } }
    }

    /**
     * Возвращает лучший доступный номер: явный → кэш → журнал звонков.
     */
    fun resolve(context: Context, explicit: String?): String? {
        explicit?.let { raw ->
            val digits = raw.filter { it.isDigit() }
            if (digits.isNotEmpty() && !isUnknownLabel(context, raw)) {
                save(context, raw)
                return raw.filter { it.isDigit() || it == '+' }
            }
        }
        getRecent(context)?.let { return it }
        return latestFromCallLog(context)
    }

    fun isUnknownLabel(context: Context, value: String): Boolean {
        val unknown = context.getString(R.string.unknown_number)
        return value.equals(unknown, ignoreCase = true) || value.none { it.isDigit() }
    }

    private fun latestFromCallLog(context: Context): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE),
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val numberIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
                if (numberIdx < 0) return null
                val now = System.currentTimeMillis()
                while (cursor.moveToNext()) {
                    val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else -1
                    val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    if (now - date > FRESH_MS) break
                    if (type != CallLog.Calls.INCOMING_TYPE &&
                        type != CallLog.Calls.MISSED_TYPE &&
                        type != CallLog.Calls.REJECTED_TYPE &&
                        type != CallLog.Calls.BLOCKED_TYPE
                    ) {
                        continue
                    }
                    val number = cursor.getString(numberIdx) ?: continue
                    if (number.any { it.isDigit() }) {
                        save(context, number)
                        return number
                    }
                }
                null
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }
}

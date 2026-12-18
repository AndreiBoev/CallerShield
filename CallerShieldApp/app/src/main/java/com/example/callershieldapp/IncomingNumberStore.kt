package com.example.callershieldapp

import android.content.Context

/**
 * Кэш последнего входящего номера.
 * Номер приходит из CallScreeningService; здесь он только запоминается на несколько минут,
 * чтобы кнопка «Проверить» и повторный RINGING не потеряли его.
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
     * Возвращает явный номер или свежий кэш.
     */
    fun resolve(context: Context, explicit: String?): String? {
        explicit?.let { raw ->
            val digits = raw.filter { it.isDigit() }
            if (digits.isNotEmpty() && !isUnknownLabel(context, raw)) {
                save(context, raw)
                return raw.filter { it.isDigit() || it == '+' }
            }
        }
        return getRecent(context)
    }

    fun isUnknownLabel(context: Context, value: String): Boolean {
        val unknown = context.getString(R.string.unknown_number)
        return value.equals(unknown, ignoreCase = true) || value.none { it.isDigit() }
    }
}

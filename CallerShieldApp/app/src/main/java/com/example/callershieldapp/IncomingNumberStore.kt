package com.example.callershieldapp

import android.content.Context

/**
 * Кэш последнего входящего номера на несколько минут.
 * Номер приходит из CallScreeningService; повторный RINGING без номера его не затирает.
 */
object IncomingNumberStore {

    private const val PREFS = "incoming_number_store"
    private const val KEY_LAST_NUMBER = "last_number"
    private const val KEY_LAST_AT = "last_at_ms"
    private const val FRESH_MS = 5 * 60 * 1000L

    fun save(context: Context, number: String) {
        val normalized = PhoneNumbers.normalize(number)
        if (normalized.isEmpty()) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAST_NUMBER, normalized)
            .putLong(KEY_LAST_AT, System.currentTimeMillis())
            .apply()
    }

    /**
     * Явный номер, если в нём есть цифры. Иначе свежий кэш.
     */
    fun resolve(context: Context, explicit: String?): String? {
        val normalized = PhoneNumbers.normalize(explicit.orEmpty())
        if (normalized.isNotEmpty()) {
            save(context, normalized)
            return normalized
        }
        return recent(context)
    }

    private fun recent(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val number = prefs.getString(KEY_LAST_NUMBER, null) ?: return null
        val at = prefs.getLong(KEY_LAST_AT, 0L)
        if (System.currentTimeMillis() - at > FRESH_MS) return null
        return number.takeIf { PhoneNumbers.normalize(it).isNotEmpty() }
    }
}

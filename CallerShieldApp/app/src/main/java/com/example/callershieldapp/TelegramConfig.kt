package com.example.callershieldapp

import android.content.Context
import android.content.SharedPreferences

private const val PREFS_NAME = "telegram_bot_prefs"
private const val KEY_USER_API_ID = "user_api_id"
private const val KEY_USER_API_HASH = "user_api_hash"
private const val KEY_USER_PHONE = "user_phone"
private const val KEY_USER_BOT = "user_bot_username"

/**
 * Ключи приложения и username бота. Хранятся только на устройстве.
 */
object TelegramConfig {

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getUserApiId(context: Context): Int =
        prefs(context).getString(KEY_USER_API_ID, "")?.trim()?.toIntOrNull() ?: 0

    fun getUserApiHash(context: Context): String =
        prefs(context).getString(KEY_USER_API_HASH, "")?.trim().orEmpty()

    fun getUserPhone(context: Context): String =
        prefs(context).getString(KEY_USER_PHONE, "")?.trim().orEmpty()

    fun getUserBotUsername(context: Context): String =
        prefs(context).getString(KEY_USER_BOT, "")?.trim().orEmpty().removePrefix("@")

    fun hasUserSessionConfigured(context: Context): Boolean =
        getUserApiId(context) > 0 && getUserApiHash(context).isNotBlank()

    fun saveUserSession(
        context: Context,
        apiId: String,
        apiHash: String,
        phone: String,
        botUsername: String
    ) {
        prefs(context).edit()
            .putString(KEY_USER_API_ID, apiId.trim())
            .putString(KEY_USER_API_HASH, apiHash.trim())
            .putString(KEY_USER_PHONE, phone.trim())
            .putString(KEY_USER_BOT, botUsername.trim().removePrefix("@"))
            .apply()
    }
}

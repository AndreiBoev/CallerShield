package com.example.callershieldapp

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArraySet

private const val PREFS_NAME = "telegram_bot_prefs"
private const val KEY_BOT_TOKEN = "bot_token"
private const val KEY_CHAT_ID = "chat_id"
private const val KEY_BOT_USERNAME = "bot_username"
private const val KEY_USER_API_ID = "user_api_id"
private const val KEY_USER_API_HASH = "user_api_hash"
private const val KEY_USER_PHONE = "user_phone"
private const val KEY_USER_BOT = "user_bot_username"
private const val KEY_AUTO_LOOKUP_ON_CALL = "auto_lookup_on_call"
private const val KEY_OVERLAY_ENABLED = "overlay_enabled"
private const val KEY_LAST_RESULT = "last_bot_result"
private const val KEY_REQUEST_HISTORY = "request_history"
private const val MAX_HISTORY_SIZE = 100

/**
 * Настройки Telegram-бота. Хранятся в SharedPreferences.
 * Токен — от OSINT-бота ([@InformationSherlock_bot](https://t.me/InformationSherlock_bot)).
 * Chat ID — от [@userinfobot](https://t.me/userinfobot) (для справки; проверка открывает чат с ботом).
 */
object TelegramConfig {

    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun addChangeListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeChangeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyChanged() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listeners.forEach { it() }
        } else {
            mainHandler.post { listeners.forEach { it() } }
        }
    }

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
        notifyChanged()
    }

    fun isAutoLookupOnCallEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_LOOKUP_ON_CALL, true)

    fun setAutoLookupOnCallEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_LOOKUP_ON_CALL, enabled).apply()
    }

    fun isOverlayEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_OVERLAY_ENABLED, true)

    fun setOverlayEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_OVERLAY_ENABLED, enabled).apply()
    }

    fun getBotToken(context: Context): String =
        prefs(context).getString(KEY_BOT_TOKEN, "") ?: ""

    fun getChatId(context: Context): String =
        prefs(context).getString(KEY_CHAT_ID, "") ?: ""

    fun getBotUsername(context: Context): String =
        prefs(context).getString(KEY_BOT_USERNAME, "") ?: ""

    fun saveBotUsername(context: Context, username: String) {
        prefs(context).edit()
            .putString(KEY_BOT_USERNAME, username.trim().removePrefix("@"))
            .apply()
    }

    fun save(context: Context, botToken: String, chatId: String) {
        val trimmedToken = botToken.trim()
        val previousToken = getBotToken(context)
        val editor = prefs(context).edit()
            .putString(KEY_BOT_TOKEN, trimmedToken)
            .putString(KEY_CHAT_ID, chatId.trim())
        // Смена токена — сбрасываем кэш username, чтобы заново вызвать getMe
        if (trimmedToken != previousToken) {
            editor.remove(KEY_BOT_USERNAME)
        }
        editor.apply()
    }

    fun getLastResult(context: Context): String =
        prefs(context).getString(KEY_LAST_RESULT, "") ?: ""

    fun saveLastResult(context: Context, result: String) {
        prefs(context).edit().putString(KEY_LAST_RESULT, result).apply()
        notifyChanged()
    }

    data class RequestEntry(
        val link: String,
        val response: String,
        val phone: String = "",
        val timestampMs: Long = 0L
    )

    fun addToHistory(
        context: Context,
        link: String,
        response: String,
        phone: String = ""
    ) {
        val list = getHistory(context).toMutableList()
        list.add(
            0,
            RequestEntry(
                link = link,
                response = response,
                phone = phone,
                timestampMs = System.currentTimeMillis()
            )
        )
        if (list.size > MAX_HISTORY_SIZE) list.removeAt(list.size - 1)
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("link", it.link)
                    .put("response", it.response)
                    .put("phone", it.phone)
                    .put("ts", it.timestampMs)
            )
        }
        prefs(context).edit().putString(KEY_REQUEST_HISTORY, arr.toString()).apply()
        notifyChanged()
    }

    fun clearHistory(context: Context) {
        prefs(context).edit()
            .remove(KEY_REQUEST_HISTORY)
            .remove(KEY_LAST_RESULT)
            .apply()
        notifyChanged()
    }

    fun getHistory(context: Context): List<RequestEntry> {
        val raw = prefs(context).getString(KEY_REQUEST_HISTORY, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                RequestEntry(
                    link = obj.optString("link", ""),
                    response = obj.optString("response", ""),
                    phone = obj.optString("phone", ""),
                    timestampMs = obj.optLong("ts", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

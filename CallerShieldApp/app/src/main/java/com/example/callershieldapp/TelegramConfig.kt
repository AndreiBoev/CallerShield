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
private const val KEY_OSINT_BOT_USERNAME = "osint_bot_username"
private const val KEY_OSINT_BOT_TITLE = "osint_bot_title"
private const val KEY_AUTO_REPLY_NOTIFICATION = "auto_reply_notification"
private const val KEY_PENDING_PHONE = "pending_phone"
private const val KEY_PENDING_AT_MS = "pending_at_ms"
private const val PENDING_WINDOW_MS = 3 * 60 * 1000L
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

    fun getOsintBotUsername(context: Context): String =
        prefs(context).getString(KEY_OSINT_BOT_USERNAME, "") ?: ""

    fun getOsintBotTitle(context: Context): String =
        prefs(context).getString(KEY_OSINT_BOT_TITLE, "") ?: ""

    fun isAutoReplyEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_REPLY_NOTIFICATION, true)

    fun saveOsintBot(
        context: Context,
        username: String,
        titleFilter: String,
        autoReply: Boolean = true
    ) {
        val normalizedUser = TelegramNotificationParser.normalizeBotUsername(username)
        prefs(context).edit()
            .putString(KEY_OSINT_BOT_USERNAME, normalizedUser)
            .putString(KEY_OSINT_BOT_TITLE, titleFilter.trim())
            .putBoolean(KEY_AUTO_REPLY_NOTIFICATION, autoReply)
            .apply()
    }

    fun hasOsintBotConfigured(context: Context): Boolean =
        getOsintBotUsername(context).isNotBlank() || getOsintBotTitle(context).isNotBlank()

    fun setPendingCheck(context: Context, phoneNumber: String) {
        prefs(context).edit()
            .putString(KEY_PENDING_PHONE, phoneNumber.trim())
            .putLong(KEY_PENDING_AT_MS, System.currentTimeMillis())
            .apply()
    }

    fun getPendingCheck(context: Context): String? {
        val p = prefs(context)
        val phone = p.getString(KEY_PENDING_PHONE, null)?.takeIf { it.isNotBlank() } ?: return null
        val at = p.getLong(KEY_PENDING_AT_MS, 0L)
        if (System.currentTimeMillis() - at > PENDING_WINDOW_MS) return null
        return phone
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

    data class RequestEntry(val link: String, val response: String)

    fun addToHistory(context: Context, link: String, response: String) {
        val list = getHistory(context).toMutableList()
        list.add(0, RequestEntry(link, response))
        if (list.size > MAX_HISTORY_SIZE) list.removeAt(list.size - 1)
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("link", it.link).put("response", it.response)) }
        prefs(context).edit().putString(KEY_REQUEST_HISTORY, arr.toString()).apply()
        notifyChanged()
    }

    fun getHistory(context: Context): List<RequestEntry> {
        val raw = prefs(context).getString(KEY_REQUEST_HISTORY, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                RequestEntry(obj.optString("link", ""), obj.optString("response", ""))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

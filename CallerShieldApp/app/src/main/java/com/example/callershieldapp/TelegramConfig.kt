package com.example.callershieldapp

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

private const val PREFS_NAME = "telegram_bot_prefs"
private const val KEY_BOT_TOKEN = "bot_token"
private const val KEY_CHAT_ID = "chat_id"
private const val KEY_LAST_RESULT = "last_bot_result"
private const val KEY_REQUEST_HISTORY = "request_history"
private const val MAX_HISTORY_SIZE = 100

/**
 * Настройки Telegram-бота. Хранятся в SharedPreferences.
 * Токен — от [@BotFather](https://t.me/BotFather), Chat ID — от [@userinfobot](https://t.me/userinfobot) или из getUpdates бота.
 */
object TelegramConfig {

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getBotToken(context: Context): String =
        prefs(context).getString(KEY_BOT_TOKEN, "") ?: ""

    fun getChatId(context: Context): String =
        prefs(context).getString(KEY_CHAT_ID, "") ?: ""

    fun save(context: Context, botToken: String, chatId: String) {
        prefs(context).edit()
            .putString(KEY_BOT_TOKEN, botToken.trim())
            .putString(KEY_CHAT_ID, chatId.trim())
            .apply()
    }

    fun getLastResult(context: Context): String =
        prefs(context).getString(KEY_LAST_RESULT, "") ?: ""

    fun saveLastResult(context: Context, result: String) {
        prefs(context).edit().putString(KEY_LAST_RESULT, result).apply()
    }

    data class RequestEntry(val link: String, val response: String)

    fun addToHistory(context: Context, link: String, response: String) {
        val list = getHistory(context).toMutableList()
        list.add(0, RequestEntry(link, response))
        if (list.size > MAX_HISTORY_SIZE) list.removeAt(list.size - 1)
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("link", it.link).put("response", it.response)) }
        prefs(context).edit().putString(KEY_REQUEST_HISTORY, arr.toString()).apply()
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

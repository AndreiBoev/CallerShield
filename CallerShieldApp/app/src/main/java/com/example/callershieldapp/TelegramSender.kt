package com.example.callershieldapp

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

private const val TAG = "TelegramSender"
private const val TELEGRAM_API = "https://api.telegram.org"

object TelegramSender {

    private val executor = Executors.newSingleThreadExecutor()

    /**
     * Отправляет входящий номер в Telegram-чат бота.
     */
    fun sendIncomingNumber(context: Context, phoneNumber: String) {
        val token = TelegramConfig.getBotToken(context)
        val chatId = TelegramConfig.getChatId(context)
        if (token.isBlank() || chatId.isBlank()) {
            Log.w(TAG, "Укажите токен бота и Chat ID в настройках приложения")
            return
        }
        val normalizedNumber = normalizePhoneNumber(phoneNumber)
        if (normalizedNumber.none { it.isDigit() }) {
            val msg = context.getString(R.string.unknown_number_skip_message)
            TelegramConfig.saveLastResult(context, msg)
            return
        }
        executor.execute {
            sendMessage(context.applicationContext, token, chatId, normalizedNumber)
        }
    }

    /** Убирает из номера +, скобки, пробелы и дефисы — остаются только цифры. */
    private fun normalizePhoneNumber(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        return if (digits.isNotEmpty()) digits else phone
    }

    private fun sendMessage(context: Context, token: String, chatId: String, text: String) {
        var connection: HttpURLConnection? = null
        val encodedText = URLEncoder.encode(text, StandardCharsets.UTF_8.name())
        val urlString = "$TELEGRAM_API/bot$token/sendMessage?chat_id=$chatId&text=$encodedText"
        val linkForHistory = urlString.replace(token, "***")
        try {
            val url = URL(urlString)
            connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseBody = stream?.let { InputStreamReader(it, StandardCharsets.UTF_8).readText() } ?: ""
            val resultMessage = parseApiResponse(code, responseBody)
            TelegramConfig.saveLastResult(context, resultMessage)
            TelegramConfig.addToHistory(context, linkForHistory, resultMessage)
        } catch (e: Exception) {
            val errMsg = "Ошибка: ${e.message ?: "нет связи"}"
            Log.e(TAG, "Ошибка отправки в Telegram", e)
            TelegramConfig.saveLastResult(context, errMsg)
            TelegramConfig.addToHistory(context, linkForHistory, errMsg)
        } finally {
            connection?.disconnect()
        }
    }

    private fun parseApiResponse(code: Int, body: String): String {
        return try {
            if (code != 200) return "Ошибка HTTP: $code"
            val json = JSONObject(body)
            if (json.optBoolean("ok", false)) "Отправлено" else json.optString("description", body)
        } catch (_: Exception) {
            if (body.isNotBlank()) body else "Ответ пуст"
        }
    }
}

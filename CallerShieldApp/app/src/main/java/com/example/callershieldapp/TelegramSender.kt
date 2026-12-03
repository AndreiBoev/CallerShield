package com.example.callershieldapp

import android.content.Context
import android.os.Handler
import android.os.Looper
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

/**
 * По номеру собирает OSINT-отчёт и отправляет его в Telegram-чат (Bot API).
 * Telegram может быть на другом устройстве — нужен токен бота и Chat ID.
 */
object TelegramSender {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun sendIncomingNumber(
        context: Context,
        phoneNumber: String,
        onDone: ((String) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        val token = TelegramConfig.getBotToken(appContext)
        val chatId = TelegramConfig.getChatId(appContext)
        if (token.isBlank() || chatId.isBlank()) {
            val msg = appContext.getString(R.string.bot_credentials_missing_message)
            Log.w(TAG, msg)
            TelegramConfig.saveLastResult(appContext, msg)
            complete(msg, onDone)
            return
        }
        val normalizedNumber = normalizePhoneNumber(phoneNumber)
        if (normalizedNumber.none { it.isDigit() }) {
            val msg = appContext.getString(R.string.unknown_number_skip_message)
            Log.w(TAG, "Skip: no digits in '$phoneNumber'")
            TelegramConfig.saveLastResult(appContext, msg)
            complete(msg, onDone)
            return
        }
        executor.execute {
            try {
                Log.i(TAG, "Building OSINT report for $normalizedNumber")
                val report = OsintLookup.buildReport(normalizedNumber)
                sendMessage(appContext, token, chatId, report, onDone)
            } catch (e: Exception) {
                val errMsg = "Ошибка OSINT: ${e.message ?: "нет связи"}"
                Log.e(TAG, "OSINT failed", e)
                TelegramConfig.saveLastResult(appContext, errMsg)
                TelegramConfig.addToHistory(appContext, "osint:$normalizedNumber", errMsg)
                complete(errMsg, onDone)
            }
        }
    }

    private fun complete(message: String, onDone: ((String) -> Unit)?) {
        if (onDone == null) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            onDone(message)
        } else {
            mainHandler.post { onDone(message) }
        }
    }

    private fun normalizePhoneNumber(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        return if (digits.isNotEmpty()) digits else phone
    }

    private fun sendMessage(
        context: Context,
        token: String,
        chatId: String,
        text: String,
        onDone: ((String) -> Unit)?
    ) {
        var connection: HttpURLConnection? = null
        val encodedText = URLEncoder.encode(text, StandardCharsets.UTF_8.name())
        val urlString = "$TELEGRAM_API/bot$token/sendMessage?chat_id=$chatId&text=$encodedText"
        val linkForHistory = "osint→chat_id=$chatId"
        try {
            Log.i(TAG, "sendMessage chat_id=$chatId chars=${text.length}")
            val url = URL(urlString)
            connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val responseBody = stream?.let { InputStreamReader(it, StandardCharsets.UTF_8).readText() } ?: ""
            val resultMessage = parseApiResponse(code, responseBody)
            TelegramConfig.saveLastResult(context, resultMessage)
            TelegramConfig.addToHistory(context, linkForHistory, resultMessage)
            complete(resultMessage, onDone)
        } catch (e: Exception) {
            val errMsg = "Ошибка: ${e.message ?: "нет связи"}"
            Log.e(TAG, "Ошибка отправки в Telegram", e)
            TelegramConfig.saveLastResult(context, errMsg)
            TelegramConfig.addToHistory(context, linkForHistory, errMsg)
            complete(errMsg, onDone)
        } finally {
            connection?.disconnect()
        }
    }

    private fun parseApiResponse(code: Int, body: String): String {
        return try {
            if (code != 200) return "Ошибка HTTP: $code"
            val json = JSONObject(body)
            if (json.optBoolean("ok", false)) {
                "OSINT-отчёт отправлен в Telegram"
            } else {
                json.optString("description", body)
            }
        } catch (_: Exception) {
            if (body.isNotBlank()) body else "Ответ пуст"
        }
    }
}

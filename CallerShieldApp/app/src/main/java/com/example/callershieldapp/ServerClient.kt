package com.example.callershieldapp

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

/**
 * HTTP-клиент к веб-серверу CallerShield (Telegram Web Bridge).
 */
object ServerClient {

    private const val TAG = "ServerClient"
    private const val CHANNEL_ID_OSINT = "osint_results"
    private const val NOTIFICATION_ID_RESULT = 1002
    private const val OPEN_APP_REQUEST_CODE = 3001

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun checkHealth(
        context: Context,
        onDone: (ServerProtocol.HealthResult) -> Unit
    ) {
        val appContext = context.applicationContext
        val serverUrl = TelegramConfig.getServerUrl(appContext)
        val apiKey = TelegramConfig.getServerApiKey(appContext)
        if (serverUrl.isBlank()) {
            postMain {
                onDone(ServerProtocol.HealthResult.Unhealthy(appContext.getString(R.string.server_url_missing_message)))
            }
            return
        }

        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                val url = URL("$serverUrl/health")
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5_000
                    readTimeout = 5_000
                    if (apiKey.isNotBlank()) {
                        setRequestProperty("X-API-Key", apiKey)
                    }
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.let { InputStreamReader(it, StandardCharsets.UTF_8).readText() } ?: ""
                val result = ServerProtocol.parseHealthResponse(code, body)
                postMain { onDone(result) }
            } catch (e: Exception) {
                val msg = "Нет связи с сервером: ${e.message ?: "ошибка сети"}"
                Log.w(TAG, msg, e)
                postMain { onDone(ServerProtocol.HealthResult.Unhealthy(msg)) }
            } finally {
                connection?.disconnect()
            }
        }
    }

    fun lookupNumber(
        context: Context,
        phoneNumber: String,
        onDone: ((ServerProtocol.LookupResult) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        val normalizedPhone = ServerProtocol.normalizePhone(phoneNumber)
        if (normalizedPhone.isBlank()) {
            val msg = appContext.getString(R.string.unknown_number_skip_message)
            TelegramConfig.saveLastResult(appContext, msg)
            postMain { onDone?.invoke(ServerProtocol.LookupResult.Failure(msg)) }
            return
        }

        val serverUrl = TelegramConfig.getServerUrl(appContext)
        if (serverUrl.isBlank()) {
            val msg = appContext.getString(R.string.server_url_missing_message)
            TelegramConfig.saveLastResult(appContext, msg)
            postMain { onDone?.invoke(ServerProtocol.LookupResult.Failure(msg)) }
            return
        }

        val botUsername = TelegramConfig.getServerBotUsername(appContext)
        val apiKey = TelegramConfig.getServerApiKey(appContext)
        val payload = ServerProtocol.buildLookupRequestJson(
            phone = normalizedPhone,
            botUsername = botUsername,
            timeoutSec = 35
        )

        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                Log.i(TAG, "POST $serverUrl/api/lookup phone=$normalizedPhone bot=$botUsername")
                val url = URL("$serverUrl/api/lookup")
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 10_000
                    readTimeout = 45_000
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    if (apiKey.isNotBlank()) {
                        setRequestProperty("X-API-Key", apiKey)
                    }
                }
                OutputStreamWriter(connection.outputStream, StandardCharsets.UTF_8).use { writer ->
                    writer.write(payload)
                    writer.flush()
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.let { InputStreamReader(it, StandardCharsets.UTF_8).readText() } ?: ""

                when (val parsed = ServerProtocol.parseLookupResponse(code, body)) {
                    is ServerProtocol.LookupResult.Success -> {
                        val headerBot = parsed.bot.ifBlank { botUsername.ifBlank { "OSINT" } }
                        val resolvedPhone = parsed.phone.ifBlank { normalizedPhone }
                        val header = "Сервер (@$headerBot) · $resolvedPhone"
                        TelegramConfig.saveLastResult(appContext, parsed.report)
                        TelegramConfig.addToHistory(appContext, header, parsed.report, phone = resolvedPhone)
                        showResultNotification(appContext, headerBot, resolvedPhone, parsed.report)
                        postMain { onDone?.invoke(parsed) }
                    }
                    is ServerProtocol.LookupResult.Failure -> {
                        val header = "Сервер · $normalizedPhone"
                        TelegramConfig.saveLastResult(appContext, parsed.message)
                        TelegramConfig.addToHistory(appContext, header, parsed.message, phone = normalizedPhone)
                        postMain { onDone?.invoke(parsed) }
                    }
                }
            } catch (e: Exception) {
                val errMsg = "Ошибка связи с сервером: ${e.message ?: "нет ответа"}"
                Log.e(TAG, "Lookup failed", e)
                TelegramConfig.saveLastResult(appContext, errMsg)
                TelegramConfig.addToHistory(appContext, "Сервер · $normalizedPhone", errMsg, phone = normalizedPhone)
                postMain { onDone?.invoke(ServerProtocol.LookupResult.Failure(errMsg)) }
            } finally {
                connection?.disconnect()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun showResultNotification(
        context: Context,
        botLabel: String,
        phone: String,
        reportText: String
    ) {
        createOsintChannel(context)
        val notificationManager = NotificationManagerCompat.from(context)
        if (!notificationManager.areNotificationsEnabled()) return

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            OPEN_APP_REQUEST_CODE,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_OSINT)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.osint_result_notification_title, botLabel, phone))
            .setContentText(reportText.lineSequence().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(reportText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openPendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(NOTIFICATION_ID_RESULT, notification)
    }

    private fun createOsintChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID_OSINT,
                context.getString(R.string.notification_channel_osint_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_osint_description)
                setShowBadge(true)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun postMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}

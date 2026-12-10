package com.example.callershieldapp

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

/**
 * Координатор проверки номера через Telegram OSINT-бота без регистрации Telegram App:
 * 1) Если от бота уже есть активное уведомление с RemoteInput и включён доступ к уведомлениям,
 *    отправляет номер прямо в чат в фоне.
 * 2) Иначе копирует номер в буфер обмена и открывает чат с ботом в Telegram по Deep Link.
 */
object TelegramBotBridge {

    private const val TAG = "TelegramBotBridge"

    sealed class CheckDispatchResult {
        data class SentViaRemoteInput(val phone: String, val botLabel: String) : CheckDispatchResult()
        data class OpenedTelegramChat(val phone: String, val botUsername: String) : CheckDispatchResult()
        data class MissingConfig(val message: String) : CheckDispatchResult()
        data class UnknownNumber(val message: String) : CheckDispatchResult()
        data class Error(val message: String) : CheckDispatchResult()
    }

    fun checkNumber(context: Context, phoneNumber: String): CheckDispatchResult {
        val appContext = context.applicationContext
        val digits = phoneNumber.filter { it.isDigit() }
        if (digits.isEmpty()) {
            val msg = appContext.getString(R.string.unknown_number_skip_message)
            TelegramConfig.saveLastResult(appContext, msg)
            return CheckDispatchResult.UnknownNumber(msg)
        }

        val formattedPhone = "+$digits"
        val botUsername = TelegramConfig.getOsintBotUsername(appContext)
        val botTitle = TelegramConfig.getOsintBotTitle(appContext)
        val botLabel = botTitle.ifBlank {
            botUsername.takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty()
        }

        TelegramConfig.setPendingCheck(appContext, formattedPhone)

        if (TelegramConfig.isAutoReplyEnabled(appContext) &&
            TelegramNotificationListener.isNotificationAccessEnabled(appContext) &&
            TelegramNotificationListener.trySendViaRemoteInput(appContext, formattedPhone)
        ) {
            val statusMsg = appContext.getString(
                R.string.osint_bot_sent_via_notification_status,
                formattedPhone,
                botLabel.ifBlank { "Telegram" }
            )
            TelegramConfig.saveLastResult(appContext, statusMsg)
            TelegramConfig.addToHistory(appContext, "Запрос → $botLabel · $formattedPhone", statusMsg)
            return CheckDispatchResult.SentViaRemoteInput(formattedPhone, botLabel)
        }

        if (botUsername.isBlank()) {
            val msg = appContext.getString(R.string.osint_bot_missing_message)
            TelegramConfig.saveLastResult(appContext, msg)
            return CheckDispatchResult.MissingConfig(msg)
        }

        copyToClipboard(appContext, formattedPhone)

        val (tgDeepLink, webLink) = TelegramNotificationParser.buildBotDeepLinks(botUsername)
        val opened = startTelegramIntent(appContext, tgDeepLink) || startTelegramIntent(appContext, webLink)
        if (!opened) {
            val errMsg = appContext.getString(R.string.osint_bot_open_failed, botUsername)
            TelegramConfig.saveLastResult(appContext, errMsg)
            return CheckDispatchResult.Error(errMsg)
        }

        val statusMsg = appContext.getString(
            R.string.osint_bot_opened_chat_status,
            formattedPhone,
            botUsername
        )
        TelegramConfig.saveLastResult(appContext, statusMsg)
        return CheckDispatchResult.OpenedTelegramChat(formattedPhone, botUsername)
    }

    private fun copyToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("CallerShield phone", text))
    }

    private fun startTelegramIntent(context: Context, url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "Cannot open URL: $url", e)
            false
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open URL: $url", e)
            false
        }
    }
}

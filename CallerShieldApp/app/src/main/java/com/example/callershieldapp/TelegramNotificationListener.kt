package com.example.callershieldapp

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.concurrent.ConcurrentHashMap

/**
 * Перехватывает уведомления от настроенного Telegram OSINT-бота без регистрации
 * приложения на my.telegram.org и при наличии активного уведомления умеет
 * отправлять следующий запрос прямо через RemoteInput («Ответить»).
 */
class TelegramNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        Log.i(TAG, "NotificationListener connected")
        try {
            activeNotifications?.forEach { sbn ->
                if (!TelegramNotificationParser.isTelegramPackage(sbn.packageName)) return@forEach
                if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return@forEach
                val extracted = extractNotificationInfo(sbn.notification)
                val botUsername = TelegramConfig.getOsintBotUsername(this)
                val botTitle = TelegramConfig.getOsintBotTitle(this)
                if (TelegramNotificationParser.matchesConfiguredBot(
                        extracted.title,
                        extracted.senderName,
                        botUsername,
                        botTitle
                    )
                ) {
                    cacheReplyAction(sbn, extracted.displayBot(botUsername, botTitle))
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to scan activeNotifications", e)
        }
    }

    override fun onListenerDisconnected() {
        isConnected = false
        replyActions.clear()
        Log.i(TAG, "NotificationListener disconnected")
        super.onListenerDisconnected()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val key = sbn?.key ?: return
        replyActions.remove(key)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (!TelegramNotificationParser.isTelegramPackage(sbn.packageName)) return
        if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val botUsername = TelegramConfig.getOsintBotUsername(this)
        val botTitle = TelegramConfig.getOsintBotTitle(this)
        val extracted = extractNotificationInfo(sbn.notification)

        if (!TelegramNotificationParser.matchesConfiguredBot(
                extracted.title,
                extracted.senderName,
                botUsername,
                botTitle
            )
        ) {
            return
        }

        val displayBot = extracted.displayBot(botUsername, botTitle)
        cacheReplyAction(sbn, displayBot)

        val messageText = extracted.messageText?.trim()
        if (!TelegramNotificationParser.shouldAcceptReply(messageText, lastCapturedByKey[sbn.key])) {
            return
        }
        val acceptedText = messageText ?: return
        lastCapturedByKey[sbn.key] = acceptedText

        val pendingPhone = TelegramConfig.getPendingCheck(this)
        val header = if (pendingPhone != null) {
            "Telegram ($displayBot) · $pendingPhone"
        } else {
            "Telegram ($displayBot)"
        }

        Log.i(TAG, "Captured bot reply from '$displayBot' (${acceptedText.length} chars)")
        TelegramConfig.saveLastResult(this, acceptedText)
        TelegramConfig.addToHistory(this, header, acceptedText)
        showBotResultNotification(displayBot, pendingPhone, acceptedText)
    }

    private fun cacheReplyAction(sbn: StatusBarNotification, botKey: String) {
        val actions = sbn.notification.actions ?: return
        for (action in actions) {
            val intent = action.actionIntent ?: continue
            val remoteInput = action.remoteInputs?.firstOrNull() ?: continue
            replyActions[sbn.key] = CachedReplyAction(
                botKey = botKey,
                pendingIntent = intent,
                remoteInput = remoteInput,
                updatedAtMs = System.currentTimeMillis()
            )
            return
        }
    }

    private fun extractNotificationInfo(notification: Notification): ExtractedNotification {
        val extras = notification.extras
        val messagingStyle = NotificationCompat.MessagingStyle
            .extractMessagingStyleFromNotification(notification)

        val styleConversationTitle = messagingStyle?.conversationTitle?.toString()
        val lastMessage = messagingStyle?.messages?.lastOrNull()
        val styleSender = lastMessage?.person?.name?.toString()
        val styleText = lastMessage?.text?.toString()

        val title = styleConversationTitle?.takeIf { it.isNotBlank() }
            ?: extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?: extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()

        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val textLines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } }
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString("\n")
        val plainText = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()

        val messageText = listOfNotNull(styleText, bigText, textLines, plainText)
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() }

        return ExtractedNotification(
            title = title,
            senderName = styleSender,
            messageText = messageText
        )
    }

    @SuppressLint("MissingPermission")
    private fun showBotResultNotification(
        botLabel: String,
        phoneNumber: String?,
        reportText: String
    ) {
        createOsintChannel()
        val notificationManager = NotificationManagerCompat.from(this)
        if (!notificationManager.areNotificationsEnabled()) return

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            OPEN_APP_REQUEST_CODE,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (phoneNumber != null) {
            getString(R.string.osint_result_notification_title_with_phone, botLabel, phoneNumber)
        } else {
            getString(R.string.osint_result_notification_title, botLabel)
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_ID_OSINT)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(reportText.lineSequence().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(reportText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openPendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(NOTIFICATION_ID_RESULT, notification)
    }

    private fun createOsintChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID_OSINT,
                getString(R.string.notification_channel_osint_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.notification_channel_osint_description)
                setShowBadge(true)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private data class ExtractedNotification(
        val title: String?,
        val senderName: String?,
        val messageText: String?
    ) {
        fun displayBot(botUsername: String, botTitle: String): String {
            return listOfNotNull(title, senderName, botTitle.takeIf { it.isNotBlank() })
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() }
                ?: botUsername.takeIf { it.isNotBlank() }?.let { "@$it" }
                ?: "Telegram"
        }
    }

    data class CachedReplyAction(
        val botKey: String,
        val pendingIntent: PendingIntent,
        val remoteInput: RemoteInput,
        val updatedAtMs: Long
    )

    companion object {
        private const val TAG = "TgNotificationListener"
        private const val CHANNEL_ID_OSINT = "osint_results"
        private const val NOTIFICATION_ID_RESULT = 1002
        private const val OPEN_APP_REQUEST_CODE = 3001

        @Volatile
        var isConnected: Boolean = false
            private set

        private val replyActions = ConcurrentHashMap<String, CachedReplyAction>()
        private val lastCapturedByKey = ConcurrentHashMap<String, String>()

        fun isNotificationAccessEnabled(context: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName)

        fun trySendViaRemoteInput(context: Context, messageText: String): Boolean {
            val username = TelegramConfig.getOsintBotUsername(context)
            val titleFilter = TelegramConfig.getOsintBotTitle(context)

            val matchingEntry = replyActions.entries
                .sortedByDescending { it.value.updatedAtMs }
                .firstOrNull { entry ->
                    TelegramNotificationParser.matchesConfiguredBot(
                        entry.value.botKey,
                        null,
                        username,
                        titleFilter
                    )
                } ?: return false

            val cached = matchingEntry.value
            return try {
                val fillIn = Intent()
                val results = Bundle().apply {
                    putCharSequence(cached.remoteInput.resultKey, messageText)
                }
                RemoteInput.addResultsToIntent(arrayOf(cached.remoteInput), fillIn, results)
                cached.pendingIntent.send(context, 0, fillIn)
                Log.i(TAG, "Sent '$messageText' via RemoteInput to '${cached.botKey}'")
                true
            } catch (e: Exception) {
                Log.w(TAG, "RemoteInput send failed, removing stale action", e)
                replyActions.remove(matchingEntry.key)
                false
            }
        }
    }
}

package com.example.callershieldapp

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class CallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        if (state != TelephonyManager.EXTRA_STATE_RINGING) return

        // На части устройств первый RINGING приходит без номера, второй — с номером.
        // Один и тот же NOTIFICATION_ID обновляет уведомление, когда номер появится.
        val phoneNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        showIncomingCallNotification(context, phoneNumber)
    }

    private fun showIncomingCallNotification(context: Context, phoneNumber: String?) {
        createNotificationChannel(context)

        val displayNumber = phoneNumber?.takeIf { it.isNotBlank() } ?: context.getString(R.string.unknown_number)
        val text = context.getString(R.string.notification_incoming_call_text, displayNumber)

        val checkIntent = Intent(context, CheckActionReceiver::class.java).apply {
            action = ACTION_CHECK
            putExtra(EXTRA_PHONE_NUMBER, displayNumber)
        }
        val checkPendingIntent = PendingIntent.getBroadcast(
            context,
            CHECK_ACTION_REQUEST_CODE + (displayNumber.hashCode() and 0x7FFF),
            checkIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle(text)
            .setContentText("")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .addAction(android.R.drawable.ic_menu_search, context.getString(R.string.notification_action_check), checkPendingIntent)
            .build()

        val notificationManager = NotificationManagerCompat.from(context)
        if (notificationManager.areNotificationsEnabled()) {
            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_calls_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notification_channel_calls_description)
                setShowBadge(true)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val CHANNEL_ID = "incoming_calls"
        private const val NOTIFICATION_ID = 1001
        private const val CHECK_ACTION_REQUEST_CODE = 2001

        const val ACTION_CHECK = "com.example.callershieldapp.ACTION_CHECK"
        const val EXTRA_PHONE_NUMBER = "phone_number"

        /** Вызывается при нажатии на кнопку «Проверить» в уведомлении. */
        fun onCheckClicked(context: Context, phoneNumber: String?) {
            TelegramSender.sendIncomingNumber(context, phoneNumber ?: "")
        }

        /** Показать тестовое уведомление (для проверки в эмуляторе). */
        fun showTestNotification(context: Context) {
            val receiver = CallReceiver()
            receiver.createNotificationChannel(context)
            receiver.showIncomingCallNotification(context, "+7 999 123-45-67")
        }
    }
}

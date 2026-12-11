package com.example.callershieldapp

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

class CallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        if (state == TelephonyManager.EXTRA_STATE_IDLE) {
            IncomingCallCoordinator.onCallEnded()
            return
        }
        if (state != TelephonyManager.EXTRA_STATE_RINGING) return

        // Первый RINGING часто без номера; второй — с номером (нужен READ_CALL_LOG).
        val fromExtra = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        Log.i(TAG, "RINGING EXTRA_INCOMING_NUMBER=${fromExtra ?: "<null>"}")
        val resolved = IncomingNumberStore.resolve(context, fromExtra)
        if (resolved.isNullOrBlank()) {
            // Не затираем уведомление с уже известным номером пустым «Неизвестный»
            if (IncomingNumberStore.getRecent(context).isNullOrBlank()) {
                showIncomingCallNotification(context, null)
            }
            return
        }
        IncomingCallCoordinator.onIncomingCall(context, resolved)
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
        private const val TAG = "CallReceiver"
        private const val CHANNEL_ID = "incoming_calls"
        private const val NOTIFICATION_ID = 1001
        private const val CHECK_ACTION_REQUEST_CODE = 2001

        const val ACTION_CHECK = "com.example.callershieldapp.ACTION_CHECK"
        const val EXTRA_PHONE_NUMBER = "phone_number"

        fun showIncomingCallNotification(context: Context, phoneNumber: String?) {
            val receiver = CallReceiver()
            receiver.createNotificationChannel(context)

            val resolved = IncomingNumberStore.resolve(context, phoneNumber)
            val displayNumber = resolved?.takeIf { it.isNotBlank() }
                ?: context.getString(R.string.unknown_number)
            val text = context.getString(R.string.notification_incoming_call_text, displayNumber)

            // В extra кладём реальный номер (или пусто), НЕ строку «Неизвестный номер»
            val checkIntent = Intent(context, CheckActionActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_PHONE_NUMBER, resolved.orEmpty())
            }
            val checkPendingIntent = PendingIntent.getActivity(
                context,
                CHECK_ACTION_REQUEST_CODE + (displayNumber.hashCode() and 0x7FFF),
                checkIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_call)
                .setContentTitle(text)
                .setContentText(
                    if (resolved.isNullOrBlank()) {
                        context.getString(R.string.notification_enable_call_screening_hint)
                    } else {
                        ""
                    }
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setAutoCancel(true)
                .addAction(
                    android.R.drawable.ic_menu_search,
                    context.getString(R.string.notification_action_check),
                    checkPendingIntent
                )
                .build()

            val notificationManager = NotificationManagerCompat.from(context)
            if (notificationManager.areNotificationsEnabled()) {
                notificationManager.notify(NOTIFICATION_ID, notification)
            }
        }

        fun onCheckClicked(context: Context, phoneNumber: String?) {
            val resolved = IncomingNumberStore.resolve(context, phoneNumber)
            TelegramSender.sendIncomingNumber(context, resolved.orEmpty())
        }

        fun showTestNotification(context: Context) {
            IncomingNumberStore.save(context, "+79991234567")
            showIncomingCallNotification(context, "+7 999 123-45-67")
        }
    }
}

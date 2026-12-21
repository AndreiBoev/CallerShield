package com.example.callershieldapp

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * Сводит события входящего звонка к одному уведомлению с кнопкой «Проверить».
 * Уведомление живёт, пока звонок не перейдёт в IDLE.
 */
object IncomingCallCoordinator {

    private const val TAG = "IncomingCallCoord"
    private const val DEDUP_WINDOW_MS = 15_000L
    private const val CHANNEL_ID = "incoming_calls"
    private const val NOTIFICATION_ID = 1001
    private const val CHECK_ACTION_REQUEST_CODE = 2001

    @Volatile
    private var lastHandledPhone: String = ""

    @Volatile
    private var lastHandledAtMs: Long = 0L

    fun onIncomingCall(context: Context, rawPhone: String?, force: Boolean = false) {
        val appContext = context.applicationContext
        val normalized = PhoneNumbers.normalize(rawPhone.orEmpty())
        if (normalized.isBlank()) {
            showNotification(appContext, null, ongoing = !force)
            return
        }

        val now = System.currentTimeMillis()
        if (!force && normalized == lastHandledPhone && (now - lastHandledAtMs) < DEDUP_WINDOW_MS) {
            Log.d(TAG, "Skip duplicate incoming event for $normalized")
            return
        }
        lastHandledPhone = normalized
        lastHandledAtMs = now

        IncomingNumberStore.save(appContext, normalized)
        showNotification(appContext, normalized, ongoing = !force)
    }

    fun simulateIncomingCall(context: Context, phone: String = "+79991234567") {
        onIncomingCall(context, phone, force = true)
    }

    fun cancelNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun showNotification(
        context: Context,
        phoneNumber: String?,
        ongoing: Boolean
    ) {
        ensureChannel(context)

        val resolved = IncomingNumberStore.resolve(context, phoneNumber)
        val displayNumber = resolved?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.unknown_number)
        val text = context.getString(R.string.notification_incoming_call_text, displayNumber)

        val checkIntent = Intent(context, CheckActionActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(CheckActionActivity.EXTRA_PHONE_NUMBER, resolved.orEmpty())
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
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setOnlyAlertOnce(true)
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

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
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

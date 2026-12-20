package com.example.callershieldapp

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import java.util.UUID

internal object CallNotifications {
    private const val INCOMING_CHANNEL = "incoming_calls"
    private const val MISSED_CHANNEL = "missed_calls"
    private const val INCOMING_ID = 1001
    private const val TEST_ID = 1002
    private const val MISSED_ID = 1003
    private const val OVERFLOW_ID = 1004
    private const val MISSED_TAG_PREFIX = "missed:"
    // В AOSP общий лимит 50. Оставляем места для входящего, теста и сводки.
    private const val MAX_MISSED_CARDS = 47
    private const val EXTRA_LATEST_ID = "missed_latest_id"
    internal const val EXTRA_NUMBER_KEY = "missed_number_key"

    fun cancelIncoming(context: Context) = NotificationManagerCompat.from(context).cancel(INCOMING_ID)

    fun cancelTest(context: Context) = NotificationManagerCompat.from(context).cancel(TEST_ID)

    fun showIncoming(context: Context, number: String, expiresInMs: Long?, test: Boolean = false) {
        val manager = NotificationManagerCompat.from(context)
        if (!canNotify(context, manager)) return

        ensureChannels(context)
        val notification = NotificationCompat.Builder(context, INCOMING_CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle(context.getString(R.string.notification_incoming_call_text, number))
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(!test)
            .setAutoCancel(test)
            .setOnlyAlertOnce(true)
            .addAction(checkAction(context, number))
        if (expiresInMs != null) notification.setTimeoutAfter(expiresInMs)
        post(manager, null, if (test) TEST_ID else INCOMING_ID, notification.build())
    }

    fun showMissed(context: Context, numbers: List<MissedNumber>, alert: Boolean) {
        val manager = NotificationManagerCompat.from(context)
        if (!canNotify(context, manager)) return

        ensureChannels(context)
        val visible = numbers.take(MAX_MISSED_CARDS).associateBy { missedTag(it.key) }
        val active = context.getSystemService(NotificationManager::class.java).activeNotifications
        val existing = active.filter { it.tag?.startsWith(MISSED_TAG_PREFIX) == true }.associateBy { it.tag }
        for (tag in existing.keys - visible.keys) manager.cancel(tag, MISSED_ID)

        for ((tag, missed) in visible) {
            if (existing[tag]?.notification?.extras?.getLong(EXTRA_LATEST_ID) == missed.latestId) continue
            val dismiss = Intent(context, MissedNotificationDismissReceiver::class.java).apply {
                data = "callershield://missed/dismiss/${missed.latestId}".toUri()
                putExtra(EXTRA_NUMBER_KEY, missed.key)
                putExtra(EXTRA_LATEST_ID, missed.latestId)
            }
            val notification = NotificationCompat.Builder(context, MISSED_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_call)
                .setContentTitle(context.getString(
                    if (missed.count == 1L) R.string.notification_missed_call_title
                    else R.string.notification_missed_overflow_title
                ))
                .setContentText(missedLabel(context, missed))
                .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
                .setWhen(missed.latestAtMs)
                .setOnlyAlertOnce(true)
                .setSilent(!alert || missed.latestId != numbers.first().latestId)
                .setContentIntent(openMissedList(context))
                .setDeleteIntent(PendingIntent.getBroadcast(context, 0, dismiss, PendingIntent.FLAG_IMMUTABLE))
                .addAction(checkAction(context, missed.number))
                .build()
            notification.extras.putLong(EXTRA_LATEST_ID, missed.latestId)
            post(manager, tag, MISSED_ID, notification)
        }

        val overflow = numbers.size - visible.size
        if (overflow > 0) {
            val summary = NotificationCompat.Builder(context, MISSED_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_call)
                .setContentTitle(context.getString(R.string.notification_missed_overflow_title))
                .setContentText(context.resources.getQuantityString(R.plurals.notification_missed_overflow, overflow, overflow))
                .setContentIntent(openMissedList(context))
                .setSilent(true)
                .build()
            post(manager, null, OVERFLOW_ID, summary)
        } else {
            manager.cancel(OVERFLOW_ID)
        }
    }

    fun missedLabel(context: Context, missed: MissedNumber): String =
        context.getString(R.string.notification_missed_call_number, missed.number, missed.count)

    fun checkIntent(context: Context, number: String): Intent =
        Intent(context, CheckActionActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            data = "callershield://check/${UUID.randomUUID()}".toUri()
            putExtra(CheckActionActivity.EXTRA_PHONE_NUMBER, number)
        }

    private fun checkAction(context: Context, number: String): NotificationCompat.Action =
        NotificationCompat.Action(
            android.R.drawable.ic_menu_search,
            context.getString(R.string.notification_action_check),
            PendingIntent.getActivity(context, 0, checkIntent(context, number), PendingIntent.FLAG_IMMUTABLE)
        )

    private fun openMissedList(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MissedCallsActivity::class.java), PendingIntent.FLAG_IMMUTABLE
    )

    private fun canNotify(context: Context, manager: NotificationManagerCompat): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) && manager.areNotificationsEnabled()

    private fun post(manager: NotificationManagerCompat, tag: String?, id: Int, notification: Notification) {
        try {
            manager.notify(tag, id, notification)
        } catch (_: SecurityException) {
            // Разрешение могло измениться между проверкой и публикацией.
        }
    }

    private fun missedTag(key: String): String =
        MISSED_TAG_PREFIX + UUID.nameUUIDFromBytes(key.toByteArray()).toString()

    private fun ensureChannels(context: Context) {
        val incoming = NotificationChannel(
            INCOMING_CHANNEL,
            context.getString(R.string.notification_channel_calls_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.notification_channel_calls_description)
        }
        val missed = NotificationChannel(
            MISSED_CHANNEL,
            context.getString(R.string.notification_missed_overflow_title),
            NotificationManager.IMPORTANCE_DEFAULT
        )
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(incoming, missed))
    }

    internal fun dismiss(context: Context, intent: Intent) {
        val key = intent.getStringExtra(EXTRA_NUMBER_KEY) ?: return
        val through = intent.getLongExtra(EXTRA_LATEST_ID, 0)
        if (through > 0) IncomingCallCoordinator.dismissMissed(context, key, through)
    }
}

class MissedNotificationDismissReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = CallNotifications.dismiss(context, intent)
}

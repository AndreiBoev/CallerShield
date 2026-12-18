package com.example.callershieldapp

import android.content.Context
import android.util.Log

/**
 * Сводит события входящего звонка из CallScreeningService и BroadcastReceiver
 * к одному уведомлению с кнопкой «Проверить».
 */
object IncomingCallCoordinator {

    private const val TAG = "IncomingCallCoord"
    private const val DEDUP_WINDOW_MS = 15_000L

    @Volatile
    private var lastHandledPhone: String = ""

    @Volatile
    private var lastHandledAtMs: Long = 0L

    fun onIncomingCall(context: Context, rawPhone: String?, force: Boolean = false) {
        val appContext = context.applicationContext
        val normalized = PhoneNumbers.normalize(rawPhone.orEmpty())
        if (normalized.isBlank()) {
            CallReceiver.showIncomingCallNotification(appContext, null, ongoing = !force)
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
        CallReceiver.showIncomingCallNotification(appContext, normalized, ongoing = !force)
    }

    fun simulateIncomingCall(context: Context, phone: String = "+79991234567") {
        onIncomingCall(context, phone, force = true)
    }
}

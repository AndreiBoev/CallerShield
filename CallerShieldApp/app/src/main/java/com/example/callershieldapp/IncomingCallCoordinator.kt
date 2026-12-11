package com.example.callershieldapp

import android.content.Context
import android.util.Log

/**
 * Координатор событий входящего звонка: дедупликация между CallScreeningService
 * и BroadcastReceiver, показ уведомления и запуск плавающего поп-апа с автопроверкой.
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
        val normalized = ServerProtocol.normalizePhone(rawPhone.orEmpty())
        if (normalized.isBlank()) {
            CallReceiver.showIncomingCallNotification(appContext, null)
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
        CallReceiver.showIncomingCallNotification(appContext, normalized)

        val overlayAllowed = TelegramConfig.isOverlayEnabled(appContext) &&
            CallerOverlayController.canDrawOverlays(appContext)

        if (!overlayAllowed) {
            return
        }

        val autoLookup = TelegramConfig.isAutoLookupOnCallEnabled(appContext)
        if (autoLookup) {
            startLookupWithOverlay(appContext, normalized)
        } else {
            CallerOverlayController.showManualPrompt(appContext, normalized) {
                startLookupWithOverlay(appContext, normalized)
            }
        }
    }

    fun simulateIncomingCall(context: Context, phone: String = "+79991234567") {
        onIncomingCall(context, phone, force = true)
    }

    fun onCallEnded() {
        CallerOverlayController.dismissIfStillTransient()
    }

    private fun startLookupWithOverlay(appContext: Context, normalizedPhone: String) {
        if (TelegramConfig.hasServerConfigured(appContext)) {
            CallerOverlayController.showLoading(appContext, normalizedPhone)
            ServerClient.lookupNumber(appContext, normalizedPhone) { result ->
                when (result) {
                    is ServerProtocol.LookupResult.Success -> {
                        val parsed = OsintReportParser.parse(
                            phone = result.phone.ifBlank { normalizedPhone },
                            rawReport = result.report
                        )
                        CallerOverlayController.showResult(appContext, parsed)
                    }
                    is ServerProtocol.LookupResult.Failure -> {
                        CallerOverlayController.showError(appContext, normalizedPhone, result.message) {
                            startLookupWithOverlay(appContext, normalizedPhone)
                        }
                    }
                }
            }
            return
        }

        if (TelegramConfig.getBotToken(appContext).isNotBlank() &&
            TelegramConfig.getChatId(appContext).isNotBlank()
        ) {
            CallerOverlayController.showLoading(appContext, normalizedPhone)
            TelegramSender.sendIncomingNumber(appContext, normalizedPhone) { msg ->
                val parsed = OsintReportParser.parse(normalizedPhone, msg)
                CallerOverlayController.showResult(appContext, parsed)
            }
            return
        }

        CallerOverlayController.showError(
            appContext,
            normalizedPhone,
            appContext.getString(R.string.server_url_missing_message)
        ) {
            startLookupWithOverlay(appContext, normalizedPhone)
        }
    }
}

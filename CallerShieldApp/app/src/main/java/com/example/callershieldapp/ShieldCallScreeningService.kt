package com.example.callershieldapp

import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log

/**
 * Надёжный источник номера на Android 10+.
 * Пользователь должен назначить приложение как службу фильтрации звонков.
 */
class ShieldCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val handle = callDetails.handle
        val number = handle?.schemeSpecificPart
        Log.i(TAG, "onScreenCall number=${number ?: "<null>"}")
        if (!number.isNullOrBlank() && number.any { it.isDigit() }) {
            IncomingNumberStore.save(this, number)
            CallReceiver.showIncomingCallNotification(this, number)
        }
        // Не блокируем звонок — только читаем номер для проверки
        val response = CallResponse.Builder()
            .setDisallowCall(false)
            .setRejectCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()
        respondToCall(callDetails, response)
    }

    companion object {
        private const val TAG = "ShieldCallScreening"
    }
}

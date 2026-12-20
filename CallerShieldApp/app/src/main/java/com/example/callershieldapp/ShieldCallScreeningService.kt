package com.example.callershieldapp

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService

/**
 * Надёжный источник номера на Android 10+.
 * Пользователь должен назначить приложение как службу фильтрации звонков.
 */
class ShieldCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            callDetails.callDirection != Call.Details.DIRECTION_INCOMING
        ) return

        respondToCall(callDetails, CallResponse.Builder().build())
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return

        val handle = callDetails.handle ?: return
        if (handle.scheme != "tel") return
        IncomingCallCoordinator.onIncomingCall(this, handle.schemeSpecificPart, callDetails.creationTimeMillis)
    }
}

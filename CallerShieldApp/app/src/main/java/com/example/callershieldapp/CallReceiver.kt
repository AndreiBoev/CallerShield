package com.example.callershieldapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import kotlinx.coroutines.Job

class CallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val line = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            intent.getIntExtra(SubscriptionManager.EXTRA_SUBSCRIPTION_INDEX, -1).takeIf { it >= 0 }
        } else {
            null
        }
        val work: Job? = when (intent.getStringExtra(TelephonyManager.EXTRA_STATE)) {
            TelephonyManager.EXTRA_STATE_IDLE -> IncomingCallCoordinator.onPhoneEnd(context, false, line)
            TelephonyManager.EXTRA_STATE_OFFHOOK -> IncomingCallCoordinator.onPhoneEnd(context, true, line)
            TelephonyManager.EXTRA_STATE_RINGING -> {
                IncomingCallCoordinator.onPhoneRinging(context, line)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    @Suppress("DEPRECATION")
                    val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
                    if (number.isNullOrBlank()) return

                    IncomingCallCoordinator.onIncomingCall(context, number)
                } else null
            }
            else -> null
        }
        if (work == null) return
        val pendingResult = goAsync()
        work.invokeOnCompletion { pendingResult.finish() }
    }
}

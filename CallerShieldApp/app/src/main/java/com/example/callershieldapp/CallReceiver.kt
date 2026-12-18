package com.example.callershieldapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import android.util.Log

class CallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        if (state == TelephonyManager.EXTRA_STATE_IDLE) {
            IncomingCallCoordinator.cancelNotification(context)
            return
        }
        if (state != TelephonyManager.EXTRA_STATE_RINGING) return

        val fromExtra = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
        Log.i(TAG, "RINGING EXTRA_INCOMING_NUMBER=${fromExtra ?: "<null>"}")
        val resolved = IncomingNumberStore.resolve(context, fromExtra)
        IncomingCallCoordinator.onIncomingCall(context, resolved)
    }

    private companion object {
        const val TAG = "CallReceiver"
    }
}

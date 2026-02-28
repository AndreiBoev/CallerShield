package com.example.callershieldapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CheckActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == CallReceiver.ACTION_CHECK) {
            val phoneNumber = intent.getStringExtra(CallReceiver.EXTRA_PHONE_NUMBER)
            CallReceiver.onCheckClicked(context, phoneNumber)
        }
    }
}

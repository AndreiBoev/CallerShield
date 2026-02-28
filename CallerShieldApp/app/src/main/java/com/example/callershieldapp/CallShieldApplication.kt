package com.example.callershieldapp

import android.app.Application
import android.content.Context
import android.content.IntentFilter
import android.os.Build
import android.telephony.TelephonyManager

class CallShieldApplication : Application() {

    private var callReceiver: CallReceiver? = null

    override fun onCreate() {
        super.onCreate()
        registerCallReceiver()
    }

    private fun registerCallReceiver() {
        callReceiver = CallReceiver()
        val filter = IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(callReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(callReceiver, filter)
        }
    }

    override fun onTerminate() {
        callReceiver?.let { unregisterReceiver(it) }
        callReceiver = null
        super.onTerminate()
    }
}

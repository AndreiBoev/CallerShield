package com.example.callershieldapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Сохранён для совместимости. Кнопка уведомления должна целиться в [CheckActionActivity],
 * иначе на Android 12+ UI не откроется (notification trampoline).
 */
class CheckActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CallReceiver.ACTION_CHECK) return
        val phoneNumber = intent.getStringExtra(CallReceiver.EXTRA_PHONE_NUMBER)
        val launch = Intent(context, CheckActionActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(CallReceiver.EXTRA_PHONE_NUMBER, phoneNumber)
        }
        context.startActivity(launch)
    }
}

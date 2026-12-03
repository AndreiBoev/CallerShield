package com.example.callershieldapp

import android.app.Activity
import android.os.Bundle
import android.util.Log
import android.widget.Toast

/**
 * Цель PendingIntent кнопки «Проверить».
 * Нужна именно Activity: с Android 12 нельзя стартовать UI из BroadcastReceiver
 * уведомления (notification trampoline).
 */
class CheckActionActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val raw = intent.getStringExtra(CallReceiver.EXTRA_PHONE_NUMBER).orEmpty()
        val phoneNumber = IncomingNumberStore.resolve(this, raw).orEmpty()
        Log.i(TAG, "onCreate raw='$raw' resolved='$phoneNumber'")
        TelegramSender.sendIncomingNumber(this, phoneNumber) { message ->
            runOnUiThread {
                if (message.isNotBlank()) {
                    Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
                }
                finish()
            }
        }
    }

    companion object {
        private const val TAG = "CheckActionActivity"
    }
}

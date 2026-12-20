package com.example.callershieldapp

import android.app.Activity
import android.os.Bundle
import android.widget.Toast

/**
 * Цель PendingIntent кнопки «Проверить».
 * Нужна именно Activity: с Android 12 нельзя стартовать UI из BroadcastReceiver
 * уведомления (notification trampoline).
 */
class CheckActionActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            finish()
            return
        }
        val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER).orEmpty()
        if (phoneNumber.none(Char::isDigit)) {
            finish()
            return
        }

        if (TelegramConfig.hasUserSessionConfigured(this)) {
            Toast.makeText(
                applicationContext,
                getString(R.string.lookup_started_toast),
                Toast.LENGTH_SHORT
            ).show()
            TelegramUserClient.lookupNumber(this, phoneNumber) { success, text ->
                val message = if (success) {
                    getString(R.string.lookup_done_toast, phoneNumber)
                } else {
                    text
                }
                Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
                finish()
            }
            return
        }

        Toast.makeText(
            applicationContext,
            getString(R.string.user_session_missing_message),
            Toast.LENGTH_LONG
        ).show()
        finish()
    }

    companion object {
        const val EXTRA_PHONE_NUMBER = "phone_number"
    }
}

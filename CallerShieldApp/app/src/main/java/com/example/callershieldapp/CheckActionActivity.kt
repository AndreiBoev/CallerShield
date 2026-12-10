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

        if (TelegramConfig.hasOsintBotConfigured(this)) {
            val toastMessage = when (val result = TelegramBotBridge.checkNumber(this, phoneNumber)) {
                is TelegramBotBridge.CheckDispatchResult.SentViaRemoteInput ->
                    getString(R.string.osint_bot_sent_via_notification_toast, result.phone)
                is TelegramBotBridge.CheckDispatchResult.OpenedTelegramChat ->
                    getString(R.string.osint_bot_copied_toast, result.phone, result.botUsername)
                is TelegramBotBridge.CheckDispatchResult.MissingConfig -> result.message
                is TelegramBotBridge.CheckDispatchResult.UnknownNumber -> result.message
                is TelegramBotBridge.CheckDispatchResult.Error -> result.message
            }
            if (toastMessage.isNotBlank()) {
                Toast.makeText(applicationContext, toastMessage, Toast.LENGTH_LONG).show()
            }
            finish()
            return
        }

        if (TelegramConfig.getBotToken(this).isNotBlank() && TelegramConfig.getChatId(this).isNotBlank()) {
            TelegramSender.sendIncomingNumber(this, phoneNumber) { message ->
                runOnUiThread {
                    if (message.isNotBlank()) {
                        Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
                    }
                    finish()
                }
            }
            return
        }

        Toast.makeText(
            applicationContext,
            getString(R.string.osint_bot_missing_message),
            Toast.LENGTH_LONG
        ).show()
        finish()
    }

    companion object {
        private const val TAG = "CheckActionActivity"
    }
}

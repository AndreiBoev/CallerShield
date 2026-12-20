package com.example.callershieldapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.core.content.edit

object IncomingCallSettings {
    private const val PREFS = "incoming_call_settings"
    private const val KEY_CHECK_CONTACTS = "check_contacts"

    fun hasContactsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
            PackageManager.PERMISSION_GRANTED

    fun checksContacts(context: Context): Boolean =
        hasContactsPermission(context) && context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_CHECK_CONTACTS, false)

    fun setChecksContacts(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean(KEY_CHECK_CONTACTS, enabled)
        }
    }
}

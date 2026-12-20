package com.example.callershieldapp

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class CallHistoryRecorder(
    private val context: Context,
    private val store: MissedCallStore,
    private val scope: CoroutineScope,
    private val onChanged: () -> Unit
) {
    private class Pending(var outcome: CallOutcome, var job: Job? = null)
    private data class ApprovedCall(val contactName: String? = null)

    private val pending = mutableMapOf<String, Pending>()
    private var lastExcludedToken: String? = null

    fun record(state: CallLifecycle, outcome: CallOutcome): Job? {
        val token = state.historyToken ?: return null
        val call = state.call ?: return null
        if (call.historyAccess == HistoryAccess.UNAVAILABLE || token == lastExcludedToken) return null

        pending[token]?.let {
            if (outcome != CallOutcome.RINGING) it.outcome = outcome
            return it.job
        }
        if (store.updateHistoryOutcome(token, outcome)) {
            if (outcome != CallOutcome.RINGING) onChanged()
            return null
        }

        val entry = Pending(outcome)
        pending[token] = entry
        return scope.launch {
            try {
                val approved = withContext(Dispatchers.IO) { approve(call) }
                if (approved == null) {
                    lastExcludedToken = token
                } else {
                    store.addHistory(token, call.number, state.startedAtMs, entry.outcome, approved.contactName)
                    onChanged()
                }
            } finally {
                pending.remove(token)
            }
        }.also { entry.job = it }
    }

    private fun approve(call: RingingCall): ApprovedCall? {
        if (call.historyAccess == HistoryAccess.SCREENED_NON_CONTACT) return ApprovedCall()

        val uri = Uri.withAppendedPath(PhoneLookup.ENTERPRISE_CONTENT_FILTER_URI, Uri.encode(call.number))
        return try {
            context.contentResolver.query(
                uri, arrayOf(PhoneLookup.DISPLAY_NAME_PRIMARY), null, null, null
            )?.use { cursor ->
                when {
                    !cursor.moveToFirst() -> ApprovedCall()
                    call.historyAccess != HistoryAccess.INCLUDE_CONTACTS -> null
                    else -> ApprovedCall(cursor.getString(0)?.trim()?.takeIf(String::isNotEmpty))
                }
            }
        } catch (e: RuntimeException) {
            Log.w("CallHistoryRecorder", "Contact lookup failed (${e.javaClass.simpleName})")
            null
        }
    }
}

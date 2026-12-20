package com.example.callershieldapp

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.PhoneLookup
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

/** Обрабатывает состояния телефона и результаты проверки контактов на главном потоке. */
object IncomingCallCoordinator {
    private const val TAG = "IncomingCallCoord"
    private const val STATE_CHECK_MS = 2_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var store: MissedCallStore
    private lateinit var historyRecorder: CallHistoryRecorder
    private var lifecycle = CallLifecycle()
    private var shownCall: RingingCall? = null
    private var contactLookup: Job? = null
    private var stateCheck: Job? = null
    private var missedLookup: Job? = null
    private val mutableMissedNumbers = MutableStateFlow<List<MissedNumber>>(emptyList())
    internal val missedNumbers = mutableMissedNumbers.asStateFlow()
    private val mutableCallHistory = MutableStateFlow<List<CallHistoryEntry>>(emptyList())
    internal val callHistory = mutableCallHistory.asStateFlow()

    fun onPhoneRinging(context: Context, line: Int? = null) {
        val app = initialize(context)
        val now = System.currentTimeMillis()
        expireRinging(app, now)
        val next = lifecycle.ring(now, line)
        if (next != lifecycle) save(next) else historyRecorder.record(lifecycle, CallOutcome.RINGING)
        CallNotifications.cancelTest(app)
        updateIncoming(app)
    }

    fun onIncomingCall(context: Context, phone: String?, createdAtMs: Long? = null): Job? {
        val number = phone?.trim()?.takeIf { it.any(Char::isDigit) } ?: return null
        val app = initialize(context)
        val phoneState = phoneState(app) ?: return null
        val fromScreening = createdAtMs != null
        val visibility = when {
            !IncomingCallSettings.hasContactsPermission(app) ->
                if (fromScreening) CallVisibility.ALLOWED else CallVisibility.HIDDEN
            fromScreening && IncomingCallSettings.checksContacts(app) -> CallVisibility.ALLOWED
            else -> CallVisibility.CHECK_CONTACTS
        }
        val historyAccess = when (visibility) {
            CallVisibility.HIDDEN -> HistoryAccess.UNAVAILABLE
            CallVisibility.CHECK_CONTACTS -> HistoryAccess.NON_CONTACTS_ONLY
            CallVisibility.ALLOWED -> if (IncomingCallSettings.checksContacts(app)) {
                HistoryAccess.INCLUDE_CONTACTS
            } else {
                HistoryAccess.SCREENED_NON_CONTACT
            }
        }
        val call = RingingCall(number, createdAtMs, visibility, historyAccess)
        val now = System.currentTimeMillis()
        expireRinging(app, now)
        val offered = lifecycle.offer(call, now, phoneState == TelephonyManager.CALL_STATE_OFFHOOK)
        if (offered == lifecycle) return null

        hideIncoming(app)
        val next = if (phoneState == TelephonyManager.CALL_STATE_RINGING) offered.ring(now) else offered
        val replaced = lifecycle.ringing && lifecycle.call != null && lifecycle.call != next.call
        save(next, outcome = if (replaced) CallOutcome.UNKNOWN else null)
        CallNotifications.cancelTest(app)
        watchCall(app, call)
        return updateIncoming(app)
    }

    fun onPhoneEnd(context: Context, answeredOrBusy: Boolean, line: Int?): Job? {
        val app = initialize(context)
        val outcome = lifecycle.end(
            now = System.currentTimeMillis(),
            answeredOrBusy = answeredOrBusy,
            anotherCallRinging = phoneState(app) == TelephonyManager.CALL_STATE_RINGING,
            line = line
        )
        if (outcome.state == lifecycle) return null

        hideIncoming(app)
        val missed = outcome.missed
        val historyWork = save(outcome.state, missed, missed?.let { numberKey(app, it.number) }, outcome.outcome)
        if (missed == null) return historyWork

        publishMissed(app, alert = missed.visibility == CallVisibility.ALLOWED)
        val missedWork = resolvePendingMissed(app)
        if (historyWork == null || missedWork == null) return historyWork ?: missedWork
        return scope.launch {
            historyWork.join()
            missedWork.join()
        }
    }

    fun simulateIncomingCall(context: Context, phone: String): Boolean {
        val app = initialize(context)
        if ((lifecycle.ringing || lifecycle.call != null) && lifecycle.isRecent(System.currentTimeMillis())) {
            return false
        }
        CallNotifications.showIncoming(app, phone, expiresInMs = null, test = true)
        return true
    }

    fun reconcile(context: Context) {
        val app = initialize(context)
        val now = System.currentTimeMillis()
        expireRinging(app, now)
        val call = lifecycle.call
        val state = phoneState(app)
        if (call == null || !lifecycle.isRecent(now) || state != TelephonyManager.CALL_STATE_RINGING) {
            hideIncoming(app)
            if (state != null && state != TelephonyManager.CALL_STATE_RINGING) markUnconfirmedEnd()
        } else {
            onPhoneRinging(app)
            watchCall(app, call)
        }
        publishMissed(app, alert = false)
        resolvePendingMissed(app)
    }

    internal fun dismissMissed(context: Context, key: String, throughId: Long) {
        val app = initialize(context)
        store.dismiss(key, throughId)
        publishMissed(app, alert = false)
        resolvePendingMissed(app)
    }

    private fun initialize(context: Context): Context {
        val app = context.applicationContext
        if (!::store.isInitialized) {
            store = MissedCallStore(app)
            historyRecorder = CallHistoryRecorder(app, store, scope) {
                mutableCallHistory.value = store.callHistory()
            }
            lifecycle = store.readLifecycle()
            mutableCallHistory.value = store.callHistory()
        }
        return app
    }

    private fun save(
        next: CallLifecycle,
        missed: RingingCall? = null,
        key: String? = null,
        outcome: CallOutcome? = null
    ): Job? {
        val previous = lifecycle
        lifecycle = if (next.ringing && next.call != null && next.historyToken == null) {
            next.copy(historyToken = UUID.randomUUID().toString())
        } else {
            next
        }
        store.saveLifecycle(lifecycle, missed, key)
        val finished = outcome?.let { historyRecorder.record(previous, it) }
        if (lifecycle.ringing) historyRecorder.record(lifecycle, CallOutcome.RINGING)
        return finished
    }

    private fun markUnconfirmedEnd() {
        historyRecorder.record(lifecycle, CallOutcome.UNKNOWN)
    }

    private fun expireRinging(context: Context, now: Long) {
        if (lifecycle.startedAtMs > 0 && !lifecycle.isRecent(now)) {
            hideIncoming(context)
            val outcome = if (lifecycle.ringing) CallOutcome.UNKNOWN else null
            save(CallLifecycle(lastEndAtMs = lifecycle.lastEndAtMs), outcome = outcome)
        }
    }

    private fun updateIncoming(context: Context): Job? {
        val call = lifecycle.call ?: return null
        if (!lifecycle.ringing || !lifecycle.isRecent(System.currentTimeMillis()) ||
            call.visibility == CallVisibility.HIDDEN
        ) return null
        if (shownCall == call || contactLookup?.isActive == true) return contactLookup

        if (call.visibility == CallVisibility.ALLOWED) {
            showIncoming(context, call)
            return null
        }
        return scope.launch {
            val permitted = withContext(Dispatchers.IO) {
                allowedAfterLookup(context, call.number, call.createdAtMs != null)
            }
            if (lifecycle.call == call && permitted && phoneState(context) == TelephonyManager.CALL_STATE_RINGING) {
                showIncoming(context, call)
            }
        }.also { contactLookup = it }
    }

    private fun showIncoming(context: Context, call: RingingCall) {
        val remaining = CallLifecycle.MAX_RINGING_MS - (System.currentTimeMillis() - lifecycle.startedAtMs)
        if (remaining <= 0 || !lifecycle.ringing) return
        shownCall = call
        CallNotifications.showIncoming(context, call.number, expiresInMs = remaining)
    }

    private fun watchCall(context: Context, call: RingingCall) {
        if (call.visibility == CallVisibility.HIDDEN) return
        stateCheck?.cancel()
        stateCheck = scope.launch {
            while (lifecycle.call == call && lifecycle.isRecent(System.currentTimeMillis())) {
                delay(STATE_CHECK_MS)
                val state = phoneState(context)
                if (state == TelephonyManager.CALL_STATE_RINGING) {
                    if (!lifecycle.ringing) onPhoneRinging(context)
                } else if (lifecycle.ringing) {
                    // Подстраховка при потере broadcast. Исход определяет только событие телефона.
                    contactLookup?.cancel()
                    CallNotifications.cancelIncoming(context)
                    if (state != null) markUnconfirmedEnd()
                    break
                }
            }
        }
    }

    private fun hideIncoming(context: Context) {
        shownCall = null
        contactLookup?.cancel()
        contactLookup = null
        stateCheck?.cancel()
        stateCheck = null
        CallNotifications.cancelIncoming(context)
    }

    private fun publishMissed(context: Context, alert: Boolean) {
        val numbers = store.missedNumbers()
        mutableMissedNumbers.value = numbers
        CallNotifications.showMissed(context, numbers, alert)
    }

    private fun resolvePendingMissed(context: Context): Job? {
        if (missedLookup?.isActive == true) return missedLookup
        if (store.pendingCalls().isEmpty()) return null

        return scope.launch {
            var pending = store.pendingCalls()
            while (pending.isNotEmpty()) {
                for (call in pending) {
                    val allowed = withContext(Dispatchers.IO) {
                        allowedAfterLookup(context, call.number, call.fromScreening)
                    }
                    store.resolvePending(call.id, allowed)
                }
                publishMissed(context, alert = true)
                pending = store.pendingCalls()
            }
        }.also { missedLookup = it }
    }

    private fun allowedAfterLookup(context: Context, phone: String, fromScreening: Boolean): Boolean {
        if (fromScreening && IncomingCallSettings.checksContacts(context)) return true
        val uri = Uri.withAppendedPath(PhoneLookup.ENTERPRISE_CONTENT_FILTER_URI, Uri.encode(phone))
        return try {
            context.contentResolver.query(
                uri, arrayOf(PhoneLookup.CONTACT_ID), null, null, null
            )?.use { !it.moveToFirst() } == true
        } catch (e: RuntimeException) {
            Log.w(TAG, "Contact lookup failed (${e.javaClass.simpleName})")
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun phoneState(context: Context): Int? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED
        ) return null
        return runCatching { context.getSystemService(TelephonyManager::class.java)?.callState }.getOrNull()
    }

    private fun numberKey(context: Context, number: String): String {
        val phone = context.getSystemService(TelephonyManager::class.java)
        val country = runCatching { phone?.networkCountryIso }.getOrNull().orEmpty()
            .ifBlank { runCatching { phone?.simCountryIso }.getOrNull().orEmpty() }
            .ifBlank { Locale.getDefault().country }
            .uppercase(Locale.ROOT)
        return country.takeIf { it.isNotBlank() }?.let { PhoneNumberUtils.formatNumberToE164(number, it) }
            ?: PhoneNumberUtils.normalizeNumber(number)
    }
}

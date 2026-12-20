package com.example.callershieldapp

internal enum class CallVisibility { ALLOWED, CHECK_CONTACTS, HIDDEN }
internal enum class CallOutcome { RINGING, ANSWERED, MISSED, UNKNOWN }
internal enum class HistoryAccess { SCREENED_NON_CONTACT, NON_CONTACTS_ONLY, INCLUDE_CONTACTS, UNAVAILABLE }

internal data class RingingCall(
    val number: String,
    val createdAtMs: Long?,
    val visibility: CallVisibility,
    val historyAccess: HistoryAccess = HistoryAccess.NON_CONTACTS_ONLY
)

internal data class CallLifecycle(
    val call: RingingCall? = null,
    val ringing: Boolean = false,
    val offhook: Boolean = false,
    val ambiguous: Boolean = false,
    val startedAtMs: Long = 0,
    val lastEndAtMs: Long = 0,
    val ringingLine: Int? = null,
    val historyToken: String? = null
) {
    fun ring(now: Long, line: Int? = null): CallLifecycle =
        if (ringing) copy(
            ambiguous = ambiguous || differentLine(line),
            ringingLine = ringingLine ?: line
        ) else copy(
            ringing = true,
            ambiguous = ambiguous || offhook,
            startedAtMs = startedAtMs.takeIf { it > 0 } ?: now,
            ringingLine = line
        )

    fun offer(candidate: RingingCall, now: Long, lineBusy: Boolean): CallLifecycle {
        val created = candidate.createdAtMs
        if (created != null && created > 0 && created <= lastEndAtMs) return this
        if (call?.number == candidate.number && call.createdAtMs == created) return this
        if (created != null && call?.createdAtMs?.let { it > created } == true) return this

        val replacingCall = call != null
        return copy(
            call = candidate,
            ambiguous = ambiguous || offhook || lineBusy || replacingCall,
            startedAtMs = startedAtMs.takeIf { it > 0 && !replacingCall } ?: now,
            historyToken = historyToken.takeUnless { replacingCall }
        )
    }

    fun end(now: Long, answeredOrBusy: Boolean, anotherCallRinging: Boolean, line: Int? = null): EndedCall {
        if (answeredOrBusy && offhook && !ringing) return EndedCall(this, null, null)
        val outcome = when {
            !ringing -> null
            anotherCallRinging || ambiguous || differentLine(line) || !isRecent(now) -> CallOutcome.UNKNOWN
            answeredOrBusy -> CallOutcome.ANSWERED
            else -> CallOutcome.MISSED
        }
        val missed = call?.takeIf { outcome == CallOutcome.MISSED && it.visibility != CallVisibility.HIDDEN }
        return EndedCall(
            CallLifecycle(offhook = answeredOrBusy, lastEndAtMs = maxOf(now, lastEndAtMs)),
            missed,
            outcome
        )
    }

    fun isRecent(now: Long): Boolean =
        startedAtMs > 0 && now - startedAtMs in 0..MAX_RINGING_MS

    private fun differentLine(line: Int?): Boolean =
        ringingLine != null && line != null && ringingLine != line

    companion object {
        const val MAX_RINGING_MS = 120_000L
    }
}

internal data class EndedCall(val state: CallLifecycle, val missed: RingingCall?, val outcome: CallOutcome?)

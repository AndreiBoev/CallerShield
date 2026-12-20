package com.example.callershieldapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallLifecycleTest {
    private val firstCall = RingingCall("+79991234567", 100, CallVisibility.ALLOWED)

    @Test
    fun recordsAnUnansweredCallOnlyOnceAndAllowsImmediateRedial() {
        val ringing = CallLifecycle().offer(firstCall, 110, false).ring(120)
        val missed = ringing.end(130, false, false)

        assertEquals(firstCall, missed.missed)
        assertEquals(CallOutcome.MISSED, missed.outcome)
        assertFalse(missed.state.ringing)
        assertNull(missed.state.end(131, false, false).missed)
        assertEquals(missed.state, missed.state.offer(firstCall, 132, false))

        val nextCall = firstCall.copy(createdAtMs = 140)
        val redial = missed.state.ring(145).offer(nextCall, 150, false)
        assertEquals(nextCall, redial.end(160, false, false).missed)
    }

    @Test
    fun answeringEndsRingingAndTheLaterHangupIsNotMissed() {
        val ringing = CallLifecycle().ring(110).offer(firstCall, 120, false)
        val answered = ringing.end(125, true, false)

        assertFalse(answered.state.ringing)
        assertTrue(answered.state.offhook)
        assertNull(answered.missed)
        assertEquals(CallOutcome.ANSWERED, answered.outcome)
        assertNull(answered.state.end(130, false, false).missed)
        assertNull(answered.state.end(130, false, false).outcome)
    }

    @Test
    fun aCallWaitingOrAnOverlappingSecondNumberIsNotCounted() {
        val busy = CallLifecycle().end(90, true, false).state
        val waiting = busy.ring(110).offer(firstCall, 120, true)
        assertNull(waiting.end(130, false, false).missed)
        assertEquals(CallOutcome.UNKNOWN, waiting.end(130, false, false).outcome)

        val ringing = CallLifecycle().ring(110, 0).offer(firstCall, 120, false)
        assertNull(ringing.end(125, false, false, 1).missed)
        val overlapping = ringing.offer(firstCall.copy(number = "+79997654321", createdAtMs = 121), 122, false)
        assertNull(overlapping.end(130, false, false).missed)
    }

    @Test
    fun requiresRingingAndAValidEligibleNumber() {
        assertNull(CallLifecycle().ring(110).end(120, false, false).missed)
        val offered = CallLifecycle().offer(firstCall, 110, false)
        assertNull(offered.end(115, false, false).missed)
        assertNull(offered.ring(120).end(110 + CallLifecycle.MAX_RINGING_MS + 1, false, false).missed)

        val hidden = firstCall.copy(visibility = CallVisibility.HIDDEN)
        assertNull(CallLifecycle().ring(110).offer(hidden, 120, false).end(130, false, false).missed)
    }

    @Test
    fun preservesPendingContactCheckWhenRingingEndsQuickly() {
        val pending = firstCall.copy(visibility = CallVisibility.CHECK_CONTACTS)
        val ringing = CallLifecycle().ring(110).offer(pending, 120, false)
        assertEquals(pending, ringing.end(121, false, false).missed)
    }

    @Test
    fun unidentifiedRingingDoesNotCreateAHistoryToken() {
        val ringing = CallLifecycle().ring(110)
        val hidden = firstCall.copy(visibility = CallVisibility.HIDDEN)
        val identified = ringing.offer(hidden, 120, false)
        val ended = identified.end(130, false, false)

        assertNull(ringing.historyToken)
        assertEquals(CallOutcome.MISSED, ended.outcome)
        assertNull(ended.missed)
    }

    @Test
    fun aSecondCallDoesNotReuseTheFirstHistoryToken() {
        val ringing = CallLifecycle().ring(110).offer(firstCall, 115, false).copy(historyToken = "first")
        val duplicate = ringing.offer(firstCall, 116, false)
        val next = ringing.offer(firstCall.copy(createdAtMs = 117), 118, false)

        assertEquals("first", duplicate.historyToken)
        assertNull(next.historyToken)
    }

    @Test
    fun aRingingCallWithoutANumberStillHasAnOutcome() {
        val ringing = CallLifecycle().ring(110)
        val ended = ringing.end(120, true, false)

        assertEquals(CallOutcome.ANSWERED, ended.outcome)
        assertNull(ended.missed)
    }
}

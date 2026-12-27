package com.example.mymatchapp

import com.example.mymatchapp.data.social.Ring
import com.example.mymatchapp.ui.call.endMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class CallStatusTest {
    private val pending = Ring("room", 1, 2, "1970-01-01T00:00:45Z")

    @Test fun noDeliveryIsNotAnUnansweredCall() {
        assertEquals("#${R.string.call_unreachable}", pending.endMessage(45_000))
    }

    @Test fun confirmedCallUsesServerDeadline() {
        val ringing = pending.copy(ringing = true)
        assertEquals("#${R.string.call_declined}", ringing.endMessage(44_999))
        assertEquals("#${R.string.call_no_answer}", ringing.endMessage(45_000))
    }
}

package com.example.mymatchapp

import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.ui.chat.CelebrationTracker
import org.junit.Assert.*
import org.junit.Test

class CelebrationTrackerTest {
    @Test fun historyReconnectAndBothDirections() {
        val tracker = CelebrationTracker()
        val sent = DirectMessage(1, 1, 2, "sun", kind = DirectMessage.COMPLIMENT)
        val received = sent.copy(id = 2, sender = 2, recipient = 1)
        val page = listOf(received.copy(id = 3, readAt = "read"), received, sent)
        assertEquals(listOf(2L), tracker.collect(page, 2).map { it.messageId })
        assertTrue(tracker.collect(page, 2).isEmpty())
        val latest = listOf(received.copy(id = 6, kind = DirectMessage.GIFT),
            sent.copy(id = 5, kind = DirectMessage.GIFT), sent.copy(id = 4, body = "fun")) + page
        val fresh = tracker.collect(latest, 2)
        assertEquals(listOf(4L, 6L), fresh.map { it.messageId })
        assertTrue(fresh.first().mine && fresh.first().compliment)
        assertFalse(fresh.last().compliment)
        assertTrue(tracker.collect(latest, 2).isEmpty())
    }
}

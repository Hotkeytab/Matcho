package com.example.mymatchapp

import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.data.social.parseInstant
import com.example.mymatchapp.ui.chat.remainingActionTime
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import com.example.mymatchapp.data.social.Draft
import com.example.mymatchapp.data.social.MessageStore

class MessageActionsTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun clearPreservesLaterDraftsOtherThreadsAndOtherAccounts() {
        val store = MessageStore(folder.root)
        val draft = Draft(DirectMessage.TEXT, "Salut")
        val old = store.add(1, 2, draft)
        val other = store.add(1, 3, draft)
        val later = store.add(1, 2, draft)
        val separate = store.add(4, 2, draft)
        store.removeThrough(1, 2, old.sequence)
        assertEquals(listOf(other, later), store.list(1))
        assertEquals(listOf(separate), store.list(4))
    }

    private val sent = "2026-12-17T17:00:00.012Z"
    private val start = requireNotNull(parseInstant(sent))
    private val message = DirectMessage(42, 1, 2, "Salut", sentAt = sent, editedAt = "2026-12-17T17:59:59Z")

    @Test fun onlyServerTimeAndElapsedDurationDriveTheMenu() {
        var elapsed = 500L
        val clock = com.example.mymatchapp.data.api.ServerClock { elapsed }
        assertEquals(null, clock.now())
        clock.update(start)
        elapsed += 3_599_999L
        clock.update(start - 1)
        assertEquals(1L, remainingActionTime(message, 1, clock.now()!!))
        elapsed++
        assertEquals(0L, remainingActionTime(message, 1, clock.now()!!))
    }

    @Test fun initialTimeIsAuthoritative() {
        assertEquals(1L, remainingActionTime(message, 1, start + 3_599_999))
        assertEquals(0L, remainingActionTime(message, 1, start + 3_600_000))
        assertEquals(0L, remainingActionTime(message, 1, start + 3_600_001))
    }

    @Test fun onlyConfirmedOutgoingMessagesWithTimestamp() {
        assertEquals(0L, remainingActionTime(message, 2, start))
        assertEquals(0L, remainingActionTime(message.copy(id = -1), 1, start))
        assertEquals(0L, remainingActionTime(message.copy(sentAt = null), 1, start))
    }
}

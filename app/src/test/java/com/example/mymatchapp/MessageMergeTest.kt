package com.example.mymatchapp

import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.ui.chat.ChatItem
import com.example.mymatchapp.ui.chat.mergeMessages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fusion de l'historique, des pages anciennes et des envois en attente : ni doublon ni désordre. */
class MessageMergeTest {

    private fun msg(id: Long, clientId: String? = null) =
        DirectMessage(id = id, sender = 1, recipient = 2, body = "m$id", clientId = clientId)

    @Test fun serverPagesAreDeduplicatedAndSortedNewestFirst() {
        val current = listOf(ChatItem(msg(5)), ChatItem(msg(3)))
        val merged = mergeMessages(emptyList(), listOf(msg(4), msg(3), msg(2)), current)
        assertEquals(listOf(5L, 4L, 3L, 2L), merged.map { it.message.id })
    }

    @Test fun acknowledgedPendingIsReplacedByServerCopy() {
        val pending = ChatItem(msg(-7, clientId = "abc"), pending = true)
        val merged = mergeMessages(listOf(pending), listOf(msg(9, clientId = "abc")), emptyList())
        assertEquals(listOf(9L), merged.map { it.message.id })
    }

    @Test fun unacknowledgedPendingStaysOnTopInOrder() {
        val local = listOf(ChatItem(msg(-2, "b"), pending = true), ChatItem(msg(-1, "a"), failed = true))
        val merged = mergeMessages(local, listOf(msg(3)), emptyList())
        assertEquals(listOf(-2L, -1L, 3L), merged.map { it.message.id })
        assertTrue(merged[1].failed)
    }

    @Test fun olderPageAfterLocateKeepsExistingItems() {
        val current = (60L downTo 11L).map { ChatItem(msg(it)) }
        val merged = mergeMessages(emptyList(), (10L downTo 1L).map { msg(it) }, current)
        assertEquals(60, merged.size)
        assertEquals(merged.map { it.message.id }.sortedDescending(), merged.map { it.message.id })
    }
}

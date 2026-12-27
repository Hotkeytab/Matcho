package com.example.mymatchapp

import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.ui.chat.ChatItem
import com.example.mymatchapp.ui.chat.mergeMessages
import com.example.mymatchapp.ui.chat.trimNewest
import com.example.mymatchapp.ui.chat.trimOldest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fenêtre mémoire de la conversation : bornée, rechargeable à l'identique, sans perte ni doublon. */
class MessageWindowTest {

    private fun item(id: Long) = ChatItem(DirectMessage(id = id, sender = 1, recipient = 2, body = "m$id"))
    private fun range(from: Long, to: Long) = (to downTo from).map(::item)

    /** Simule GET /api/messages/{peer}?before= : 50 messages strictement plus anciens, du plus récent au plus ancien. */
    private fun history(all: List<Long>, before: Long) =
        all.filter { it < before }.sortedDescending().take(50).map { DirectMessage(it, 1, 2, "m$it") }

    @Test fun smallWindowIsUntouched() {
        val items = range(1, 300)
        val (kept, cursors) = trimNewest(items, 300, 50)
        assertEquals(items, kept)
        assertTrue(cursors.isEmpty())
    }

    @Test fun scrollingUpDropsNewestByPagesAndKeepsPending() {
        val pending = ChatItem(DirectMessage(-1, 1, 2, "en attente"), pending = true)
        val items = listOf(pending) + range(1, 420)
        val (kept, cursors) = trimNewest(items, 300, 50)
        // 420 messages : blocs 371..420, 321..370 puis 271..320 retirés, il en reste 270 (≤ 300).
        assertEquals(270, kept.count { it.message.id > 0 })
        assertEquals(listOf(421L, 371L, 321L), cursors)
        assertTrue(kept.contains(pending))
        assertEquals(270L, kept.filter { it.message.id > 0 }.maxOf { it.message.id })
    }

    @Test fun reloadingNewerRestoresExactlyTheDroppedPages() {
        val all = (1L..420L).toList()
        val (window, cursors) = trimNewest(range(1, 420), 300, 50)
        var items = window
        val stack = ArrayDeque(cursors)
        // Redescente : le dernier curseur empilé est le bloc le plus proche de la fenêtre.
        while (stack.isNotEmpty()) {
            val page = history(all, stack.removeLast())
            items = trimOldest(mergeMessages(emptyList(), page, items), 300).first
        }
        val ids = items.map { it.message.id }
        assertEquals((420L downTo 121L).toList(), ids) // les 300 plus récents, sans trou ni doublon
    }

    @Test fun targetMessageIsNeverDropped() {
        val (kept, _) = trimNewest(range(1, 400), 300, 50, keep = 390)
        assertTrue(kept.any { it.message.id == 390L })
    }

    @Test fun scrollingDownDropsOldest() {
        val (kept, trimmed) = trimOldest(range(1, 350), 300)
        assertTrue(trimmed)
        assertEquals(51L, kept.minOf { it.message.id })
        assertFalse(trimOldest(range(1, 10), 300).second)
    }
}

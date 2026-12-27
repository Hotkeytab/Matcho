package com.example.mymatchapp

import com.example.mymatchapp.data.api.ApiException
import com.example.mymatchapp.data.social.Notice
import com.example.mymatchapp.data.social.QueuedReaction
import com.example.mymatchapp.data.social.Reaction
import com.example.mymatchapp.data.social.ReactionNotice
import com.example.mymatchapp.data.social.ReactionStore
import com.example.mymatchapp.data.social.effectiveReactions
import com.example.mymatchapp.data.social.flushReactions
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class ReactionTest {
    @get:Rule val folder = TemporaryFolder()
    private val love = QueuedReaction(2, 45, "love")

    @Test fun offlineReplacementAndRemovalSurviveRestart() = runTest {
        val store = ReactionStore(folder.root)
        store.put(1, love)
        val remove = love.copy(emoji = "")
        store.put(1, remove)
        assertTrue(store.list(3).isEmpty())
        assertTrue(flushReactions(store, 1, { true }, { throw IOException() }) { _, _ -> fail() })
        val restored = ReactionStore(folder.root)
        val sent = mutableListOf<QueuedReaction>()
        repeat(2) {
            assertFalse(flushReactions(restored, 1, { true }, { sent.add(it) }) { _, failure -> assertNull(failure) })
        }
        assertEquals(listOf(remove), sent)
    }

    @Test fun newerChoiceSurvivesEarlierResponse() = runTest {
        val store = ReactionStore(folder.root)
        store.put(1, love)
        val next = love.copy(emoji = "haha")
        flushReactions(store, 1, { true }, { store.put(1, next) }) { _, _ -> }
        assertEquals(listOf(next), store.list(1))
        assertTrue(flushReactions(store, 1, { true }, { throw ApiException(429) }) { _, _ -> fail() })
        assertFalse(flushReactions(store, 1, { true }, { throw ApiException(403) }) { _, failure -> assertEquals(403, failure) })
        assertTrue(store.list(1).isEmpty())
    }

    @Test fun unavailableStorageFailsExplicitly() {
        val store = ReactionStore(folder.newFile())
        assertThrows(IOException::class.java) { store.put(1, love) }
    }

    @Test fun keepPeerAndValidateNotice() {
        val peer = Reaction(2, "wow")
        val server = listOf(peer, Reaction(1, "love"))
        assertEquals(server, effectiveReactions(server, 1, null))
        assertEquals(listOf(peer), effectiveReactions(server, 1, ""))
        assertEquals(listOf(peer, Reaction(1, "like")), effectiveReactions(server, 1, "like"))
        assertEquals(ReactionNotice(2, 45, "love"), Notice(1, "REACTION", "2:45:love").reaction)
        listOf("0:45:love", "2:-1:love", "2:45:unknown", "2:45").forEach {
            assertNull(Notice(1, "REACTION", it).reaction)
        }
    }
}

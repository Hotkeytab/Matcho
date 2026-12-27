package com.example.mymatchapp

import com.example.mymatchapp.data.api.ApiException
import com.example.mymatchapp.data.social.*
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReplyStoreTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun retryKeepsTargetKeyAndVoice() = runBlocking {
        val store = MessageStore(folder.root)
        val audio = byteArrayOf(1, 2, 3)
        val original = store.add(1, 2, Draft("VOICE", "", audio, replyTo = 19L))
        assertTrue(flushMessages(store, 1, { true }, { throw IOException() }, {}))
        val restored = MessageStore(folder.root)
        val queued = restored.list(1).single()
        assertEquals(original, queued)
        assertEquals(19L, queued.placeholder().replyTo)
        assertArrayEquals(audio, restored.bytes(queued))
        assertFalse(flushMessages(restored, 1, { true }, { it.placeholder().copy(id = 100) }, {}))
        assertTrue(restored.list(1).isEmpty())
    }

    @Test fun fullStorageDoesNotBlockText() = runBlocking {
        val store = MessageStore(folder.root)
        store.add(1, 2, Draft("PHOTO", "", byteArrayOf(1)))
        store.add(1, 2, Draft("TEXT", "bonjour"))
        assertFalse(flushMessages(store, 1, { true }, {
            if (it.kind == "PHOTO") throw ApiException(507)
            it.placeholder().copy(id = 2)
        }, {}))
        assertEquals(507, store.list(1).single().failure)
    }
}

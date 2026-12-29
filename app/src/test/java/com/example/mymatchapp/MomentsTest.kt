package com.example.mymatchapp

import com.example.mymatchapp.data.api.Me
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.ui.astral.dayScene
import com.example.mymatchapp.ui.chat.scenes
import org.junit.Assert.*
import org.junit.Test

class MomentsTest {
    private val message = DirectMessage(1,1,2,"Bonjour")
    @Test fun milestonesComposeAndIgnoreLocalOrWithdrawn() {
        assertTrue(message.scenes().isEmpty())
        assertEquals(listOf(R.string.moments_hundred, R.string.moments_voice),
            message.copy(kind = "VOICE", moment = 6).scenes().map { it.title })
        assertEquals(R.string.moments_first, message.copy(moment = 1).scenes().single().title)
        assertTrue(message.copy(id = -1, moment = 1).scenes().isEmpty())
        assertTrue(message.copy(kind = "WITHDRAWN", moment = 1).scenes().isEmpty())
    }

    @Test fun onlyExactEmoji() {
        assertTrue(message.copy(body = "bonjour ❤️").scenes().isEmpty())
        assertTrue(message.copy(body = "❤️", editedAt = "later").scenes().isEmpty())
        assertEquals("love",message.copy(body = "❤️").scenes().single().mood)
        assertEquals("giggle",message.copy(body = "😂😂😂").scenes().single().mood)
    }

    @Test fun personalDatesAndAbsence() {
        val me = Me(1,"Test")
        fun title(user: Me, previous: Long = 0L) =
            dayScene(user,"2026-12-28",previous,400000000L)?.title
        assertNull(title(me))
        assertEquals(R.string.moments_back,title(me,1))
        assertEquals(R.string.moments_welcome,title(me.copy(joinedOn = "2026-12-28")))
        assertEquals(R.string.moments_anniversary,title(me.copy(joinedOn = "2025-12-28")))
        assertEquals(R.string.moments_birthday,title(me.copy(dateOfBirth = "1999-12-28")))
    }
}

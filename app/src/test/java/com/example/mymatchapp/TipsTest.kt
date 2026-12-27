package com.example.mymatchapp

import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.data.social.InboxItem
import com.example.mymatchapp.data.social.parseInstant
import com.example.mymatchapp.ui.astral.Tip
import com.example.mymatchapp.ui.astral.TipLog
import com.example.mymatchapp.ui.astral.TipTarget
import com.example.mymatchapp.ui.astral.Tips
import org.junit.Assert.*
import org.junit.Test

class TipsTest {
    private val me = 1L
    private val now = parseInstant("2026-12-25T20:00:00Z")!!
    private fun at(hoursAgo: Double) = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.ROOT)
        .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
        .format(java.util.Date(now - (hoursAgo * Tips.HOUR).toLong()))

    private fun item(peer: Long, message: DirectMessage?, unread: Long = 1, muted: Boolean = false, name: String = "Léa") =
        InboxItem(peer, MemberCard(peer, name), message, unread, muted)

    private fun from(peer: Long, hoursAgo: Double, kind: String = DirectMessage.TEXT, body: String = "secret", id: Long = peer * 10) =
        DirectMessage(id, peer, me, body, sentAt = at(hoursAgo), kind = kind)

    @Test fun unansweredAfterOneHourWithoutContent() {
        val tips = Tips.fromInbox(listOf(item(2, from(2, 1.5, body = "mon code 1234"))), me, now, null)
        assertEquals(1, tips.size)
        assertEquals("#${R.string.tip_reply}:Léa", tips[0].text)
        assertFalse(tips[0].text.contains("1234"))
        assertEquals(TipTarget.Chat(2), tips[0].target)
    }

    @Test fun ignoresRecentStaleMutedOpenAnsweredAndWithdrawn() {
        val inbox = listOf(
            item(2, from(2, 0.5)),                                    // trop récent (moins d'une heure)
            item(3, from(3, 24.0 * 8)),                               // conversation terminée
            item(4, from(4, 5.0), muted = true),                      // sourdine
            item(5, from(5, 5.0)),                                    // discussion ouverte
            item(6, DirectMessage(60, me, 6, "salut", sentAt = at(5.0))), // dernier message de moi
            item(7, from(7, 5.0, kind = DirectMessage.WITHDRAWN)),
            item(8, null),
            item(9, from(9, 5.0), name = ""),
        )
        assertTrue(Tips.fromInbox(inbox, me, now, openPeer = 5).isEmpty())
    }

    @Test fun freshUnreadGiftNamesTheGift() {
        val tips = Tips.fromInbox(listOf(item(2, from(2, .5, DirectMessage.GIFT, "rose"))), me, now, null)
        assertEquals("#${R.string.tip_gift_received}:Léa:#${R.string.tip_gift_rose}", tips.single().text)
        assertEquals(Tips.GIFT, tips.single().priority)
        // Cadeau déjà lu : plus de nouvelle, et trop récent pour un rappel.
        assertTrue(Tips.fromInbox(listOf(item(2, from(2, .5, DirectMessage.GIFT, "rose"), unread = 0)), me, now, null).isEmpty())
    }

    @Test fun pickRespectsPriorityGapCapAndSeen() {
        val reply = Tip("reply:1", "r", "think", TipTarget.Chat(2), Tips.REPLY)
        val match = Tips.match(3, "Sam")
        val bed = Tips.bed(1)
        assertEquals(match, Tips.pick(listOf(reply, match), emptySet(), 0, 0, now))
        assertEquals(reply, Tips.pick(listOf(reply, match), setOf(match.key), 0, 0, now))
        assertNull(Tips.pick(listOf(reply), emptySet(), now - 60_000, 0, now))
        assertNull(Tips.pick(listOf(reply), emptySet(), 0, Tips.DAILY, now))
        // Le coucher passe malgré l'écart et le plafond, mais une seule fois par jour.
        assertEquals(bed, Tips.pick(listOf(reply, bed), emptySet(), now - 60_000, Tips.DAILY, now))
        assertNull(Tips.pick(listOf(bed), setOf(bed.key), now - 60_000, Tips.DAILY, now))
    }

    @Test fun bedtimeAndNightFollowThePhoneClock() {
        assertFalse(Tips.bedtime(23, 29))
        assertTrue(Tips.bedtime(23, 30))
        assertTrue(Tips.night(0)); assertTrue(Tips.night(5)); assertFalse(Tips.night(6)); assertFalse(Tips.night(23))
    }

    @Test fun logRemembersKeysAndCountsPerDayExceptBedtime() {
        val log = TipLog(FakePrefs(), 1)
        log.record(Tips.match(3, "Sam"), now, 100)
        log.record(Tips.bed(100), now + 5, 100)
        assertEquals(setOf("match:3", "bed:100"), log.seen)
        assertEquals(1, log.today(100))
        assertEquals(now, log.lastShown)
        assertEquals(0, log.today(101))
        repeat(250) { log.record(Tip("k$it", "", "", TipTarget.None, 1), now, 101) }
        assertEquals(200, log.seen.size)
        assertTrue("k249" in log.seen && "k0" !in log.seen)
    }
}


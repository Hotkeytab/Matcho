package com.example.mymatchapp

import com.example.mymatchapp.ui.astral.Horoscope
import com.example.mymatchapp.ui.astral.Kinship
import com.example.mymatchapp.ui.astral.TipTarget
import com.example.mymatchapp.ui.astral.Tips
import com.example.mymatchapp.ui.astral.moodSeconds
import com.example.mymatchapp.ui.astral.poseAt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mascotte vivante (26/12/2026) : horoscope local, ressemblance des profils, accueil, idées et nouvelles poses. */
class LivelyCompanionTest {
    @Test fun horoscopeIsStablePerSignAndDayAndVaries() {
        val date = 2026_360L
        assertEquals(Horoscope.text(8, date), Horoscope.text(8, date))
        assertTrue(Horoscope.text(8, date).startsWith("#${R.string.horo_line}:♐:#${R.string.sign_8}:"))
        (0..11).forEach { sign -> (0L..30L).forEach { d -> assertTrue(Horoscope.luck(sign, date + d) in 1..5) } }
        val week = (0L..6L).map { Horoscope.text(8, date + it) }.toSet()
        assertTrue("le texte change selon les jours", week.size > 3)
        assertNotEquals(Horoscope.text(0, date), Horoscope.text(1, date))
        assertEquals("horo:$date", Horoscope.tip(8, date).key)
    }

    @Test fun compatibleSignsFollowElements() {
        // Bélier (feu) et Lion (feu), Bélier et Gémeaux (air), Taureau (terre) et Cancer (eau).
        assertTrue(Kinship.signs(0, 4)); assertTrue(Kinship.signs(0, 2)); assertTrue(Kinship.signs(1, 3))
        // Bélier (feu) et Cancer (eau), Taureau (terre) et Gémeaux (air) : non.
        assertFalse(Kinship.signs(0, 3)); assertFalse(Kinship.signs(1, 2))
    }

    @Test fun bioWordsIgnoreAccentsPluralsAndSmallWords() {
        assertEquals(setOf("voyage", "musique"), Kinship.words("J'adore les Voyages et la MUSIQUE"))
        assertTrue(Kinship.words("  ").isEmpty())
        assertTrue(Kinship.words("Café") .contains("cafe"))
    }

    @Test fun scoreCountsOnePointPerCriterion() {
        val me = Kinship.Side(sign = 0, bio = "voyage et cuisine", age = 26, country = "FR", intent = "Sérieux")
        val twin = Kinship.Side(sign = 4, bio = "fan de cuisine", age = 28, country = "fr", intent = "sérieux")
        assertEquals(4, Kinship.score(me, twin))
        val far = Kinship.Side(sign = 3, bio = "football", age = 40, country = "BE", intent = "Amitié")
        assertEquals(0, Kinship.score(me, far))
        // Signe public inconnu (mascotte masquée) : le critère ne compte pas.
        assertEquals(3, Kinship.score(me, twin.copy(sign = null)))
        assertTrue(Kinship.score(me, twin) >= Kinship.THRESHOLD)
    }

    @Test fun welcomeDependsOnTimeOfDayAndFirstOpen() {
        assertEquals("#${R.string.tip_welcome_morning}:maher", Tips.welcome("maher", 8, true, 1).text)
        assertEquals("#${R.string.tip_welcome_evening}:maher", Tips.welcome("maher", 20, true, 1).text)
        assertEquals("#${R.string.tip_welcome_again}:maher", Tips.welcome("maher", 20, false, 1).text)
        assertEquals("#${R.string.tip_welcome_day_anon}", Tips.welcome("", 14, true, 1).text)
        assertTrue(Tips.uncounted(Tips.welcome("a", 9, true, 1).priority))
    }

    @Test fun ideasComeFromRealStateOncePerDay() {
        val ideas = Tips.ideas(7, bioMissing = true, photoMissing = false, online = listOf("Léa"), gift = 2L to "Léa")
        assertEquals(listOf("idea:bio:7", "idea:online:7", "idea:gift:7"), ideas.map { it.key })
        assertEquals(TipTarget.Tab(3), ideas[0].target)
        assertEquals("#${R.string.tip_idea_online_one}:Léa", ideas[1].text)
        assertEquals(TipTarget.Chat(2), ideas[2].target)
        assertEquals("#${R.plurals.tip_idea_online_many}:3",
            Tips.ideas(7, false, false, listOf("a", "b", "c"), null).single().text)
        assertTrue(Tips.ideas(7, false, false, emptyList(), null).isEmpty())
    }

    @Test fun reminderAfterOneHourAndModerateDailyCap() {
        assertEquals(Tips.HOUR, Tips.UNANSWERED)
        assertEquals(8, Tips.DAILY)
    }

    @Test fun newMoodsMoveAndLastLonger() {
        listOf("dance", "boogie", "boss", "dream", "hello").forEach { mood ->
            assertTrue(moodSeconds(mood) > moodSeconds("like"))
            val rest = poseAt(3f, mood, 0f)
            val mid = poseAt(3f, mood, .37f)
            assertNotEquals("$mood doit bouger", rest, mid)
            // Toutes les poses reviennent au repos à la fin.
            assertEquals(poseAt(3f, mood, 1f).tilt, poseAt(3f, mood, 0f).tilt, 0.01f)
        }
    }
}

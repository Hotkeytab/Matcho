package com.example.mymatchapp

import com.example.mymatchapp.data.api.*
import com.example.mymatchapp.ui.matching.swipeChoice
import com.example.mymatchapp.ui.matching.distanceLabel
import com.example.mymatchapp.ui.matching.nearestStep
import com.example.mymatchapp.ui.matching.RADIUS_STEPS
import com.example.mymatchapp.data.social.AlertLedger
import com.example.mymatchapp.data.social.FriendGraph
import org.junit.Assert.*
import org.junit.Test

class DiscoveryTest {
    @Test fun exactCodeOnly() {
        assertEquals("ACDE2345JKLM", contactCode("acde-2345 jklm"))
        for (invalid in listOf("Alice", "123", "ACDE2345JKLMX", "acde_2345jklm", "u@example.org", ""))
            assertNull(contactCode(invalid))
    }

    @Test fun partialSwipesDoNotChoose() {
        assertNull(swipeChoice(27f, 100))
        assertNull(swipeChoice(-21f, 100))
        assertNull(swipeChoice(Float.NaN, 100))
        assertEquals(Choice.PASS, swipeChoice(-40f, 100))
        assertEquals(Choice.LIKE, swipeChoice(40f, 100))
    }

    @Test fun distanceIsApproximateAndOptional() {
        assertNull(distanceLabel(null))
        assertNull(distanceLabel(0))
        // Sans Android, AppText renvoie « #ressource:arguments » : on vérifie le texte choisi et la valeur.
        assertEquals("#${R.string.distance_under_2}", distanceLabel(2))
        assertEquals("#${R.string.distance_km}:17", distanceLabel(17))
        assertEquals(5, RADIUS_STEPS.first())
        assertEquals(200, RADIUS_STEPS.last())
        assertEquals(50, nearestStep(50))
        assertEquals(75, nearestStep(70))
        assertEquals(200, nearestStep(500))
        // Ancienne réponse serveur sans le champ : pas de distance.
        val card = ApiJson.decodeFromString(DatingCard.serializer(), """{"id":1,"username":"a"}""")
        assertNull(card.distance)
        assertEquals(Place(true, 30), ApiJson.decodeFromString(Place.serializer(), """{"located":true,"radius":30}"""))
    }

    @Test fun ledgerOnlyMovesForward() {
        val ledger = AlertLedger.InMemory()
        ledger.setLastMessage(1, 40)
        ledger.setLastMessage(1, 12)
        assertEquals(40, ledger.lastMessage(1))
        assertEquals(0, ledger.lastMessage(2))
        assertNull(ledger.graph(1))
        ledger.setGraph(1, FriendGraph(incoming = listOf(3)))
        assertEquals(listOf(3L), ledger.graph(1)?.incoming)
    }
}

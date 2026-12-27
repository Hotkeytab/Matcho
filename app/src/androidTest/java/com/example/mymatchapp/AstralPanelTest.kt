package com.example.mymatchapp

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.example.mymatchapp.ui.astral.*
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.data.social.InboxItem

class AstralPanelTest {
    @get:Rule val compose = createComposeRule()

    @Test fun greetsOwnPhoto() {
        lateinit var session: AstralSession
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val scope = rememberCoroutineScope()
            session = remember {
                AstralSession(scope,{ _,_ -> error("Hors ligne") }) {
                    Sky(Journey(day=1, mode=2, hatched=true),1,0,5000,emptyMap())
                }
            }
            LaunchedEffect(Unit) { session.act("visit") }
            CompositionLocalProvider(LocalSky provides session) {
                if (session.sky != null) Box { PhotoGreeting() }
            }
        }
        compose.waitUntil(3000) {
            compose.mainClock.advanceTimeBy(50)
            compose.onAllNodesWithContentDescription("Bisous du compagnon").fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle { assertTrue(session.onPhoto) }
        compose.mainClock.advanceTimeBy(1900)
        compose.runOnIdle { assertFalse(session.onPhoto) }
    }

    @Test fun bubbleReactsToTabsDragTapAndMessages() {
        var tab by mutableIntStateOf(0)
        var unread by mutableIntStateOf(0)
        lateinit var session: AstralSession
        compose.setContent {
            val scope = rememberCoroutineScope()
            session = remember {
                AstralSession(scope,{ _,_ -> error("Hors ligne") }) {
                    Sky(Journey(day=1, mode=2, hatched=true),1,0,5000,emptyMap())
                }
            }
            LaunchedEffect(Unit) { session.act("visit") }
            MyMatchappTheme { AstralDock(session, -1L, unread, tab, welcome = false, clock = { noon() }) }
        }
        val pet = compose.onNodeWithContentDescription("Mon compagnon")
        pet.assertWidthIsEqualTo(60.dp).assertHeightIsEqualTo(60.dp)
        // Chaque changement d'écran tire une animation au hasard, jamais deux fois la même d'affilée ;
        // la course part dans le sens du changement.
        val forward = setOf("right", "wow", "haha", "love", "like", "care")
        val backward = setOf("left", "wow", "haha", "love", "like", "care")
        var first = ""
        // Horloge pilotée : l'animation tirée (1,65 s) ne doit pas se terminer avant la vérification.
        compose.mainClock.autoAdvance = false
        compose.runOnIdle { session.react("love"); tab = 2 }
        compose.mainClock.advanceTimeBy(50)
        compose.runOnIdle { first = session.mood; assertTrue(first, first in forward); tab = 0 }
        compose.mainClock.advanceTimeBy(50)
        compose.runOnIdle { assertTrue("humeur='${session.mood}'", session.mood in backward); assertNotEquals(first, session.mood) }
        compose.mainClock.advanceTimeBy(3000)
        compose.mainClock.autoAdvance = true
        pet.performTouchInput { swipeLeft() }
        compose.runOnIdle { assertFalse(session.panel); assertEquals("land",session.mood) }
        // Toucher la mascotte la fait réagir sans ouvrir de panneau.
        pet.performClick()
        compose.runOnIdle { assertFalse(session.panel); assertEquals("like",session.mood); unread = 2 }
        // Nouveau message : saut de joie et pastille façon bulle de discussion.
        compose.runOnIdle { assertEquals("mail",session.mood) }
        compose.onNodeWithContentDescription("Mon compagnon, 2 messages non lus").assertIsDisplayed()
            .assertWidthIsEqualTo(60.dp)
        compose.onNodeWithText("2", useUnmergedTree = true).assertExists()
        compose.runOnIdle { unread = 0 }
        compose.onNodeWithText("2", useUnmergedTree = true).assertDoesNotExist()
    }

    private fun noon(hour: Int = 14, minute: Int = 0): Calendar =
        Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 25, hour, minute, 0) }

    @Test fun thoughtBubbleTipsThenBedtimeAndSleep() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences(TipSettings.FILE, 0).edit().clear().commit()
        var hour by mutableIntStateOf(14)
        var minute by mutableIntStateOf(0)
        val opened = mutableListOf<TipTarget>()
        val sent = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(noon().timeInMillis - 30 * 60_000L))
        val inbox = listOf(InboxItem(2, MemberCard(2, "Léa"),
            DirectMessage(20, 2, 77, "rose", sentAt = sent, kind = DirectMessage.GIFT), unread = 1))
        lateinit var session: AstralSession
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val scope = rememberCoroutineScope()
            session = remember {
                AstralSession(scope,{ _,_ -> error("Hors ligne") }) {
                    Sky(Journey(day=1, mode=2, hatched=true),1,0,5000,emptyMap())
                }
            }
            LaunchedEffect(Unit) { session.act("visit") }
            MyMatchappTheme { AstralDock(session, 77L, 1, 0, inbox = inbox, onTip = { opened += it },
                welcome = false, clock = { noon(hour, minute) }) }
        }
        val gift = "Léa t’a envoyé une rose 🌹"
        compose.waitUntil(5000) {
            compose.mainClock.advanceTimeBy(100)
            compose.onAllNodesWithText(gift).fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle { assertEquals("mail", session.mood) }
        // Toucher la bulle ouvre la discussion et la referme.
        compose.onNodeWithText(gift).performClick()
        compose.mainClock.advanceTimeBy(1000)
        compose.runOnIdle { assertEquals(listOf<TipTarget>(TipTarget.Chat(2)), opened) }
        compose.onAllNodesWithText(gift).assertCountEquals(0)
        // Une même pensée n'est pas répétée.
        compose.mainClock.advanceTimeBy(20_000)
        compose.onAllNodesWithText(gift).assertCountEquals(0)
        // 23 h 45 : rappel du coucher malgré l'écart de dix minutes, puis la mascotte s'endort.
        hour = 23; minute = 45
        val bed = "Il se fait tard… c’est peut-être l’heure de dormir 🌙"
        compose.waitUntil(5000) {
            compose.mainClock.advanceTimeBy(200)
            compose.onAllNodesWithText(bed).fetchSemanticsNodes().isNotEmpty()
        }
        compose.mainClock.advanceTimeBy(Tips.SHOWN + 6000)
        compose.onAllNodesWithText(bed).assertCountEquals(0)
        // Elle ne s'endort qu'après 5 min sans contact, même à l'heure du coucher.
        compose.onNodeWithContentDescription("Mon compagnon, 1 message non lu")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        repeat(32) { compose.mainClock.advanceTimeBy(10_000) }
        compose.onNodeWithContentDescription("Mon compagnon, 1 message non lu")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Endormi"))
        // Le matin, elle se réveille.
        hour = 7; minute = 0
        compose.mainClock.advanceTimeBy(6000)
        compose.onNodeWithContentDescription("Mon compagnon, 1 message non lu")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    @Test fun gesturesWritingAndAmbience() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences(TipSettings.FILE, 0)
        prefs.edit().clear().commit()
        TipSettings.setWeather(prefs, true)
        val opened = mutableListOf<TipTarget>()
        lateinit var session: AstralSession
        compose.mainClock.autoAdvance = false
        fun step(ms: Long = 50) { compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }
        compose.setContent {
            val scope = rememberCoroutineScope()
            session = remember {
                AstralSession(scope,{ _,_ -> error("Hors ligne") }) {
                    Sky(Journey(day=1, mode=2, hatched=true),1,0,5000,emptyMap())
                }
            }
            LaunchedEffect(Unit) { session.act("visit") }
            MyMatchappTheme {
                Box(Modifier.fillMaxSize().dimPetOnScroll(session)) {
                    AstralDock(session, 78L, 0, 0, onTip = { opened += it }, welcome = false, clock = { noon() },
                        forecast = { WeatherReading("48.9,2.4", Weather.Rain, 0L, 0L, null, null) })
                }
            }
        }
        // Météo (pluie) et saison (25 décembre) : parapluie et bonnet de Noël, conseil du jour.
        compose.waitUntil(5000) { compose.mainClock.advanceTimeBy(100); session.wearing == setOf(Props.UMBRELLA, Props.SANTA) }
        val rain = "Il pleut dehors, pense au parapluie ☔"
        compose.waitUntil(8000) { compose.mainClock.advanceTimeBy(200); compose.onAllNodesWithText(rain).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(rain).performClick()
        step(300)
        compose.runOnIdle { assertEquals(listOf<TipTarget>(TipTarget.None), opened) }
        step(2000)

        // Écrire : carnet pendant la frappe, avion en papier à l'envoi.
        compose.runOnIdle { session.typed() }
        step()
        compose.runOnIdle { assertEquals("write", session.shown) }
        compose.runOnIdle { session.sent() }
        step()
        compose.runOnIdle { assertEquals("plane", session.shown) }
        step(2500)
        compose.runOnIdle { assertNotEquals("write", session.shown) }

        // Chatouilles : allers-retours rapides, la mascotte ne bouge pas, rit, souffle puis des cœurs.
        val pet = compose.onNodeWithContentDescription("Mon compagnon")
        val before = pet.fetchSemanticsNode().boundsInRoot
        pet.performTouchInput {
            down(center)
            repeat(8) { moveBy(Offset(if (it % 2 == 0) 40f else -40f, 0f), delayMillis = 60) }
        }
        step()
        compose.runOnIdle { assertTrue(session.shown, session.shown in listOf("tickle", "giggle")) }
        pet.performTouchInput { up() }
        step()
        compose.runOnIdle { assertEquals("pant", session.shown) }
        step(1800)
        compose.runOnIdle { assertEquals("love", session.shown) }
        assertEquals(before, pet.fetchSemanticsNode().boundsInRoot)
        step(2500)

        // Caresse : doigt posé sans bouger, ronron, puis cœurs au lever du doigt.
        pet.performTouchInput { down(center) }
        step(900)
        compose.runOnIdle { assertEquals("purr", session.shown) }
        pet.performTouchInput { up() }
        step()
        compose.runOnIdle { assertEquals("love", session.shown) }
        step(2500)

        // Doigt maintenu ailleurs sur l'écran : elle le suit du regard, puis revient.
        // Le doigt tremble un peu à la verticale avant de se poser : pas de défilement, pas d'effacement.
        compose.onRoot().performTouchInput { down(Offset(40f, centerY)); moveBy(Offset(0f, 30f)) }
        step(700)
        compose.runOnIdle {
            assertNotNull(session.finger)
            assertFalse(session.reading)
            assertTrue(session.looking < -.2f)
        }
        compose.onRoot().performTouchInput { up() }
        step(1500)
        compose.runOnIdle { assertNull(session.finger) }
        // Doigt qui glisse tout de suite (défilement) : elle le suit aussi, sans s'effacer.
        compose.onRoot().performTouchInput { down(Offset(40f, centerY)); moveBy(Offset(0f, 120f)); moveBy(Offset(0f, 120f)) }
        step(100)
        compose.runOnIdle {
            assertNotNull(session.finger)
            assertFalse(session.reading)
        }
        // Doigt en haut à droite : regard vers la droite (symétrique du côté gauche).
        compose.onRoot().performTouchInput { moveTo(Offset(right - 1f, top + 10f)) }
        step(700)
        compose.runOnIdle { assertTrue(session.looking > .2f) }
        compose.onRoot().performTouchInput { up() }
        step(1500)
        compose.runOnIdle {
            assertNull(session.finger)
            assertTrue(session.looking.isNaN())
        }
    }

    @Test fun welcomeDoorBubbleCloseAndInvitations() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences(TipSettings.FILE, 0).edit().clear().commit()
        lateinit var session: AstralSession
        compose.mainClock.autoAdvance = false
        fun step(ms: Long = 100) { compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }
        compose.setContent {
            val scope = rememberCoroutineScope()
            session = remember {
                AstralSession(scope,{ _,_ -> error("Hors ligne") }) {
                    Sky(Journey(day=1, mode=2, hatched=true),1,0,5000,emptyMap())
                }
            }
            LaunchedEffect(Unit) { session.act("visit") }
            MyMatchappTheme { AstralDock(session, 79L, 0, 0, name = "Léa", clock = { noon(19) }) }
        }
        // Première ouverture du jour, le soir : sortie de la porte, salut, puis message du soir.
        val evening = "Salut Léa ! J’espère que ta journée s’est bien passée 🌙"
        var waved = false
        val moods = mutableListOf<String>()
        try { compose.waitUntil(8000) {
            compose.mainClock.advanceTimeBy(100)
            if (session.mood == "hello") waved = true
            if (moods.lastOrNull() != session.mood) moods += session.mood
            compose.onAllNodesWithText(evening).fetchSemanticsNodes().isNotEmpty()
        } } catch (e: Throwable) {
            val texts = compose.onAllNodes(hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
                .map { node -> node.config.firstOrNull { it.key == SemanticsProperties.Text }?.value.toString() }
            throw AssertionError("moods=$moods sky=${session.sky != null} said=${session.said} texts=$texts", e)
        }
        assertTrue("salut avant la bulle", waved)
        // Le ✕ ferme la bulle (éclatement en nuage de rêve).
        compose.onNodeWithContentDescription("Fermer la bulle").performClick()
        step(1000)
        compose.onAllNodesWithText(evening).assertCountEquals(0)
        // Invitation refusée : lunettes de parrain ; acceptée : regard rêveur et belle histoire.
        compose.runOnIdle { session.invitation(false, "Nora") }
        step()
        compose.runOnIdle { assertTrue(Props.SHADES in session.extra); assertEquals("boss", session.mood) }
        compose.onNodeWithText("Pas de souci, au suivant 😎").assertExists()
        step(5000)
        compose.runOnIdle { assertFalse(Props.SHADES in session.extra); session.invitation(true, "Nora") }
        step()
        compose.runOnIdle { assertEquals("dream", session.mood) }
        compose.onNodeWithText("Nora et toi… je sens une belle histoire arriver 💞").assertExists()
    }

    @Test fun settingsOnlyAndRecoverLostAnswer() {
        var current = Journey(day=20460, revision=1, sign=4, hatched=true)
        var calls = 0
        lateinit var session: AstralSession
        compose.setContent {
            val scope = rememberCoroutineScope()
            session = remember {
                AstralSession(scope,{ _,_ -> error("Aucun réseau") }) { cmd ->
                    if (cmd.op!="visit") assertEquals(current.revision,cmd.revision)
                    when (cmd.op) {
                        "hidden" -> {
                            calls++
                            current = current.copy(hidden = cmd.value == "1", revision = 2)
                            throw IOException("Réponse perdue")
                        }
                        "visit" -> Unit
                        else -> error(cmd.op)
                    }
                    Sky(current,1,0,5000,emptyMap())
                }
            }
            LaunchedEffect(Unit) { session.act("visit") }
            MyMatchappTheme { AstralPanel(session) }
        }
        compose.onNodeWithText("Mon compagnon").assertExists()
        listOf("Voyages","Objets","Succès","XP","Niveau","cristaux").forEach {
            compose.onAllNodesWithText(it, substring = true).assertCountEquals(0)
        }
        compose.onNode(hasText("Masquer le compagnon", substring = true)).performScrollTo()
        compose.onAllNodes(isToggleable()).onFirst().performClick()
        compose.waitUntil(3000) { session.error != null }
        compose.runOnIdle {
            assertEquals(1,calls)
            assertTrue(session.sky?.state?.hidden == true)
            assertTrue(session.error?.contains("resynchronisés")==true)
        }
    }
}

package com.example.mymatchapp

import androidx.compose.ui.geometry.Offset
import com.example.mymatchapp.ui.chat.*
import org.junit.Assert.*
import org.junit.Test

class DuoTest {
    @Test fun eachSignHasItsOwnReaction() {
        assertEquals(12, (0..11).map(::personality).distinct().size)
        assertEquals(setOf("hug","rose","tease","miss","coffee","tickle"),PetAction.entries.map { it.code }.toSet())
    }

    @Test fun invitationsRoundTrip() {
        for (game in DuoGame.entries.filter { it.auto }) for (seed in listOf(0, 7, 999))
            assertEquals(game to seed, DuoGame.parse(game.invitation(seed)))
        for (bad in listOf("hug", "play-chess-1", "play-ball-1000", "play-ball-x", "play-ball", "play-ball-1-2", "play-rps-4"))
            assertNull(DuoGame.parse(bad))
        // Mêmes codes que le serveur (PetGestures.GAME).
        assertEquals(setOf("ball","pong","rope","bubbles","frisbee","snow","hide","cake","stars","mirror"),
            DuoGame.entries.filter { it.auto }.map { it.code }.toSet())
        // Duels du serveur (PetGestures.ROUNDS).
        assertEquals(setOf("rps","penalty","candy","hide","snow","wave","arm"),
            DuoGame.entries.filter { it.interactive }.map { it.code }.toSet())
    }

    @Test fun rpsUsesTheChosenHands() {
        for (a in 0..2) for (b in 0..2) {
            val mine = duelPlay(DuoGame.Rps, a, b, started = true)
            assertEquals(a, mine.move(true)); assertEquals(b, mine.move(false))
            assertEquals(-mine.duelOutcome(true), mine.duelOutcome(false))
            assertEquals(a == b, mine.duelOutcome(true) == 0)
        }
        assertEquals(1, duelPlay(DuoGame.Rps, 1, 0, true).duelOutcome(true))   // feuille bat pierre
        assertEquals(1, duelPlay(DuoGame.Rps, 2, 1, true).duelOutcome(true))   // ciseaux battent feuille
        assertEquals(1, duelPlay(DuoGame.Rps, 0, 2, true).duelOutcome(true))   // pierre bat ciseaux
        assertEquals("sad", gameMood(duelPlay(DuoGame.Rps, 0, 1, true), .8f, true))
        assertEquals("boogie", gameMood(duelPlay(DuoGame.Rps, 0, 1, true), .8f, false))
        assertEquals("haha", gameMood(duelPlay(DuoGame.Rps, 2, 2, false), .8f, true))
    }

    @Test fun duelsAgreeOnBothScreens() {
        // Le serveur envoie au lanceur « done-g-a-b-1 » et à l'autre « done-g-b-a-0 ».
        val games = DuoGame.entries.filter { it.interactive }
        for (game in games) {
            val range = if (game == DuoGame.Arm) listOf(0, 12, 40, 99) else if (game == DuoGame.Wave) (28..31).toList()
                else (0 until game.choices).toList()
            for (a in range) for (b in range) {
                if (game == DuoGame.Wave && waveQuestion(a) != waveQuestion(b)) continue
                val starter = duelPlay(game, a, b, started = true)
                val other = duelPlay(game, b, a, started = false)
                assertEquals("$game $a $b", starter.duelOutcome(true), other.duelOutcome(false))
                assertEquals("$game $a $b", starter.duelOutcome(false), other.duelOutcome(true))
                for (i in 0..40) assertEquals(gameMood(starter, i / 40f, true), gameMood(other, i / 40f, false))
            }
        }
        // Règles : le tireur marque si le gardien plonge ailleurs, le bonbon est trouvé sur la bonne main,
        // la boule touche dans le bon couloir, même réponse = gagnés ensemble, plus de tapes = victoire.
        assertEquals(1, duelPlay(DuoGame.Penalty, 0, 2, true).duelOutcome(true))
        assertEquals(1, duelPlay(DuoGame.Penalty, 1, 1, false).duelOutcome(true))
        assertEquals(1, duelPlay(DuoGame.Candy, 1, 1, false).duelOutcome(true))
        assertEquals(-1, duelPlay(DuoGame.Hide, 2, 2, true).duelOutcome(true))
        assertEquals(1, duelPlay(DuoGame.Snow, 0, 0, true).duelOutcome(true))
        assertEquals(2, duelPlay(DuoGame.Wave, 14, 14, true).duelOutcome(false))
        assertEquals(0, duelPlay(DuoGame.Wave, 14, 15, true).duelOutcome(true))
        assertEquals(1, duelPlay(DuoGame.Arm, 41, 37, false).duelOutcome(true))
        assertEquals(0, duelPlay(DuoGame.Arm, 30, 30, true).duelOutcome(true))
        assertEquals(15, waveQuestion(31)); assertEquals(1, waveAnswer(31))
    }

    @Test fun duelsStayInsideAndEndCleanly() {
        val bounds = Offset(270f, 200f)
        for (game in DuoGame.entries.filter { it.interactive }) for (started in listOf(true, false)) {
            val play = duelPlay(game, 2 % maxOf(1, game.choices), 1, started, if (game == DuoGame.Wave) "☕|🍵" else "")
            for (mine in listOf(true, false)) {
                val start = if (mine) bounds else Offset.Zero
                for (i in 0..100) {
                    val p = petPosition(start, mine, bounds, 68f, play, i / 100f)
                    assertTrue("$game $i", p.x in 0f..bounds.x && p.y in 0f..bounds.y)
                }
                assertEquals(start, petPosition(start, mine, bounds, 68f, play, 1f))
            }
            assertTrue("$game", gameProps(play, 1f, { if (it) bounds else Offset.Zero }, bounds, 68f).all { it.alpha <= 0f })
        }
    }

    @Test fun bothScreensAgreeOnTheWinner() {
        for (game in DuoGame.entries.filter { it.auto }) for (seed in 0..999 step 37) {
            val sender = game.play(seed, mine = true)
            val receiver = game.play(seed, mine = false)
            // Chez l'expéditeur « moi » = l'expéditeur ; chez le destinataire, c'est l'autre compagnon.
            assertEquals(sender.wins(true), receiver.wins(false))
            assertEquals(sender.wins(false), receiver.wins(true))
            assertNotEquals(sender.wins(true), sender.wins(false))
            for (i in 0..50) assertEquals(gameMood(sender, i / 50f, true), gameMood(receiver, i / 50f, false))
        }
    }

    @Test fun gamesStayInsideAndProposVanishAtTheEnd() {
        val bounds = Offset(270f, 200f)
        for (game in DuoGame.entries.filter { it.auto }) {
            val play = game.play(123, mine = true)
            for (mine in listOf(true, false)) {
                val start = if (mine) bounds else Offset.Zero
                for (i in 0..100) {
                    val p = petPosition(start, mine, bounds, 68f, play, i / 100f)
                    assertTrue("$game $i", p.x in 0f..bounds.x && p.y in 0f..bounds.y)
                }
                assertEquals(start, petPosition(start, mine, bounds, 68f, play, 1f))
                assertEquals("", gameMood(play, 1f, mine))
            }
            val props = gameProps(play, 1f, { if (it) bounds else Offset.Zero }, bounds, 68f)
            assertTrue("$game", props.all { it.alpha <= 0f })
        }
    }

    @Test fun seasonalGamesAndNoRepeat() {
        assertTrue(DuoGame.Snow.available(12, 14) && !DuoGame.Snow.available(7, 14))
        assertTrue(DuoGame.Stars.available(6, 22) && !DuoGame.Stars.available(6, 15))
        val random = kotlin.random.Random(4)
        var last: DuoGame? = null
        repeat(200) {
            val next = pickGame(4 to 9, last, 7, 15, random)
            assertNotEquals(last, next)
            assertTrue(next.auto)
            assertTrue(next.available(7, 15))
            last = next
        }
    }

    @Test fun touchVersusCollision() {
        assertNull(collision(100f,68f,0f))
        assertEquals("love",collision(25f,68f,200f)?.mood)
        assertEquals("dizzy",collision(25f,68f,760f)?.mood)
    }

    @Test fun stayInsideAndReturnToRest() {
        val bounds = Offset(270f,200f)
        for (mine in listOf(true,false)) {
            val start = if (mine) bounds else Offset.Zero
            for (action in PetAction.entries) {
                val play = Play(action.mood)
                for (i in 0..100) {
                    val p = petPosition(start,mine,bounds,68f,play,i/100f)
                    assertTrue(p.x in 0f..bounds.x && p.y in 0f..bounds.y)
                }
                assertEquals(start,petPosition(start,mine,bounds,68f,null,1f))
            }
        }
    }
}

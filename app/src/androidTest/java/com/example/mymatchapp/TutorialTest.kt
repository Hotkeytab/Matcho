package com.example.mymatchapp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import com.example.mymatchapp.ui.tutorial.TutorialScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class TutorialTest {
    @get:Rule val compose = createComposeRule()

    @Test fun swipeBackTryBothGesturesAndFinish() {
        var completions = 0
        compose.setContent {
            MyMatchappTheme { TutorialScreen(onFinish = { completions++ }) }
        }
        compose.onNodeWithText("Bienvenue sur Winek").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performTouchInput { swipeLeft() }
        compose.onNodeWithText("Deux cœurs, un match").assertIsDisplayed()
        compose.onNodeWithContentDescription("Précédent").performClick()
        compose.onNodeWithText("1 sur 4").assertIsDisplayed()
        compose.onNodeWithText("Suivant").performClick()
        compose.onNodeWithContentDescription("Essayer le cœur").performClick()
        compose.onNodeWithText("C’est un match !").assertIsDisplayed()
        compose.onNodeWithText("Suivant").performClick()
        compose.onNodeWithText("Salut 👋").performTouchInput { longClick() }
        compose.onNodeWithText("😂", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Suivant").performClick()
        compose.onNodeWithText("Tu gardes le contrôle").assertIsDisplayed()
        compose.onNodeWithText("Commencer").performClick()
        compose.runOnIdle { assertEquals(1, completions) }
    }

    @Test fun skipAndReplay() {
        val replay = mutableStateOf(false)
        var exits = 0
        compose.setContent {
            MyMatchappTheme {
                TutorialScreen(onFinish = { exits++ }, replay = replay.value)
            }
        }
        compose.onNodeWithText("Passer").performClick()
        compose.runOnIdle {
            assertEquals(1, exits)
            replay.value = true
        }
        compose.onNodeWithText("Fermer").performClick()
        compose.runOnIdle { assertEquals(2, exits) }
    }
}

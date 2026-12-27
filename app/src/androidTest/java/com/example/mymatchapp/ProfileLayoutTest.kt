package com.example.mymatchapp

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.api.DatingCard
import com.example.mymatchapp.data.api.Me
import com.example.mymatchapp.ui.matching.MatchingVisibility
import com.example.mymatchapp.ui.profile.ProfileHeader
import com.example.mymatchapp.ui.profile.ProfileUiState
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import org.junit.Rule
import org.junit.Test

class ProfileLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun visibilityWaitsForConfirmationAndHandlesFailure() {
        var active by mutableStateOf(false)
        var pending by mutableStateOf<Boolean?>(null)
        compose.setContent {
            MyMatchappTheme { MatchingVisibility(active, pending, true) { pending = it } }
        }
        compose.onNode(isToggleable()).assertIsOff().performClick()
        compose.onNodeWithText("Activation…").assertExists()
        compose.onNode(isToggleable()).assertIsNotEnabled().assertIsOff()
        compose.runOnIdle { pending = null }
        compose.onNodeWithText("Matching désactivé").assertExists()
        compose.onNode(isToggleable()).assertIsEnabled().performClick()
        compose.runOnIdle { active = true; pending = null }
        compose.onNodeWithText("Matching activé").assertExists()
        compose.onNode(isToggleable()).assertIsOn().performClick()
        compose.onNodeWithText("Désactivation…").assertExists()
        compose.runOnIdle { active = false; pending = null }
        compose.onNode(isToggleable()).assertIsOff()
    }

    @Test fun bioLimitAndPortraitOptions() {
        var saved: String? = null
        var picked = false
        compose.setContent {
            MyMatchappTheme {
                ProfileHeader(Me(1, "Test", photoUrl = "/test"), ProfileUiState(),
                    null, rememberScrollState(), 300.dp, { picked = true }, { error("Retrait inattendu") },
                    { saved = it })
            }
        }
        compose.onNodeWithContentDescription("Options du portrait").performClick()
        compose.onNodeWithText("Afficher la photo").performClick()
        compose.onNodeWithContentDescription("Fermer la photo").performClick()
        compose.onNodeWithContentDescription("Options du portrait").performClick()
        compose.onNodeWithText("Retirer la photo").performClick()
        compose.onNodeWithText("Annuler").performClick()
        compose.onNodeWithContentDescription("Options du portrait").performClick()
        compose.onNodeWithText("Changer la photo").performClick()
        compose.runOnIdle { check(picked) }
        compose.onNodeWithText("Ajouter une bio").performClick()
        val bio = "a".repeat(79) + "🌟"
        compose.onNode(hasSetTextAction()).performTextInput(bio)
        compose.onNode(hasSetTextAction()).performTextInput("x")
        compose.onNodeWithText("80 / 80").assertIsDisplayed()
        compose.onNodeWithText("Enregistrer").performClick()
        compose.runOnIdle { check(saved == bio) }
    }

    @Test fun portraitScrollAndLevels() {
        var grade by mutableIntStateOf(0)
        compose.setContent {
            MyMatchappTheme {
                val scroll = rememberScrollState()
                Column(Modifier.fillMaxSize().testTag("profile").verticalScroll(scroll)) {
                    ProfileHeader(Me(1, "Test", matchoCode = "ABCD12345678"), ProfileUiState(),
                        DatingCard(1, "Test", likes = 9999, favorites = 38), scroll, 300.dp, {}, {}, {}, grade)
                    Spacer(Modifier.height(1200.dp))
                }
            }
        }
        compose.onNodeWithText("ABCD12345678", substring = true).assertIsDisplayed()
        compose.onNodeWithText("38").assertIsDisplayed()
        listOf(0 to "Bronze", 1 to "Argent", 2 to "Or", 3 to "Diamant", 4 to "Émeraude",
            5 to "Améthyste", 6 to "Cosmique", 7 to "Légendaire")
            .forEach { (value, label) ->
                compose.runOnIdle { grade = value }
                compose.onNodeWithText(label).assertIsDisplayed()
            }
        compose.onNodeWithText("Légendaire").performClick()
        compose.onNodeWithText("Éclat du profil").assertIsDisplayed()
        compose.onNodeWithText("Fermer").performClick()
        compose.onNodeWithTag("profile").performTouchInput { swipeUp() }
        compose.onNodeWithText("Légendaire").assertIsNotDisplayed()
        compose.onNodeWithTag("profile").performTouchInput { swipeDown() }
        compose.onNodeWithText("Légendaire").assertIsDisplayed()
    }
}

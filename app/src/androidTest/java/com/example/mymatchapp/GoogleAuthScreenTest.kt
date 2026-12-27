package com.example.mymatchapp

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.example.mymatchapp.data.api.GoogleProfileNeeded
import com.example.mymatchapp.ui.auth.ActionState
import com.example.mymatchapp.ui.auth.GoogleProfileScreen
import com.example.mymatchapp.ui.auth.LoginScreen
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Bouton Google en premier choix et fin d'inscription Google (écrans seuls, sans appel à Google ni au serveur). */
class GoogleAuthScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun googleIsTheFirstChoiceOnLogin() {
        var clicks = 0
        compose.setContent {
            MyMatchappTheme { LoginScreen(ActionState(), { _, _ -> }, {}, onGoogle = { clicks++ }) }
        }
        val google = compose.onNodeWithText("Continuer avec Google").assertIsDisplayed().assertHasClickAction()
        compose.onNodeWithText("ou").assertIsDisplayed()
        val googleTop = google.fetchSemanticsNode().boundsInRoot.top
        val usernameTop = compose.onNodeWithText("Nom d'utilisateur").fetchSemanticsNode().boundsInRoot.top
        assertTrue("Google au-dessus du formulaire", googleTop < usernameTop)
        google.performClick()
        assertEquals(1, clicks)
    }

    @Test fun titleWelcomesNewcomersAndGreetsReturningMembers() {
        var returning by androidx.compose.runtime.mutableStateOf(false)
        compose.setContent { MyMatchappTheme { LoginScreen(ActionState(), { _, _ -> }, {}, returning = returning) } }
        compose.onNodeWithText("Bienvenue sur Winek").assertIsDisplayed()
        compose.onNodeWithText("Content de te revoir").assertDoesNotExist()
        returning = true
        compose.onNodeWithText("Content de te revoir").assertIsDisplayed()
        compose.onNodeWithText("Bienvenue sur Winek").assertDoesNotExist()
    }

    @Test fun googleHiddenWhileNotConfigured() {
        compose.setContent { MyMatchappTheme { LoginScreen(ActionState(), { _, _ -> }, {}, onGoogle = null) } }
        compose.onNodeWithText("Continuer avec Google").assertDoesNotExist()
        compose.onNodeWithText("Se connecter").assertExists()
    }

    @Test fun googleProfilePrefillsNamesAndWaitsForBirthDate() {
        var cancelled = false
        compose.setContent {
            MyMatchappTheme {
                GoogleProfileScreen(GoogleProfileNeeded("lina@gmail.com", "Lina", "Ben Ali"), ActionState(), {}, { cancelled = true })
            }
        }
        compose.onNodeWithText("Bienvenue, Lina !").assertIsDisplayed()
        compose.onNodeWithText("lina@gmail.com", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Ben Ali").assertExists()
        compose.onNodeWithText("Mot de passe").assertDoesNotExist()
        val create = compose.onNodeWithText("Créer mon compte")
        create.assertIsNotEnabled()
        compose.onNodeWithText("Pseudo").performTextInput("lina_tn")
        compose.onNodeWithText("Femme").performScrollTo().performClick()
        // Date de naissance encore vide : toujours impossible de créer le compte.
        create.assertIsNotEnabled()
        compose.onNodeWithText("Annuler").performScrollTo().performClick()
        assertTrue(cancelled)
    }
}

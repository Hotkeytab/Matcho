package com.example.mymatchapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.example.mymatchapp.data.api.*
import com.example.mymatchapp.ui.matching.SwipeDeck
import com.example.mymatchapp.ui.matching.ContactSearch
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MatchingTest {
    @get:Rule val compose = createComposeRule()

    @Test fun invalidIdStaysLocal() {
        compose.setContent { MyMatchappTheme { ContactSearch(1L) {} } }
        compose.onNode(hasSetTextAction()).performTextInput("alice")
        compose.onNodeWithContentDescription("Rechercher").performClick()
        compose.onNodeWithText("Entre les 12 caractères", substring = true).assertIsDisplayed()
    }

    @Test fun gesturesAndSeparateReactions() {
        var reported: GalleryImage? = null
        val actions = mutableListOf<Choice>()
        val photos = listOf(GalleryImage("a",0,false), GalleryImage("b",1,false))
        val first = DatingCard(1,"Alice", photos = photos)
        val second = DatingCard(2,"Bob", photos = photos)
        var cards by mutableStateOf(listOf(first,second))
        var failOnce = true
        compose.setContent {
            MyMatchappTheme {
                SwipeDeck(cards, false, false, { _, type, _ ->
                    actions.add(type)
                    if (type == Choice.PASS && failOnce) {
                        failOnce = false
                        false
                    } else {
                        if (type == Choice.PASS) cards = listOf(second)
                        true
                    }
                }, {}, {}, {}, Modifier.fillMaxSize(), onReportPhoto = { reported = it }) { photo, modifier, ready ->
                    LaunchedEffect(photo.id) { ready(true) }
                    Box(modifier.background(Color.DarkGray))
                }
            }
        }
        val front = compose.onNodeWithTag("matching-card")
        compose.onNodeWithContentDescription("Sécurité").performClick()
        compose.onNodeWithText("Signaler cette photo").performClick()
        compose.runOnIdle { assertEquals(photos.first(), reported) }
        front.performTouchInput { swipe(center, centerRight * .55f) }
        compose.runOnIdle { assertTrue(actions.isEmpty()) }
        compose.onNodeWithContentDescription("Ajouter aux favoris").performClick()
        compose.onNodeWithContentDescription("J’aime cette photo").performClick()
        front.performTouchInput { swipeLeft() }
        compose.onNodeWithText("Alice").assertIsDisplayed()
        front.performTouchInput { swipeLeft() }
        compose.onNodeWithText("Bob").assertIsDisplayed()
        front.performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals(listOf(Choice.SAVE,Choice.PHOTO,Choice.PASS,Choice.PASS,Choice.LIKE), actions) }
    }
}

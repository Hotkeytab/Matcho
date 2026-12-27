package com.example.mymatchapp

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.example.mymatchapp.data.api.*
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.data.social.InboxItem
import com.example.mymatchapp.ui.chat.ChatTopBar
import com.example.mymatchapp.ui.chat.InboxScreen
import com.example.mymatchapp.ui.matching.SwipeDeck
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import org.junit.Rule
import org.junit.Test

/** Affichage de « écrit… » (conversation et liste) et de la distance sur une carte, données synthétiques. */
class TypingDistanceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun typingReplacesSubtitleThenComesBack() {
        var typing by mutableStateOf(true)
        compose.setContent {
            MyMatchappTheme {
                ChatTopBar(MemberCard(2, "Alice", friend = true, online = true), true, {}, {}, {}, {}, {}, typing = typing)
            }
        }
        compose.onNodeWithContentDescription("En train d’écrire").assertIsDisplayed()
        compose.onNodeWithText("En ligne").assertDoesNotExist()
        typing = false
        compose.waitUntil(3_000) { compose.onAllNodesWithText("En ligne").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("En train d’écrire").assertDoesNotExist()
    }

    @Test fun inboxShowsTypingInsteadOfPreview() {
        compose.setContent {
            MyMatchappTheme {
                InboxScreen(
                    inbox = listOf(
                        InboxItem(2, MemberCard(2, "Alice"), DirectMessage(7, 2, 1, "Message secret"), 1),
                        InboxItem(3, MemberCard(3, "Lina"), DirectMessage(8, 3, 1, "Coucou"), 0),
                    ),
                    friends = emptyList(), myId = 1, onRefresh = {}, onOpen = {}, onClear = { _, _ -> },
                    onMute = { _, _ -> }, onBlock = {}, onReport = { _, _ -> }, secure = false, typing = setOf(2L),
                )
            }
        }
        compose.onNodeWithContentDescription("En train d’écrire").assertIsDisplayed()
        compose.onNodeWithText("Message secret").assertDoesNotExist()
        compose.onNodeWithText("Coucou").assertIsDisplayed()
    }

    @Test fun cardShowsApproximateDistance() {
        val photos = listOf(GalleryImage("a", 0, false))
        compose.setContent {
            MyMatchappTheme {
                Column {
                    SwipeDeck(listOf(DatingCard(1, "Alice", country = "FR", photos = photos, distance = 17)), false, false,
                        { _, _, _ -> true }, {}, {}, {}, Modifier.fillMaxSize()) { photo, modifier, ready ->
                        LaunchedEffect(photo.id) { ready(true) }
                        Box(modifier.background(Color.DarkGray))
                    }
                }
            }
        }
        compose.onNodeWithText("À 17 km", substring = true).assertIsDisplayed()
    }
}

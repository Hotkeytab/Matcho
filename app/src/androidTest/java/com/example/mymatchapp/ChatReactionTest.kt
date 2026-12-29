package com.example.mymatchapp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.data.social.effectiveReactions
import com.example.mymatchapp.ui.chat.ChatContent
import com.example.mymatchapp.ui.chat.ChatMoments
import com.example.mymatchapp.ui.chat.ChatItem
import com.example.mymatchapp.ui.chat.ChatUiState
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import com.example.mymatchapp.data.social.InboxItem
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.ui.chat.InboxScreen
import com.example.mymatchapp.ui.chat.MessageChange
import org.junit.Assert.assertEquals
import com.example.mymatchapp.data.social.FriendGraph
import com.example.mymatchapp.data.social.EncounterEntry
import com.example.mymatchapp.ui.friends.FriendsScreen
import com.example.mymatchapp.ui.social.EncountersState
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.semantics.getOrNull

class ChatReactionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun duoExplicitGestureOnly() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val other = context.getString(R.string.duo_other)
        val sent = mutableListOf<String>()
        val remote = mutableStateOf(true)
        val motion = com.example.mymatchapp.ui.chat.DuoMotion()
        compose.setContent {
            MyMatchappTheme {
                com.example.mymatchapp.ui.chat.CompanionPair(1 to 3, motion, false,
                    if (remote.value) { code -> sent.add(code); Unit } else null)
            }
        }
        // La mascotte de l'ami ne réagit à aucun toucher : le menu s'ouvre seulement depuis la mienne.
        val left = compose.onNodeWithContentDescription(other, substring = true)
        left.assertIsDisplayed().performTouchInput { click() }
        compose.onNodeWithText(context.getString(R.string.duo_rose)).assertDoesNotExist()
        val right = compose.onNodeWithContentDescription(context.getString(R.string.duo_mine), substring = true)
        right.assertIsDisplayed().performTouchInput { click() }
        compose.onNodeWithText(context.getString(R.string.duo_rose)).assertIsDisplayed()
        assertEquals(emptyList<String>(),sent)
        compose.onNodeWithText(context.getString(R.string.duo_rose)).performClick()
        compose.waitForIdle()
        assertEquals(listOf("rose"),sent)
        remote.value = false
        right.performClick()
        compose.onNodeWithText(context.getString(R.string.duo_rose)).assertDoesNotExist()
        assertEquals(1,sent.size)
    }

    @Test fun incomingGestureOnlyInCorrectChat() {
        val events = kotlinx.coroutines.flow.MutableSharedFlow<Pair<Long,String>>(extraBufferCapacity = 8)
        val state = mutableStateOf(ChatUiState(loading = false,peer = MemberCard(2,"A",friend = true,pet = 3)))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MyMatchappTheme {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val sky = androidx.compose.runtime.remember {
                    com.example.mymatchapp.ui.astral.AstralSession(scope, { _, _ -> }) {
                        com.example.mymatchapp.ui.astral.Sky(
                            com.example.mymatchapp.ui.astral.Journey(shareWithFriends = true),1,1,0,emptyMap())
                    }.apply { moments = true; act("visit") }
                }
                androidx.compose.foundation.layout.Box {
                    ChatMoments(sky, state.value, 2L, false, petSignals = events)
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        compose.runOnIdle { events.tryEmit(9L to "rose") }
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithText("🌹").assertDoesNotExist()
        compose.runOnIdle { events.tryEmit(2L to "rose") }
        compose.mainClock.advanceTimeBy(350)
        compose.onNodeWithText("🌹").assertIsDisplayed()
        state.value = state.value.copy(peer = MemberCard(2,"A",friend = true))
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithText("🌹").assertDoesNotExist()
        compose.runOnIdle { events.tryEmit(2L to "rose") }
        compose.mainClock.advanceTimeBy(200)
        compose.onNodeWithText("🌹").assertDoesNotExist()
    }

    @Test fun sharedMomentAndDismissal() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val title = context.getString(R.string.moments_hundred)
        val message = DirectMessage(100, 2, 1, "Bonjour", moment = 2)
        val state = mutableStateOf(ChatUiState(loading = false))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MyMatchappTheme {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val sky = androidx.compose.runtime.remember {
                    com.example.mymatchapp.ui.astral.AstralSession(scope, { _, _ -> }) {
                        com.example.mymatchapp.ui.astral.Sky(
                            com.example.mymatchapp.ui.astral.Journey(shareWithFriends = true), 1, 1, 0, emptyMap())
                    }.apply { moments = true; act("visit") }
                }
                androidx.compose.foundation.layout.Box {
                    ChatMoments(sky, state.value, 2L, false)
                }
            }
        }
        compose.mainClock.advanceTimeBy(300)
        state.value = ChatUiState(loading = false, items = listOf(ChatItem(message)), peer = MemberCard(2,"A",friend = true,pet = 3))
        compose.mainClock.advanceTimeBy(700)
        compose.onNodeWithText(title).assertIsDisplayed()
        val left = compose.onNodeWithContentDescription(context.getString(R.string.duo_other), substring = true)
        left.assertIsDisplayed()
        compose.mainClock.advanceTimeBy(3200)
        compose.onNodeWithText(title).assertDoesNotExist()
        state.value = state.value.copy(items = listOf(ChatItem(message.copy(readAt = "read"))))
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText(title).assertDoesNotExist()
        left.assertIsDisplayed()
        state.value = state.value.copy(peer = MemberCard(2,"A",friend = true))
        compose.mainClock.advanceTimeBy(200)
        left.assertDoesNotExist()
    }

    @Test fun complimentsInGiftSheet() {
        val attempts = mutableListOf<String>()
        var sent = 0
        compose.setContent {
            MyMatchappTheme {
                com.example.mymatchapp.ui.chat.GiftSheet(emptyList(), 0, "Alex", {}, {},
                    sendCompliment = { key ->
                        attempts.add(key)
                        if (attempts.size == 1) throw com.example.mymatchapp.data.api.ApiException(412)
                        if (attempts.size == 2) throw com.example.mymatchapp.data.api.ApiException(429, retrySeconds = 61)
                    }, onComplimentSent = { sent++ })
            }
        }
        compose.onNodeWithText("Compliments").performClick()
        for (name in listOf("Sympathie", "Humour", "Respect", "Belle conversation", "Culture", "Bonne énergie")) {
            compose.onNodeWithText(name).performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithText("Humour").performClick()
        compose.onNodeWithText("Chacun doit envoyer 20 messages", substring = true).assertExists()
        compose.onNodeWithText("Culture").performClick()
        compose.onNodeWithText("Encore 2 min", substring = true).assertExists()
        compose.onNodeWithText("Bonne énergie").performClick()
        compose.runOnIdle {
            assertEquals(listOf("fun", "culture", "sun"), attempts)
            assertEquals(1, sent)
        }
    }

    @Test fun complimentReplay() {
        showChat(DirectMessage(1, 2, 1, "sun", kind = DirectMessage.COMPLIMENT))
        val label = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .targetContext.getString(R.string.compliment_sun)
        val bubble = compose.onNodeWithText(label, substring = true).assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        bubble.performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onAllNodesWithText(label, substring = true).assertCountEquals(2)
        compose.mainClock.advanceTimeBy(3500)
        compose.mainClock.autoAdvance = true
        compose.onAllNodesWithText(label, substring = true).assertCountEquals(1)
    }

    private fun showChat(initial: DirectMessage, save: suspend (MessageChange) -> Unit = {}) {
        val message = mutableStateOf(initial.copy(sentAt = initial.sentAt ?: "2020-01-01T00:00:00Z"))
        compose.setContent {
            MyMatchappTheme {
                ChatContent(
                    state = ChatUiState(loading = false, items = listOf(ChatItem(message.value))),
                    myId = 1, recordingLevel = 0f, recordingMs = 0,
                    serverTime = { 1_800_000_000_000L },
                    onChange = { _, action -> save(action) },
                    onReact = { item, code ->
                        val server = item.message.reactions
                        val next = if (server.any { it.member == 1L && it.emoji == code }) "" else code
                        message.value = item.message.copy(reactions = effectiveReactions(server, 1, next))
                    },
                    onBack = {}, onSend = {}, onPickPhoto = {}, onReceiveMedia = {},
                    onStartRecording = {}, onFinishRecording = {}, onCancelRecording = {},
                    onSendGift = {}, onDismissGift = {}, onNextReceivedGift = {}, onRetry = {},
                    onTogglePlayback = {}, onLoadOlder = {}, onClearError = {}, onVideoCall = {},
                    onBlock = {}, onReport = {}, onRemoveFriend = {},
                )
            }
        }
    }

    @Test fun removedFriendLosesMenuActionEvenWithCachedCard() {
        val friend = mutableStateOf(true)
        val writable = mutableStateOf(true)
        compose.setContent {
            MyMatchappTheme {
                com.example.mymatchapp.ui.chat.ChatTopBar(
                    MemberCard(2, "Test", friend = friend.value), writable.value,
                    {}, {}, {}, {}, { error("Retrait en double") },
                )
            }
        }
        compose.onNodeWithContentDescription("Plus d'options").performClick()
        compose.onNodeWithText("Retirer des amis").assertIsDisplayed()
        compose.runOnIdle { writable.value = false }
        compose.onNodeWithText("Retirer des amis").assertDoesNotExist()
        compose.onNodeWithContentDescription("Appel vidéo").assertDoesNotExist()
        compose.onNodeWithText("Bloquer").assertIsDisplayed()
        compose.onNodeWithText("Signaler").assertIsDisplayed()
        compose.runOnIdle { friend.value = false; writable.value = true }
        compose.onNodeWithText("Retirer des amis").assertDoesNotExist()
    }

    @Test fun withdrawnMessageDoesNotShowOldBody() {
        showChat(DirectMessage(45, 2, 1, "Ancien contenu", kind = DirectMessage.WITHDRAWN))
        compose.onNodeWithText("Message supprimé").assertIsDisplayed()
        compose.onNodeWithText("Ancien contenu").assertDoesNotExist()
    }

    @Test fun phoneWarningOnIncomingMessage() {
        showChat(DirectMessage(45, 2, 1, "Appelle au 06 12 34 56 78"))
        compose.onNodeWithText("Attention aux arnaques", substring = true).assertIsDisplayed()
    }

    @Test fun editAfterNetworkFailureAndWithdraw() {
        val sent = java.time.Instant.ofEpochMilli(1_799_999_900_000L).toString()
        val changes = mutableListOf<MessageChange>()
        var offline = true
        showChat(DirectMessage(45, 1, 2, "Salut", sentAt = sent)) {
            if (offline) throw java.io.IOException()
            changes.add(it)
        }
        val bubble = compose.onNodeWithText("Salut")
        bubble.performTouchInput { longClick() }
        compose.onNodeWithText("Modifier").performClick()
        compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement("Bonjour")
        compose.onNodeWithText("Enregistrer").performClick()
        compose.onNodeWithText("Serveur injoignable", substring = true).assertIsDisplayed()
        compose.runOnIdle { offline = false }
        compose.onNodeWithText("Enregistrer").performClick()
        compose.runOnIdle { assertEquals(listOf(MessageChange.Edit("Bonjour")), changes) }
        bubble.performTouchInput { longClick() }
        compose.onNodeWithText("Supprimer pour tous").performClick()
        compose.onNodeWithText("Supprimer").performClick()
        compose.runOnIdle { assertEquals(MessageChange.ForEveryone, changes.last()) }
    }

    @Test fun oldMessageAllowsOnlyPersonalDeletion() {
        var result: MessageChange? = null
        showChat(DirectMessage(45, 1, 2, "Ancien")) { result = it }
        compose.onNodeWithText("Ancien").performTouchInput { longClick() }
        compose.onNodeWithText("Modifier").assertDoesNotExist()
        compose.onNodeWithText("Supprimer pour tous").assertDoesNotExist()
        compose.onNodeWithText("Supprimer pour moi").performClick()
        compose.onNodeWithText("Supprimer").performClick()
        compose.runOnIdle { assertEquals(MessageChange.ForMe, result) }
    }

    private val photoAction = SemanticsMatcher("Agrandir") {
        it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == "Agrandir la photo de Alice"
    }

    @Test fun friendsTabsKeepSelectionAndRequestCount() {
        compose.setContent {
            MyMatchappTheme {
                FriendsScreen(
                    graph = FriendGraph(incoming = listOf(2L)),
                    members = mapOf(2L to MemberCard(2, "Alice")),
                    encounters = EncountersState(loaded = true, endReached = true),
                    busy = emptySet(), onLoadEncounters = {}, onMessage = {},
                    onCall = {}, onAnswer = { _, _ -> }, onCancel = {}, onFavorite = {},
                )
            }
        }
        fun tab(label: String) = compose.onNode(hasText(label) and hasClickAction())
        tab("Amis").assertIsSelected()
        for (label in listOf("Demandes", "Rencontres", "Amis")) {
            tab(label).performClick().assertIsSelected().assertIsDisplayed()
            compose.onNodeWithText("1", useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test fun encounterNeedsMutualHeartsAndPhotoCanClose() {
        var opened = 0L
        val matched = mutableStateOf(false)
        compose.setContent {
            MyMatchappTheme {
                FriendsScreen(
                    graph = FriendGraph(friends = listOf(2L)),
                    members = mapOf(2L to MemberCard(2, "Alice", photoUrl = "/api/photo/2")),
                    encounters = EncountersState(
                        items = listOf(EncounterEntry("room", 2, liked = true, friend = true, matched = matched.value)),
                        loaded = true, endReached = true,
                    ),
                    busy = emptySet(), onLoadEncounters = {}, onMessage = { opened = it },
                    onCall = {}, onAnswer = { _, _ -> }, onCancel = {}, onFavorite = {},
                )
            }
        }
        compose.onNode(photoAction).performClick()
        compose.onNodeWithContentDescription("Fermer la photo").performClick()
        compose.onNodeWithText("Rencontres").performClick()
        compose.onNodeWithContentDescription("Écrire sans match · Premium").performClick()
        compose.onNodeWithText("Passer à Winek Premium").assertIsDisplayed()
        compose.onNodeWithText("Compris").performClick()
        compose.runOnIdle {
            assertEquals(0L, opened)
            matched.value = true
        }
        compose.onNodeWithContentDescription("Écrire").performClick()
        compose.runOnIdle { assertEquals(2L, opened) }
    }

    @Test fun inboxFiltersAndSearchKeepTheRightPeer() {
        var opened = 0L
        compose.setContent {
            MyMatchappTheme {
                InboxScreen(
                    inbox = listOf(
                        InboxItem(2, MemberCard(2, "Alice", online = true), DirectMessage(7, 2, 1, "Bonjour"), 0),
                        InboxItem(3, MemberCard(3, "Lina", online = false), DirectMessage(8, 3, 1, "Coucou"), 2),
                    ),
                    friends = emptyList(), myId = 1, onRefresh = {}, onOpen = { opened = it },
                    onClear = { _, _ -> }, onMute = { _, _ -> }, onBlock = {}, onReport = { _, _ -> },
                )
            }
        }
        compose.onNodeWithText("Non lues", substring = true).performClick()
        compose.onNodeWithText("Lina").assertIsDisplayed()
        compose.onNodeWithText("Alice").assertDoesNotExist()
        compose.onNodeWithText("En ligne", substring = true).performClick()
        compose.onNodeWithText("Alice").assertIsDisplayed()
        compose.onNodeWithText("Lina").assertDoesNotExist()
        compose.onNodeWithText("Toutes").performClick()
        compose.onNodeWithContentDescription("Rechercher une discussion").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("liN")
        compose.onNodeWithText("Alice").assertDoesNotExist()
        compose.onNodeWithText("Lina").performClick()
        compose.runOnIdle { assertEquals(3L, opened) }
    }

    @Test fun inboxActionsAreScopedAndConfirmed() {
        val muted = mutableStateOf(false)
        val actions = mutableListOf<String>()
        compose.setContent {
            MyMatchappTheme {
                InboxScreen(
                    inbox = listOf(InboxItem(2, MemberCard(2, "Alice", photoUrl = "/api/photo/2"), DirectMessage(77, 2, 1, "Bonjour"), 1, muted.value)),
                    friends = listOf(MemberCard(3, "Bob", online = true, friend = true)),
                    myId = 1, onRefresh = {}, onOpen = { actions.add("open") },
                    onClear = { peer, id -> actions.add("clear $peer $id") },
                    onMute = { _, value -> muted.value = value },
                    onBlock = { actions.add("block $it") },
                    onReport = { id, reason -> actions.add("report $id $reason") },
                )
            }
        }
        compose.onNodeWithText("Bob").assertIsDisplayed()
        compose.onNodeWithText("Alice").assertIsDisplayed()
        fun choose(label: String) {
            compose.onNodeWithText("Alice").performTouchInput { longClick() }
            compose.onNodeWithText(label).performClick()
        }
        compose.onNode(photoAction).performClick()
        compose.onNodeWithContentDescription("Fermer la photo").performClick()
        compose.onNode(photoAction).performTouchInput { longClick() }
        compose.onNodeWithText("Mettre en sourdine").performClick()
        compose.onNodeWithContentDescription("Discussion en sourdine").assertIsDisplayed()
        choose("Réactiver les notifications")
        compose.onNodeWithContentDescription("Discussion en sourdine").assertDoesNotExist()
        choose("Effacer la discussion")
        compose.onNodeWithText("Annuler").performClick()
        choose("Effacer la discussion")
        compose.onNodeWithText("Effacer").performClick()
        choose("Bloquer")
        compose.onNodeWithText("Bloquer").performClick()
        choose("Signaler")
        compose.onNodeWithText("Signaler").assertIsNotEnabled()
        compose.onNodeWithText("Racisme ou discrimination").performScrollTo().performClick()
        compose.onNodeWithText("Signaler").performClick()
        compose.onNodeWithText("Signalement envoyé").assertIsDisplayed()
        compose.onNodeWithText("Ne pas bloquer").performClick()
        compose.onNodeWithText("Signalement envoyé").assertDoesNotExist()
        compose.onNodeWithText("Alice").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("clear 2 77", "block 2", "report 2 Racisme ou discrimination"), actions) }
    }

    @Test fun giftLongPressReactsAndSingleTapReplays() {
        showChat(DirectMessage(48, 1, 2, "star", kind = DirectMessage.GIFT))
        val gift = compose.onNodeWithText("Tu as offert : Étoile")
        gift.performTouchInput { longClick() }
        compose.onNodeWithContentDescription("J’aime").performClick()
        compose.onNodeWithContentDescription("Réactions : J’aime de toi").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        try {
            gift.performTouchInput { click() }
            compose.mainClock.advanceTimeBy(800)
            compose.onNodeWithText("Étoile offert à … !").assertIsDisplayed()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test fun receivedMessageKeepsOnlyPersonalRemovalWhenContactIsUnavailable() {
        showChat(DirectMessage(46, 2, 1, "Reçu", sentAt = java.time.Instant.ofEpochMilli(1_799_999_900_000L).toString(), canReact = false))
        compose.onNodeWithText("Reçu").performTouchInput { longClick() }
        compose.onNodeWithText("Modifier").assertDoesNotExist()
        compose.onNodeWithText("Supprimer pour tous").assertDoesNotExist()
        compose.onNodeWithContentDescription("Haha").assertDoesNotExist()
        compose.onNodeWithText("Supprimer pour moi").assertIsDisplayed()
    }

    @Test fun otherReportRequiresDetails() {
        var sent: String? = null
        var blocks = 0
        compose.setContent {
            MyMatchappTheme {
                com.example.mymatchapp.ui.components.ReportDialog(onDismiss = {}, onBlock = { blocks++ }) { sent = it }
            }
        }
        compose.onNodeWithText("Autre").performScrollTo().performClick()
        compose.onNodeWithText("Signaler").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("   ")
        compose.onNodeWithText("Signaler").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("Contenu indésirable")
        compose.onNodeWithText("Signaler").performClick()
        compose.runOnIdle {
            assertEquals("Autre – Contenu indésirable", sent)
            assertEquals(0, blocks)
        }
        compose.onNodeWithText("Bloquer").performClick()
        compose.runOnIdle { assertEquals(1, blocks) }
    }

    @Test fun failedReportKeepsReasonAndOffersBlockOnlyAfterRetry() {
        var attempts = 0
        val response = kotlinx.coroutines.CompletableDeferred<Unit>()
        compose.setContent {
            MyMatchappTheme {
                com.example.mymatchapp.ui.components.ReportDialog(
                    onDismiss = {}, onBlock = { error("Blocage non demandé") },
                ) { reason ->
                    assertEquals("Spam ou arnaque", reason)
                    if (++attempts == 1) throw java.io.IOException()
                    response.await()
                }
            }
        }
        compose.onNodeWithText("Spam ou arnaque").performScrollTo().performClick()
        compose.onNodeWithText("Signaler").performClick()
        compose.onNodeWithText("Serveur injoignable", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Bloquer").assertDoesNotExist()
        compose.onNodeWithText("Signaler").performClick()
        compose.onNodeWithText("Envoi…").assertIsNotEnabled()
        compose.onNodeWithText("Bloquer").assertDoesNotExist()
        response.complete(Unit)
        compose.onNodeWithText("Ne pas bloquer").performClick()
        compose.runOnIdle { assertEquals(2, attempts) }
    }

    @Test fun confirmUnblockDisplaysServerDelay() {
        var id = 0L
        compose.setContent {
            MyMatchappTheme {
                com.example.mymatchapp.ui.settings.BlockedContent(
                    listOf(2L), mapOf(2L to MemberCard(2, "Alice")), false,
                ) { id = it }
            }
        }
        compose.onNodeWithText("Alice").assertIsDisplayed()
        compose.onNodeWithText("Débloquer").performClick()
        compose.onNodeWithText("24 h", substring = true).assertIsDisplayed()
        compose.onNode(hasText("Débloquer") and hasAnyAncestor(isDialog())).performClick()
        compose.runOnIdle { assertEquals(2L, id) }
    }

    @Test fun reactReplaceAndRemove() {
        showChat(DirectMessage(45, 2, 1, "Bonjour"))
        val bubble = compose.onNodeWithText("Bonjour")
        bubble.performTouchInput { doubleClick() }
        compose.onNodeWithContentDescription("Réactions : J’adore de toi").assertIsDisplayed()
        bubble.performTouchInput { longClick() }
        compose.onNodeWithContentDescription("Haha").performClick()
        compose.onNodeWithContentDescription("Réactions : Haha de toi").performClick()
        compose.onNodeWithText("Touche pour retirer").performClick()
        compose.onNodeWithContentDescription("Réactions :", substring = true).assertDoesNotExist()
    }
}

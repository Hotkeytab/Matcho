package com.example.mymatchapp

import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.ui.chat.ChatContent
import com.example.mymatchapp.ui.chat.ChatItem
import com.example.mymatchapp.ui.chat.ChatUiState
import com.example.mymatchapp.ui.chat.OnceView
import com.example.mymatchapp.ui.chat.OnceViewer
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Photo à vue unique : bulle sans image, ouverture réservée au destinataire, visionneuse protégée (FLAG_SECURE). */
class OncePhotoTest {
    @get:Rule val compose = createComposeRule()

    private val opened = mutableListOf<Long>()
    private var picked = 0

    private fun once(id: Long, from: Long, state: String?) =
        ChatItem(DirectMessage(id, from, if (from == 1L) 2 else 1, "", sentAt = "2026-12-25T10:0$id:00Z", kind = DirectMessage.ONCE, once = state))

    private fun showChat(vararg items: ChatItem) {
        compose.setContent {
            MyMatchappTheme {
                ChatContent(
                    state = ChatUiState(loading = false, items = items.sortedByDescending { it.message.id }),
                    myId = 1, recordingLevel = 0f, recordingMs = 0,
                    onChange = { _, _ -> }, onReact = { _, _ -> },
                    onBack = {}, onSend = {}, onPickPhoto = {}, onReceiveMedia = {},
                    onStartRecording = {}, onFinishRecording = {}, onCancelRecording = {},
                    onSendGift = {}, onDismissGift = {}, onNextReceivedGift = {}, onRetry = {},
                    onTogglePlayback = {}, onLoadOlder = {}, onClearError = {}, onVideoCall = {},
                    onBlock = {}, onReport = {}, onRemoveFriend = {},
                    onPickOncePhoto = { picked++ },
                    onOpenOnce = { opened += it.message.id },
                )
            }
        }
    }

    @Test fun onlyRecipientOpensReadyPhotoAndNoImageIsShown() {
        showChat(
            once(1, 2, DirectMessage.ONCE_READY),
            once(2, 2, DirectMessage.ONCE_OPENED),
            once(3, 1, null),
            once(4, 1, DirectMessage.ONCE_EXPIRED),
        )
        compose.onNodeWithText("Touche pour l'ouvrir", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Elle n'est plus disponible").assertIsDisplayed()
        compose.onNodeWithText("Envoyée · pas encore ouverte").assertIsDisplayed()
        compose.onNodeWithText("Jamais ouverte, effacée").assertIsDisplayed()
        // Aucune miniature : ni « Photo » décrite comme image, ni chargement de média.
        compose.onAllNodesWithContentDescription("Photo").assertCountEquals(0)

        compose.onNodeWithText("Elle n'est plus disponible").performClick()
        compose.onNodeWithText("Envoyée · pas encore ouverte").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.runOnIdle { assertEquals(emptyList<Long>(), opened) }
        compose.onNodeWithText("Touche pour l'ouvrir", substring = true).performClick()
        // Un toucher simple attend la fin du délai de double toucher (réaction « love »).
        compose.mainClock.advanceTimeBy(600)
        compose.runOnIdle { assertEquals(listOf(1L), opened) }
    }

    @Test fun composerOffersViewOncePhoto() {
        showChat(once(1, 2, DirectMessage.ONCE_OPENED))
        compose.onNodeWithContentDescription("Envoyer une photo").performClick()
        compose.onNodeWithText("Photo à vue unique").performClick()
        compose.runOnIdle { assertEquals(1, picked) }
    }

    @Test fun viewerIsSecureAndClosesWithoutSaving() {
        val jpeg = java.io.ByteArrayOutputStream().also {
            Bitmap.createBitmap(40, 60, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3366CC.toInt()) }
                .compress(Bitmap.CompressFormat.JPEG, 80, it)
        }.toByteArray()
        val view = mutableStateOf<OnceView?>(OnceView(7))
        var closed = 0
        compose.setContent {
            MyMatchappTheme { view.value?.let { OnceViewer(it) { closed++; view.value = null } } }
        }
        compose.onNodeWithTag("onceViewer").assertExists()
        compose.runOnIdle { view.value = OnceView(7, jpeg) }
        compose.onNodeWithContentDescription("Photo à vue unique").assertIsDisplayed()
        compose.onNodeWithText("Vue unique · effacée dès que tu fermes").assertIsDisplayed()
        // Pas d'action d'enregistrement ni de partage.
        compose.onAllNodesWithContentDescription("Enregistrer", substring = true).assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Partager", substring = true).assertCountEquals(0)
        onView(isRoot()).inRoot(isDialog()).check { root, _ ->
            val flags = (root.rootView.layoutParams as WindowManager.LayoutParams).flags
            assertTrue("FLAG_SECURE absent", flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        }
        compose.onNodeWithContentDescription("Fermer").performClick()
        compose.runOnIdle { assertEquals(1, closed) }
        compose.onNodeWithTag("onceViewer").assertDoesNotExist()
    }

    @Test fun expiredOrSpentPhotoExplainsWhy() {
        compose.setContent {
            MyMatchappTheme { OnceViewer(OnceView(7, failure = "Cette photo a déjà été vue ou a expiré.")) {} }
        }
        compose.onNodeWithText("Cette photo a déjà été vue ou a expiré.").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Photo à vue unique").assertCountEquals(0)
    }
}

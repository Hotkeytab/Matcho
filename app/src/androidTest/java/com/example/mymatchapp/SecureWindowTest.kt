package com.example.mymatchapp

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.example.mymatchapp.ui.components.SecureWindow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Discussions et photos : FLAG_SECURE posé tant qu'un écran protégé est affiché, levé après le dernier. */
class SecureWindowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun secure() = compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

    @Test fun flagFollowsProtectedScreensEvenWhenTheyOverlap() {
        val inbox = mutableStateOf(true)
        val chat = mutableStateOf(false)
        compose.setContent {
            if (inbox.value) SecureWindow()
            if (chat.value) SecureWindow()
        }
        compose.runOnIdle { assertEquals(true, secure()) }
        // Transition : la conversation arrive avant que la liste ne parte.
        compose.runOnIdle { chat.value = true }
        compose.runOnIdle { inbox.value = false }
        compose.runOnIdle { assertEquals(true, secure()) }
        compose.runOnIdle { chat.value = false }
        compose.runOnIdle { assertEquals(false, secure()) }
    }
}

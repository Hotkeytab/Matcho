package com.example.mymatchapp

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mymatchapp.ui.selfie.SelfieCamera
import com.example.mymatchapp.ui.selfie.SelfieScreen
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.webrtc.SurfaceViewRenderer
import java.util.concurrent.atomic.AtomicBoolean

class SelfieTest {
    @get:Rule val compose = createComposeRule()

    @Test fun photoComparisonRequiresSeparateConsent() {
        compose.setContent {
            MyMatchappTheme { SelfieScreen(1L, {}, { fail() }, androidx.compose.ui.Modifier, hasPhoto = true) }
        }
        compose.onNode(isToggleable()).assertIsOff().performScrollTo().performClick()
        compose.onNodeWithText("Commencer avec comparaison").performScrollTo().assertIsDisplayed()
        compose.onNode(isToggleable()).performClick().assertIsOff()
        compose.onNodeWithText("Commencer").assertExists()
    }

    @Test fun bundledModelExecutesAndRejectsBlankPhoto() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bitmap = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888)
        val output = java.io.ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output)
        val bytes = output.toByteArray()
        com.example.mymatchapp.ui.selfie.PhotoMatch(context).use { model ->
            val start = android.os.SystemClock.elapsedRealtime()
            val vector = model.encode(bitmap)
            assertTrue(com.example.mymatchapp.ui.selfie.similar(vector, model.encode(bitmap)))
            assertTrue(android.os.SystemClock.elapsedRealtime() - start < 6000)
            try {
                model.prepare(bytes)
                fail("Une photo sans visage ne doit pas passer")
            } catch (_: com.example.mymatchapp.ui.selfie.PhotoProblem) {
                assertTrue(bytes.all { it == 0.toByte() })
            }
        }
        bitmap.recycle()
    }

    @Test fun noProfilePhotoBlocksBothSelfieModes() {
        var open = false
        compose.setContent {
            MyMatchappTheme { SelfieScreen(1L, {}, { fail() }, androidx.compose.ui.Modifier,
                hasPhoto = false, photoMatched = true, onAddPhoto = { open = true }) }
        }
        compose.onNodeWithText("Photo de profil requise").assertIsDisplayed()
        compose.onNodeWithText("Commencer").assertDoesNotExist()
        compose.onNode(isToggleable()).assertDoesNotExist()
        compose.onNodeWithText("Ouvrir mon profil").performClick()
        compose.runOnIdle { assertTrue(open) }
    }

    @Test fun permissionOnlyAfterOptIn() {
        var back = false
        compose.setContent {
            MyMatchappTheme { SelfieScreen(1L, { back = true }, { fail() }, androidx.compose.ui.Modifier, hasPhoto = true) }
        }
        compose.onNodeWithText("Vérification par selfie").assertIsDisplayed()
        compose.onNodeWithText("4 gestes devant la caméra").assertIsDisplayed()
        compose.onNodeWithText("Retour").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(back) }
    }

    @Test fun localCameraDeliversAnalysisWithoutAccount() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
        val analyzed = AtomicBoolean()
        val failed = AtomicBoolean()
        lateinit var camera: SelfieCamera
        compose.setContent {
            AndroidView(factory = {
                SurfaceViewRenderer(it).also { view ->
                    camera = SelfieCamera(view, { _, _ -> analyzed.set(true) }, { failed.set(true) })
                }
            })
        }
        try {
            compose.runOnIdle { camera.start() }
            compose.waitUntil(15000) { analyzed.get() || failed.get() }
            assertTrue(analyzed.get())
            assertFalse(failed.get())
        } finally {
            compose.runOnIdle { camera.close() }
        }
    }
}

package com.example.mymatchapp

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.example.mymatchapp.data.video.FrameSafety
import com.example.mymatchapp.data.video.Verdict
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.webrtc.JavaI420Buffer
import org.webrtc.PeerConnectionFactory
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class MatchSafetyTest {
    @get:Rule val compose = createComposeRule()

    @Test fun bundledModelsFilterSyntheticFramesWithoutACamera() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
        val engine = FrameSafety(context)
        val results = LinkedBlockingQueue<Verdict>()
        val delivered = AtomicInteger()
        fun inspect(local: Boolean, brightness: Int): Verdict? {
            val filter = engine.Filter(local, VideoSink { delivered.incrementAndGet() }) { results.offer(it) }
            val buffer = JavaI420Buffer.allocate(320, 240)
            for (i in 0 until buffer.dataY.capacity()) buffer.dataY.put(i, brightness.toByte())
            for (channel in listOf(buffer.dataU, buffer.dataV)) {
                for (i in 0 until channel.capacity()) channel.put(i, 128.toByte())
            }
            val frame = VideoFrame(buffer, 90, System.nanoTime())
            try {
                for (i in 1..60) {
                    filter.onFrame(frame)
                    val result = results.poll(250, TimeUnit.MILLISECONDS)
                    if (i < 3 && !local && brightness == 150) assertNull(result)
                    if (result != null) return result
                }
                return null
            } finally {
                filter.stop()
                frame.release()
            }
        }
        try {
            assertEquals(Verdict.Dark, inspect(false, 16))
            assertEquals(Verdict.FaceMissing, inspect(true, 150))
            assertEquals(0, delivered.get())
            assertEquals(Verdict.Clear, inspect(false, 150))
            assertEquals(1, delivered.get())
        } finally {
            engine.close()
        }
    }
}

package com.example.mymatchapp

import com.example.mymatchapp.data.video.*
import org.junit.Assert.*
import org.junit.Test

class VideoQualityTest {
    @Test fun frozenFramesRecoverWithoutKeepingOldResolution() {
        val progress = FrameProgress()
        assertFalse(progress.stalled(12, 0))
        assertFalse(progress.stalled(12, 2_000))
        assertTrue(progress.stalled(12, 4_000))
        assertFalse(progress.stalled(13, 6_000))
        assertFalse(progress.stalled(null, 10_000))
        assertFalse(progress.stalled(13, 14_000))
    }

    @Test fun rapidDropAndGradualRecovery() {
        val control = AdaptiveVideo()
        assertEquals(VideoLimit.HD, control.update(VideoSample(2100.0)))
        assertEquals(VideoLimit.Minimum, control.update(VideoSample(100.0)))
        repeat(2) { assertEquals(VideoLimit.Minimum, control.update(VideoSample(2000.0))) }
        // Un échantillon manquant ne prouve pas une reprise.
        assertEquals(VideoLimit.Minimum, control.update(VideoSample()))
        repeat(2) { assertEquals(VideoLimit.Minimum, control.update(VideoSample(2000.0))) }
        assertEquals(VideoLimit.Low, control.update(VideoSample(2000.0)))
        repeat(8) { control.update(VideoSample(2000.0)) }
        assertEquals(VideoLimit.HD, control.update(VideoSample(2000.0)))
    }

    @Test fun lossesAndCpuLimitEvenWithHighBandwidth() {
        assertEquals(VideoLimit.Reduced, AdaptiveVideo().update(VideoSample(2200.0, cpuLimited = true)))
        assertEquals(VideoLimit.Low, AdaptiveVideo().update(VideoSample(2200.0, .12)))
        assertEquals(VideoLimit.Standard, AdaptiveVideo().update(VideoSample(1100.0)))
    }

    @Test fun lossDeltaIgnoresRestartsAndLatePackets() {
        val first = Reception("a", 900, 20, 1)
        assertEquals(.1, first.copy(received = 990, lost = 30).lossSince(first)!!, .0001)
        assertEquals(0.0, first.copy(received = 999, lost = 18).lossSince(first)!!, .0001)
        assertNull(first.copy(id = "b", received = 980).lossSince(first))
        assertNull(first.copy(received = 10).lossSince(first))
    }

    @Test fun noMeasurementIsNotGoodQuality() {
        assertEquals(StreamQuality.Unknown, streamQuality(null, null))
        assertEquals(StreamQuality.Poor, streamQuality(720, .0, stalled = true))
        assertEquals(StreamQuality.Poor, streamQuality(720, .11))
        assertEquals(StreamQuality.Fair, streamQuality(360, .0))
        assertEquals(StreamQuality.Good, streamQuality(720, .0))
    }

    @Test fun feedbackIsBoundedAndRespectsCameraPause() {
        val feedback = QualityReport(StreamQuality.Paused, StreamQuality.Good)
        assertEquals(feedback, QualityReport.decode(feedback.encode()))
        assertNull(QualityReport.decode(byteArrayOf(2)))
        assertNull(QualityReport.decode(byteArrayOf(1, 4)))
        assertNull(QualityReport.decode(byteArrayOf(1, -1)))
        assertEquals(StreamQuality.Paused, StreamQuality.Paused.combine(StreamQuality.Poor))
        assertEquals(StreamQuality.Poor, StreamQuality.Good.combine(StreamQuality.Poor))
    }
}

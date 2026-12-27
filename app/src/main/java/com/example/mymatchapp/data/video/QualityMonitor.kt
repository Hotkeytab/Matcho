package com.example.mymatchapp.data.video

import android.os.SystemClock
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.webrtc.DataChannel
import org.webrtc.PeerConnection
import org.webrtc.RTCStats
import org.webrtc.RTCStatsReport
import org.webrtc.RtpParameters
import org.webrtc.RtpSender
import kotlin.coroutines.resume

private fun RTCStats.number(key: String) = (members[key] as? Number)?.toDouble()?.takeIf { it.isFinite() }

private fun RTCStats.shortSide(): Int? {
    val width = number("frameWidth")?.toInt() ?: return null
    val height = number("frameHeight")?.toInt() ?: return null
    return minOf(width, height).takeIf { it > 0 }
}

internal fun RtpSender.applyLimit(limit: VideoLimit): Boolean {
    val params = parameters
    params.degradationPreference = RtpParameters.DegradationPreference.BALANCED
    params.encodings.forEach {
        it.maxFramerate = limit.fps
        it.maxBitrateBps = limit.bitrate
        it.scaleResolutionDownBy = limit.divisor
    }
    return params.encodings.isNotEmpty() && setParameters(params)
}

private data class PeerReport(val time: Long, val value: QualityReport)

/** Un moniteur par salle. Les opérations natives sont sérialisées avec la fermeture. */
internal class QualityMonitor(private val pc: PeerConnection, private val sender: RtpSender) {
    private val adaptation = AdaptiveVideo()
    private var applied = VideoLimit.HD
    private var previous: Reception? = null
    private val encoding = FrameProgress()
    private val decoding = FrameProgress()
    private var closed = false
    @Volatile private var remote: PeerReport? = null

    // Canal négocié avant l'offre, facultatif et sans retransmission en cas de perte.
    private val channel = runCatching {
        pc.createDataChannel("matcho-quality-v1", DataChannel.Init().apply {
            negotiated = true
            id = 12
            ordered = false
            maxRetransmits = 0
        })?.apply {
            registerObserver(object : DataChannel.Observer {
                override fun onBufferedAmountChange(previousAmount: Long) = Unit
                override fun onStateChange() = Unit
                override fun onMessage(buffer: DataChannel.Buffer) {
                    if (!buffer.binary || buffer.data.remaining() != 2) return
                    val report = QualityReport.decode(ByteArray(2).also { buffer.data.get(it) }) ?: return
                    remote = PeerReport(SystemClock.elapsedRealtime(), report)
                }
            })
        }
    }.getOrNull()

    suspend fun measure(cameraOn: Boolean): CallQuality {
        return try {
            val report = withTimeoutOrNull(1_500) {
                suspendCancellableCoroutine<RTCStatsReport> { cont ->
                    synchronized(this@QualityMonitor) {
                        if (closed) cont.cancel() else pc.getStats { cont.resume(it) }
                    }
                }
            } ?: return CallQuality()
            evaluate(report.statsMap, cameraOn)
        } catch (e: CancellationException) {
            throw e
        } catch (_: RuntimeException) {
            // Les mesures sont facultatives, un échec ne doit pas interrompre l'appel.
            CallQuality()
        }
    }

    @Synchronized
    private fun evaluate(stats: Map<String, RTCStats>, cameraOn: Boolean): CallQuality {
        if (closed) return CallQuality()
        fun video(type: String) = stats.values.firstOrNull {
            it.type == type && (it.members["kind"] ?: it.members["mediaType"]) == "video"
        }
        val transport = stats.values.firstOrNull { it.type == "transport" && it.members["selectedCandidatePairId"] != null }
        val pair = (transport?.members?.get("selectedCandidatePairId") as? String)?.let(stats::get)
            ?: stats.values.firstOrNull { it.type == "candidate-pair" && it.members["nominated"] == true && it.members["state"] == "succeeded" }
        val outgoing = video("outbound-rtp")
        val incoming = video("inbound-rtp")
        val feedback = video("remote-inbound-rtp")
        val sentLoss = feedback?.number("fractionLost")?.takeIf { it in 0.0..1.0 }
        val available = pair?.number("availableOutgoingBitrate")?.takeIf { it >= 0 }?.div(1000)
        val reason = outgoing?.members?.get("qualityLimitationReason")
        if (cameraOn && outgoing != null) {
            val limit = adaptation.update(VideoSample(available, sentLoss, reason == "cpu", reason == "bandwidth"))
            if (limit != applied) runCatching {
                if (sender.applyLimit(limit)) applied = limit
            }
        }

        val reception = incoming?.let {
            Reception(it.id, it.number("packetsReceived")?.toLong() ?: 0,
                it.number("packetsLost")?.toLong() ?: 0, it.number("freezeCount")?.toLong() ?: 0)
        }
        val froze = previous?.let { it.id == reception?.id && reception.freezes > it.freezes } == true
        val receivedLoss = reception?.lossSince(previous)
        previous = reception
        val now = SystemClock.elapsedRealtime()
        val stalledOut = encoding.stalled(outgoing?.number("framesEncoded")?.toLong()?.takeIf { cameraOn }, now)
        val stalledIn = decoding.stalled(incoming?.number("framesDecoded")?.toLong(), now)
        val sentHeight = outgoing?.shortSide()?.takeIf { cameraOn && !stalledOut }
        val receivedHeight = incoming?.shortSide()?.takeUnless { stalledIn }
        val sent = if (!cameraOn) StreamQuality.Paused else streamQuality(sentHeight, sentLoss, stalledOut)
        val received = streamQuality(receivedHeight, receivedLoss, froze || stalledIn)
        runCatching {
            if (channel != null && channel.state() == DataChannel.State.OPEN && channel.bufferedAmount() == 0L) {
                channel.send(DataChannel.Buffer(ByteBuffer.wrap(QualityReport(sent, received).encode()), true))
            }
        }
        // Un retour du partenaire informe l'affichage uniquement, jamais l'encodeur.
        val peer = remote?.takeIf { SystemClock.elapsedRealtime() - it.time < 6_000 }?.value
        val other = received.combine(peer?.sent ?: StreamQuality.Unknown)
        return CallQuality(
            outgoing = sent.combine(peer?.received ?: StreamQuality.Unknown),
            incoming = other,
            outgoingHeight = sentHeight,
            incomingHeight = receivedHeight.takeUnless { other == StreamQuality.Paused },
            latencyMs = pair?.number("currentRoundTripTime")?.let { (it * 1000).toInt() },
        )
    }

    @Synchronized
    fun close() {
        closed = true
        channel?.let {
            runCatching { it.unregisterObserver() }
            runCatching { it.dispose() }
        }
    }
}

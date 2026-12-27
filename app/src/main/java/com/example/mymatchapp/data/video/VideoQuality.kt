package com.example.mymatchapp.data.video

/** Qualité du trajet d'un flux, pas un diagnostic du fournisseur d'accès. */
enum class StreamQuality(val code: Int) {
    Unknown(0), Good(1), Fair(2), Poor(3), Paused(4);

    fun combine(other: StreamQuality): StreamQuality = if (code >= other.code) this else other
}

data class CallQuality(
    val outgoing: StreamQuality = StreamQuality.Unknown,
    val incoming: StreamQuality = StreamQuality.Unknown,
    val outgoingHeight: Int? = null,
    val incomingHeight: Int? = null,
    val latencyMs: Int? = null,
    val reconnecting: Boolean = false,
)

internal enum class VideoLimit(val divisor: Double, val fps: Int, val bitrate: Int?) {
    HD(1.0, 30, null),
    Standard(4.0 / 3, 24, 1_100_000),
    Reduced(2.0, 18, 550_000),
    Low(3.0, 12, 240_000),
    Minimum(5.0, 10, 110_000),
}

internal data class VideoSample(
    val availableKbps: Double? = null,
    val loss: Double? = null,
    val cpuLimited: Boolean = false,
    val bandwidthLimited: Boolean = false,
)

/** Une baisse est immédiate. Pour remonter, exiger trois mesures favorables par palier. */
internal class AdaptiveVideo {
    private var current = VideoLimit.HD
    private var stable = 0

    fun update(sample: VideoSample): VideoLimit {
        val kbps = sample.availableKbps
        val loss = sample.loss ?: 0.0
        val target = when {
            (kbps != null && kbps < 200) || loss >= .20 -> VideoLimit.Minimum
            (kbps != null && kbps < 410) || loss >= .10 -> VideoLimit.Low
            (kbps != null && kbps < 800) || loss >= .05 || sample.cpuLimited -> VideoLimit.Reduced
            (kbps != null && kbps < 1400) || loss >= .025 || sample.bandwidthLimited -> VideoLimit.Standard
            kbps == null && sample.loss == null -> current
            else -> VideoLimit.HD
        }
        when {
            target.ordinal >= current.ordinal -> {
                current = target
                stable = 0
            }
            ++stable >= 3 -> {
                current = VideoLimit.entries[current.ordinal - 1]
                stable = 0
            }
        }
        return current
    }
}

internal fun streamQuality(shortSide: Int?, loss: Double?, stalled: Boolean = false): StreamQuality = when {
    stalled || (loss != null && loss >= .08) || (shortSide != null && shortSide < 300) -> StreamQuality.Poor
    (loss != null && loss >= .025) || (shortSide != null && shortSide < 500) -> StreamQuality.Fair
    shortSide != null -> StreamQuality.Good
    else -> StreamQuality.Unknown
}

internal data class Reception(val id: String, val received: Long, val lost: Long, val freezes: Long) {
    fun lossSince(previous: Reception?): Double? {
        if (previous == null || previous.id != id || received < previous.received) return null
        val missing = (lost - previous.lost).coerceAtLeast(0)
        val total = received - previous.received + missing
        return if (total >= 10) missing.toDouble() / total else null
    }
}

/** Deux octets par relevé, uniquement des niveaux. Aucun identifiant ni donnée réseau. */
internal data class QualityReport(val sent: StreamQuality, val received: StreamQuality) {
    fun encode() = byteArrayOf(sent.code.toByte(), received.code.toByte())

    companion object {
        fun decode(bytes: ByteArray): QualityReport? {
            if (bytes.size != 2) return null
            val sent = StreamQuality.entries.firstOrNull { it.code == bytes[0].toInt() } ?: return null
            val received = StreamQuality.entries.firstOrNull { it.code == bytes[1].toInt() } ?: return null
            if (received == StreamQuality.Paused) return null
            return QualityReport(sent, received)
        }
    }
}

/** Une définition conservée dans les statistiques ne garantit pas de nouvelles images. */
internal class FrameProgress {
    private var count: Long? = null
    private var changedAt = 0L

    fun stalled(frames: Long?, nowMs: Long): Boolean {
        if (frames == null || frames != count) {
            count = frames
            changedAt = nowMs
            return false
        }
        return nowMs - changedAt >= 4_000L
    }
}

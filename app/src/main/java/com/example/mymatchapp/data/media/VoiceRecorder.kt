package com.example.mymatchapp.data.media

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Enregistre un message vocal au format exigé par le backend : WAV PCM mono 16 bits little-endian,
 * 16 kHz, en-tête standard de 44 octets sans bloc supplémentaire, 60 s maximum (~1,9 Mio < 6 Mio).
 * L'audio reste en mémoire : aucun fichier temporaire.
 */
class VoiceRecorder {

    /** Niveau sonore 0..1 pour l'onde animée pendant l'enregistrement. */
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private val _elapsedMs = MutableStateFlow(0L)
    val elapsedMs: StateFlow<Long> = _elapsedMs.asStateFlow()

    @Volatile private var stopRequested = false

    @Volatile var paused = false
        private set

    fun reset() {
        paused = false
        stopRequested = false
        _elapsedMs.value = 0
    }

    fun togglePause() { paused = !paused }

    fun stop() {
        stopRequested = true
    }

    /**
     * Enregistre jusqu'à [stop], annulation de la coroutine (renvoie null) ou 60 s.
     * Nécessite la permission RECORD_AUDIO (vérifiée par l'appelant).
     */
    @SuppressLint("MissingPermission")
    suspend fun record(): ByteArray? = withContext(Dispatchers.IO) {
        val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION, SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuffer, SAMPLE_RATE / 5 * 2),
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return@withContext null
        }
        val pcm = ByteArrayOutputStream()
        val chunk = ShortArray(SAMPLE_RATE / 20) // 50 ms
        val bytes = ByteBuffer.allocate(chunk.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        try {
            recorder.startRecording()
            while (coroutineContext.isActive && !stopRequested && pcm.size() < MAX_PCM_BYTES) {
                if (paused) {
                    recorder.stop()
                    _level.value = 0f
                    while (paused && !stopRequested) kotlinx.coroutines.delay(50)
                    if (stopRequested) break
                    recorder.startRecording()
                }
                val read = recorder.read(chunk, 0, minOf(chunk.size, (MAX_PCM_BYTES - pcm.size()) / 2))
                check(read > 0) { "Microphone indisponible" }
                bytes.clear()
                var sum = 0.0
                for (i in 0 until read) {
                    bytes.putShort(chunk[i])
                    sum += chunk[i].toDouble() * chunk[i]
                }
                pcm.write(bytes.array(), 0, read * 2)
                _level.value = (sqrt(sum / read) / 6_000.0).toFloat().coerceIn(0f, 1f)
                _elapsedMs.value = pcm.size() * 1000L / (SAMPLE_RATE * 2)
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
            _level.value = 0f
        }
        if (!coroutineContext.isActive) return@withContext null
        val data = pcm.toByteArray()
        // Moins d'une demi-seconde : appui accidentel.
        if (data.size < SAMPLE_RATE) null else wav(data)
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val MAX_SECONDS = 60
        private const val MAX_PCM_BYTES = SAMPLE_RATE * 2 * MAX_SECONDS

        /** Durée en secondes d'un WAV produit par cette classe (en-tête de 44 octets). */
        fun durationSeconds(wav: ByteArray): Int = ((wav.size - 44).coerceAtLeast(0) / (SAMPLE_RATE * 2))

        /** Enveloppe [pcm] dans un en-tête RIFF/WAVE de 44 octets. */
        fun wav(pcm: ByteArray): ByteArray {
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray()); putInt(36 + pcm.size); put("WAVE".toByteArray())
                put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
                putInt(SAMPLE_RATE); putInt(SAMPLE_RATE * 2); putShort(2); putShort(16)
                put("data".toByteArray()); putInt(pcm.size)
            }
            return header.array() + pcm
        }

        /** Amplitudes normalisées (0..1) pour dessiner la forme d'onde d'un message vocal. */
        fun waveform(wav: ByteArray, bars: Int = 36): List<Float> {
            val samples = (wav.size - 44) / 2
            if (samples <= 0) return List(bars) { 0.1f }
            val buffer = ByteBuffer.wrap(wav, 44, wav.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val per = (samples / bars).coerceAtLeast(1)
            val peaks = List(bars) { b ->
                var peak = 0
                val start = b * per
                for (i in start until minOf(start + per, samples)) peak = maxOf(peak, abs(buffer.get(i).toInt()))
                peak.toFloat()
            }
            val max = peaks.max().coerceAtLeast(1f)
            return peaks.map { (it / max).coerceIn(0.08f, 1f) }
        }
    }
}

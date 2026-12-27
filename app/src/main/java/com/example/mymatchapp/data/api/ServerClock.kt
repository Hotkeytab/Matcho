package com.example.mymatchapp.data.api

import android.os.SystemClock

/** Une référence serveur en mémoire. Les changements de date ou de fuseau du téléphone
 * ne modifient pas les délais. Une réponse lente ne doit pas reculer la référence. */
internal class ServerClock(private val elapsed: () -> Long = SystemClock::elapsedRealtime) {
    private data class Reference(val serverMillis: Long, val elapsedMillis: Long)
    @Volatile private var reference: Reference? = null

    @Synchronized fun update(serverMillis: Long) {
        if (serverMillis <= 0) return
        val old = reference
        if (old == null || serverMillis >= old.serverMillis) {
            reference = Reference(serverMillis, elapsed())
        }
    }

    fun now(): Long? = reference?.let { it.serverMillis + (elapsed() - it.elapsedMillis) }
}

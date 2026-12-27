package com.example.mymatchapp.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.example.mymatchapp.data.api.MatchoApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Chargeur d'images privées (photos de profil, photos de conversation) : elles exigent le JWT,
 * donc pas d'URL publique. Les octets passent par [MatchoApi] (Bearer + renouvellement sur 401),
 * sont décodés sous-échantillonnés puis gardés dans un cache mémoire. Rien n'est écrit sur disque.
 */
class PrivateImages(private val api: MatchoApi) {

    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val locks = HashMap<String, Mutex>()

    /** GIF animés : octets bruts (décodés image par image à l'affichage), 16 Mio au plus. */
    private val raw = object : LruCache<String, ByteArray>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray) = value.size
    }

    fun cachedBytes(path: String): ByteArray? = raw.get(path)

    /** Octets bruts de [path] (GIF) ; null si absent ou illisible. */
    suspend fun bytes(path: String): ByteArray? {
        raw.get(path)?.let { return it }
        val lock = synchronized(locks) { locks.getOrPut("raw:$path") { Mutex() } }
        return lock.withLock {
            raw.get(path) ?: runCatching { api.bytes(path) }.getOrNull()?.also { raw.put(path, it) }
        }
    }

    fun cached(path: String, maxSide: Int): Bitmap? = cache.get(key(path, maxSide))

    /** Charge [path] (ex. /api/photo/12 ou /api/media/34) ; null si absent ou illisible. */
    suspend fun load(path: String, maxSide: Int): Bitmap? {
        val key = key(path, maxSide)
        cache.get(key)?.let { return it }
        val lock = synchronized(locks) { locks.getOrPut(key) { Mutex() } }
        return lock.withLock {
            cache.get(key) ?: runCatching { decode(api.bytes(path), maxSide) }.getOrNull()?.also { cache.put(key, it) }
        }
    }

    /** À appeler après un changement de photo de profil. */
    fun invalidate(path: String) {
        raw.remove(path)
        cache.snapshot().keys.filter { it.startsWith("$path@") }.forEach(cache::remove)
    }

    fun clear() {
        cache.evictAll()
        raw.evictAll()
    }

    private fun key(path: String, maxSide: Int) = "$path@$maxSide"

    private suspend fun decode(bytes: ByteArray, maxSide: Int): Bitmap? = withContext(Dispatchers.Default) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}

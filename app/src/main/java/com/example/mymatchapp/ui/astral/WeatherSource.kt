package com.example.mymatchapp.ui.astral

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/** Dernière météo connue d'une zone arrondie (~10 km), gardée sur le téléphone. */
internal data class WeatherReading(
    val zone: String, val weather: Weather, val fetchedAt: Long, val until: Long,
    val lastModified: String?, val previous: Weather?,
)

/**
 * Météo de la mascotte (MET Norway, gratuit, sans compte, données CC BY 4.0). Elle est demandée
 * d'abord au serveur Matcho, qui partage une seule prévision par zone entre tous ses membres ; si
 * le serveur ne répond pas, l'application interroge MET Norway directement. Seule une position
 * arrondie à 0,1° est envoyée, au plus une fois par heure, et seulement avec la permission de
 * position approximative. Toute panne laisse la mascotte normale.
 */
internal class WeatherSource(
    private val prefs: SharedPreferences,
    private val server: (suspend (lat: Double, lon: Double) -> Response)? = null,
    private val fetch: suspend (lat: Double, lon: Double, ifModifiedSince: String?) -> Response = ::metNorway,
) {
    /** Réponse HTTP réduite : 200 avec météo, 304 inchangé, autre code ou panne réseau. */
    data class Response(val code: Int, val weather: Weather? = null, val expires: Long? = null, val lastModified: String? = null)

    fun cached(): WeatherReading? {
        val zone = prefs.getString(ZONE, null) ?: return null
        val name = prefs.getString(KIND, null) ?: return null
        return WeatherReading(zone, runCatching { Weather.valueOf(name) }.getOrNull() ?: return null,
            prefs.getLong(FETCHED, 0L), prefs.getLong(UNTIL, 0L), prefs.getString(MODIFIED, null),
            prefs.getString(PREVIOUS, null)?.let { runCatching { Weather.valueOf(it) }.getOrNull() })
    }

    /** Météo actuelle pour [lat]/[lon], en réutilisant le cache tant qu'il est valable. */
    suspend fun current(lat: Double, lon: Double, now: Long): WeatherReading? {
        val zone = zoneOf(lat, lon)
        val cached = cached()?.takeIf { it.zone == zone }
        // Au plus une requête par heure, et pas avant la date d'expiration annoncée.
        if (cached != null && (now - cached.fetchedAt < HOUR || now < cached.until)) return cached
        val (rLat, rLon) = zone.split(',').map { it.toDouble() }
        // Serveur Matcho d'abord (prévision partagée par zone), MET Norway en direct en secours.
        val shared = server?.let { runCatching { it(rLat, rLon) }.getOrNull() }?.takeIf { it.code == 200 && it.weather != null }
        val response = shared ?: runCatching { fetch(rLat, rLon, cached?.lastModified) }.getOrElse { Response(-1) }
        val reading = when {
            response.code == 200 && response.weather != null -> WeatherReading(zone, response.weather, now,
                maxOf(response.expires ?: 0L, now + HOUR), response.lastModified,
                cached?.weather?.takeIf { it != response.weather } ?: cached?.previous)
            response.code == 304 && cached != null -> cached.copy(fetchedAt = now, until = maxOf(response.expires ?: 0L, now + HOUR))
            // Panne : la dernière météo reste valable trois heures, puis plus rien.
            cached != null && now - cached.fetchedAt < 3 * HOUR -> return cached
            else -> return null
        }
        prefs.edit().putString(ZONE, reading.zone).putString(KIND, reading.weather.name)
            .putLong(FETCHED, reading.fetchedAt).putLong(UNTIL, reading.until)
            .putString(MODIFIED, reading.lastModified).putString(PREVIOUS, reading.previous?.name).apply()
        return reading
    }

    companion object {
        const val HOUR = 3_600_000L
        private const val ZONE = "weather_zone"
        private const val KIND = "weather_kind"
        private const val FETCHED = "weather_fetched"
        private const val UNTIL = "weather_until"
        private const val MODIFIED = "weather_modified"
        private const val PREVIOUS = "weather_previous"

        /** Arrondi à 0,1° (~10 km) : plusieurs utilisateurs proches partagent la même zone. */
        fun zoneOf(lat: Double, lon: Double): String =
            String.format(Locale.ROOT, "%.1f,%.1f", (lat * 10).roundToInt() / 10.0, (lon * 10).roundToInt() / 10.0)

        private val client by lazy {
            OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS)
                .callTimeout(12, TimeUnit.SECONDS).build()
        }

        /** Identifiant d'application exigé par MET Norway (pas de donnée utilisateur). */
        private const val AGENT = "MatchoAndroid/1.0 (mascotte meteo)"

        suspend fun metNorway(lat: Double, lon: Double, ifModifiedSince: String?): Response = withContext(Dispatchers.IO) {
            val url = "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=$lat&lon=$lon"
            val request = Request.Builder().url(url).header("User-Agent", AGENT)
                .apply { if (ifModifiedSince != null) header("If-Modified-Since", ifModifiedSince) }.build()
            client.newCall(request).execute().use { r ->
                val expires = r.headers.getDate("Expires")?.time
                when (r.code) {
                    200 -> Response(200, parse(r.body.string()), expires, r.header("Last-Modified"))
                    304 -> Response(304, null, expires)
                    else -> Response(r.code)
                }
            }
        }

        /** Réponse du serveur Matcho convertie en météo de la mascotte. */
        fun fromServer(w: com.example.mymatchapp.data.api.ZoneWeather): Response {
            val weather = Ambience.classify(w.symbol, w.temperature, w.wind)
            return if (w.symbol == null && w.temperature == null) Response(-1) else Response(200, weather, w.expires.takeIf { it > 0 })
        }

        /** Premier pas de temps de la prévision « compact ». */
        fun parse(json: String): Weather? = runCatching {
            val first = Json.parseToJsonElement(json).jsonObject["properties"]!!.jsonObject["timeseries"]!!.jsonArray[0].jsonObject
            val data = first["data"]!!.jsonObject
            val details = data["instant"]!!.jsonObject["details"]!!.jsonObject
            val symbol = (data["next_1_hours"] ?: data["next_6_hours"])?.jsonObject?.get("summary")?.jsonObject
                ?.get("symbol_code")?.jsonPrimitive?.content
            Ambience.classify(symbol, details["air_temperature"]?.jsonPrimitive?.doubleOrNull,
                details["wind_speed"]?.jsonPrimitive?.doubleOrNull)
        }.getOrNull()

        fun permitted(context: Context) = ContextCompat.checkSelfPermission(context,
            Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        /** Position approximative récente, ou une mesure réseau rapide (10 s au plus). */
        @SuppressLint("MissingPermission") // vérifiée par permitted() juste avant
        suspend fun locate(context: Context): Location? {
            if (!permitted(context)) return null
            val manager = context.getSystemService(LocationManager::class.java) ?: return null
            val providers = runCatching { manager.getProviders(true) }.getOrDefault(emptyList())
            val known = providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
                .maxByOrNull { it.time }
            if (known != null && System.currentTimeMillis() - known.time < 6 * HOUR) return known
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || LocationManager.NETWORK_PROVIDER !in providers) return known
            return withTimeoutOrNull(10_000) {
                suspendCancellableCoroutine { cont ->
                    val cancel = CancellationSignal()
                    cont.invokeOnCancellation { cancel.cancel() }
                    runCatching {
                        manager.getCurrentLocation(LocationManager.NETWORK_PROVIDER, cancel, context.mainExecutor) {
                            if (cont.isActive) cont.resume(it)
                        }
                    }.onFailure { if (cont.isActive) cont.resume(null) }
                }
            } ?: known
        }
    }
}

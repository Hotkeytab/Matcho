package com.example.mymatchapp

import com.example.mymatchapp.ui.astral.Ambience
import com.example.mymatchapp.ui.astral.Effect
import com.example.mymatchapp.ui.astral.Props
import com.example.mymatchapp.ui.astral.Rub
import com.example.mymatchapp.ui.astral.Weather
import com.example.mymatchapp.ui.astral.WeatherSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AmbienceTest {
    @Test fun seasonsFollowTheCalendar() {
        assertEquals(Props.SANTA, Ambience.seasonHat(12, 25))
        assertEquals(Props.PARTY, Ambience.seasonHat(12, 31))
        assertEquals(Props.PARTY, Ambience.seasonHat(1, 1))
        assertEquals(Props.WITCH, Ambience.seasonHat(10, 31))
        assertNull(Ambience.seasonHat(12, 28))
        assertNull(Ambience.seasonHat(7, 14))
        assertEquals(Effect.Hearts, Ambience.seasonEffect(2, 14))
        assertEquals(Effect.Confetti, Ambience.seasonEffect(1, 1))
        assertNull(Ambience.seasonEffect(3, 3))
    }

    @Test fun propsByWeatherAndSeasonalHatWins() {
        assertEquals(setOf(Props.UMBRELLA), Ambience.props(Weather.Rain, null))
        assertEquals(setOf(Props.BEANIE, Props.SCARF), Ambience.props(Weather.Snow, null))
        assertEquals(setOf(Props.SANTA, Props.SCARF), Ambience.props(Weather.Snow, Props.SANTA))
        assertEquals(setOf(Props.FAN), Ambience.props(Weather.Hot, null))
        assertEquals(setOf(Props.SHADES), Ambience.props(Weather.Sun, null))
        assertEquals(emptySet<String>(), Ambience.props(null, null))
    }

    @Test fun classifiesMetNorwaySymbols() {
        assertEquals(Weather.Storm, Ambience.classify("heavyrainandthunder", 12.0, 3.0))
        assertEquals(Weather.Snow, Ambience.classify("lightsnowshowers_day", -2.0, 2.0))
        assertEquals(Weather.Snow, Ambience.classify("sleet", 1.0, 2.0))
        assertEquals(Weather.Rain, Ambience.classify("rainshowers_night", 9.0, 2.0))
        assertEquals(Weather.Fog, Ambience.classify("fog", 5.0, 1.0))
        assertEquals(Weather.Hot, Ambience.classify("clearsky_day", 33.0, 1.0))
        assertEquals(Weather.Cold, Ambience.classify("cloudy", -4.0, 1.0))
        assertEquals(Weather.Wind, Ambience.classify("cloudy", 10.0, 14.0))
        assertEquals(Weather.Sun, Ambience.classify("fair_day", 22.0, 2.0))
        assertEquals(Weather.Clear, Ambience.classify("clearsky_night", 22.0, 2.0))
        assertEquals(Weather.Clear, Ambience.classify(null, null, null))
        assertNotNull(Ambience.tip(Weather.Rain, 1))
        assertNull(Ambience.tip(Weather.Clear, 1))
    }

    @Test fun rubNeedsQuickBackAndForth() {
        val rub = Rub()
        // Un glissement continu n'est pas une chatouille.
        repeat(10) { assertFalse(rub.move(8f, 0f, it * 16L)) }
        assertFalse(rub.tickling)
        // Allers-retours rapides : trois demi-tours en moins d'une seconde.
        rub.reset()
        var t = 0L
        for (d in listOf(10f, -10f, 10f, -10f)) { rub.move(d, 0f, t); t += 120 }
        assertTrue(rub.tickling)
        // Trop lents (un demi-tour par seconde et demie) : rien.
        rub.reset()
        t = 0
        for (d in listOf(10f, -10f, 10f, -10f, 10f)) { rub.move(d, 0f, t); t += 1500 }
        assertFalse(rub.tickling)
        // Les tremblements minuscules ne comptent pas.
        rub.reset()
        for (d in listOf(1f, -1f, 1f, -1f, 1f)) rub.move(d, 0f, 0)
        assertFalse(rub.tickling)
    }

    @Test fun parsesCompactForecastAndRoundsZone() {
        val json = """{"properties":{"timeseries":[{"time":"2026-12-25T12:00:00Z","data":{"instant":{"details":
            {"air_temperature":-3.1,"wind_speed":2.4}},"next_1_hours":{"summary":{"symbol_code":"snow"}}}}]}}"""
        assertEquals(Weather.Snow, WeatherSource.parse(json))
        assertNull(WeatherSource.parse("{}"))
        assertEquals("48.9,2.4", WeatherSource.zoneOf(48.8566, 2.3522))
        assertEquals("-33.9,151.2", WeatherSource.zoneOf(-33.8688, 151.2093))
    }

    @Test fun fetchesAtMostHourlyAndSurvivesOutages() = runBlocking {
        val hour = WeatherSource.HOUR
        val calls = mutableListOf<Pair<String, String?>>()
        var next = WeatherSource.Response(200, Weather.Rain, expires = 0L, lastModified = "LM1")
        val source = WeatherSource(FakePrefs()) { lat, lon, since -> calls += "$lat,$lon" to since; next }
        val first = source.current(48.8566, 2.3522, 0L)!!
        assertEquals(Weather.Rain, first.weather)
        assertEquals(listOf("48.9,2.4" to null), calls)
        // Moins d'une heure après, même zone : aucune requête.
        source.current(48.86, 2.36, hour - 1)
        assertEquals(1, calls.size)
        // Une heure après : requête conditionnelle, 304 garde la météo.
        next = WeatherSource.Response(304)
        assertEquals(Weather.Rain, source.current(48.86, 2.36, hour + 1)!!.weather)
        assertEquals("48.9,2.4" to "LM1", calls.last())
        // Nouvelle météo : l'ancienne est gardée pour l'arc-en-ciel.
        next = WeatherSource.Response(200, Weather.Sun, lastModified = "LM2")
        val sunny = source.current(48.86, 2.36, 3 * hour)!!
        assertEquals(Weather.Sun, sunny.weather)
        assertEquals(Weather.Rain, sunny.previous)
        // Panne : la dernière météo reste trois heures, puis plus rien.
        next = WeatherSource.Response(-1)
        assertEquals(Weather.Sun, source.current(48.86, 2.36, 4 * hour + 1)?.weather)
        assertNull(source.current(48.86, 2.36, 6 * hour + 1))
        // Autre zone : nouvelle requête sans date conditionnelle.
        next = WeatherSource.Response(200, Weather.Snow)
        assertEquals(Weather.Snow, source.current(45.76, 4.84, 7 * hour)!!.weather)
        assertEquals("45.8,4.8" to null, calls.last())
    }

    @Test fun asksMatchoServerFirstThenFallsBackToMetNorway() = runBlocking {
        val hour = WeatherSource.HOUR
        val asked = mutableListOf<String>()
        var serverUp = true
        val direct = mutableListOf<String>()
        val source = WeatherSource(FakePrefs(), server = { lat, lon ->
            asked += "$lat,$lon"
            if (!serverUp) throw java.io.IOException("serveur injoignable")
            WeatherSource.fromServer(com.example.mymatchapp.data.api.ZoneWeather("48.9,2.4", "rain", 9.0, 3.0, 0L, 2 * hour))
        }) { lat, lon, _ -> direct += "$lat,$lon"; WeatherSource.Response(200, Weather.Sun) }
        // Le serveur reçoit seulement la zone arrondie, et MET Norway n'est pas appelé.
        assertEquals(Weather.Rain, source.current(48.8566, 2.3522, 0L)!!.weather)
        assertEquals(listOf("48.9,2.4"), asked)
        assertTrue(direct.isEmpty())
        // Serveur en panne : repli direct sur MET Norway, sans bloquer la mascotte.
        serverUp = false
        assertEquals(Weather.Sun, source.current(48.86, 2.36, 3 * hour)!!.weather)
        assertEquals(listOf("48.9,2.4"), direct)
        // Réponse vide du serveur : traitée comme une panne.
        assertEquals(-1, WeatherSource.fromServer(com.example.mymatchapp.data.api.ZoneWeather("0.0,0.0")).code)
    }
}

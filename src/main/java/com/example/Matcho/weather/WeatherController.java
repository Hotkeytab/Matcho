package com.example.Matcho.weather;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Météo de la mascotte, partagée par zone. Réservée aux membres connectés (règle générale /api/**)
 * et comptée par le quota HTTP global. La position reçue est immédiatement arrondie et n'est jamais
 * enregistrée avec le compte.
 */
@RestController
@RequestMapping("/api/weather")
public class WeatherController {
    private final WeatherService weather;

    WeatherController(WeatherService weather) {
        this.weather = weather;
    }

    @GetMapping
    public ResponseEntity<WeatherService.Forecast> forecast(@RequestParam double lat, @RequestParam double lon) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(weather.forecast(lat, lon));
    }
}

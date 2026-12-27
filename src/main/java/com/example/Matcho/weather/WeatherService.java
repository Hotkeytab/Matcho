package com.example.Matcho.weather;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/**
 * Météo partagée par zone de 0,1° : tous les membres d'une même ville reçoivent la même prévision,
 * et le serveur n'interroge MET Norway qu'une fois par zone, au plus une fois par heure et jamais
 * avant la date d'expiration annoncée. Une seule requête part à la fois pour une zone donnée, le
 * débit global reste sous la limite du service, et une panne laisse servir la dernière prévision
 * pendant trois heures. Ni la position exacte ni l'identité des membres ne sont conservées ou
 * journalisées.
 */
@Service
public class WeatherService {
    static final long HOUR = 3_600_000L;
    /** Débit maximal vers MET Norway, toutes zones confondues (le service tolère 20 requêtes par seconde). */
    static final int PER_SECOND = 10;

    public record Forecast(String zone, String symbol, Double temperature, Double wind, long fetchedAt, long expires) {}

    private final WeatherFetcher fetcher;
    private final EntityManager db;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final boolean enabled;
    private final ConcurrentHashMap<String, WeatherZone> memory = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>();
    private long second = -1, sent;
    private long pausedUntil;

    @Autowired
    WeatherService(WeatherFetcher fetcher, EntityManager db, TransactionTemplate tx,
            @Value("${matcho.weather.enabled:true}") boolean enabled) {
        this(fetcher, db, tx, Clock.systemUTC(), enabled);
    }

    WeatherService(WeatherFetcher fetcher, EntityManager db, TransactionTemplate tx, Clock clock, boolean enabled) {
        this.fetcher = fetcher;
        this.db = db;
        this.tx = tx;
        this.clock = clock;
        this.enabled = enabled;
    }

    /** Zone arrondie à 0,1°, au format « lat,lon » (par exemple « 48.9,2.4 »). */
    static String zoneOf(double lat, double lon) {
        double a = Math.round(lat * 10) / 10.0, b = Math.round(lon * 10) / 10.0;
        return String.format(Locale.ROOT, "%.1f,%.1f", a == 0 ? 0.0 : a, b == 0 ? 0.0 : b);
    }

    public Forecast forecast(double lat, double lon) {
        if (!Double.isFinite(lat) || !Double.isFinite(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180)
            throw new ResponseStatusException(BAD_REQUEST);
        if (!enabled) throw new ResponseStatusException(SERVICE_UNAVAILABLE);
        String zone = zoneOf(lat, lon);
        long now = clock.millis();
        WeatherZone known = cached(zone);
        if (fresh(known, now)) return view(known);
        synchronized (locks.computeIfAbsent(zone, z -> new Object())) {
            // Un autre membre de la zone vient peut-être de la rafraîchir.
            known = cached(zone);
            if (fresh(known, now)) return view(known);
            var result = permit(now) ? call(zone, known) : WeatherFetcher.Result.failed(429);
            if (result.code() == 200 && (result.symbol() != null || result.temperature() != null)) {
                var next = new WeatherZone();
                next.zone = zone;
                next.symbol = result.symbol();
                next.temperature = result.temperature();
                next.wind = result.wind();
                next.lastModified = result.lastModified();
                return view(store(next, now, result.expires()));
            }
            if (result.code() == 304 && known != null) return view(store(known, now, result.expires()));
            if (result.code() == 429 || result.code() == 403) pause(now);
            // Panne : la dernière prévision reste servie trois heures.
            if (known != null && now - known.fetchedMillis < 3 * HOUR) return view(known);
            throw new ResponseStatusException(SERVICE_UNAVAILABLE);
        }
    }

    private WeatherFetcher.Result call(String zone, WeatherZone known) {
        String[] parts = zone.split(",");
        var result = fetcher.fetch(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]),
                known == null ? null : known.lastModified);
        if (result.code() != 200 && result.code() != 304)
            LoggerFactory.getLogger(WeatherService.class).warn("MET Norway HTTP {}", result.code());
        return result;
    }

    private boolean fresh(WeatherZone zone, long now) {
        return zone != null && now < Math.max(zone.expiresMillis, zone.fetchedMillis + HOUR);
    }

    private WeatherZone cached(String zone) {
        var known = memory.get(zone);
        if (known != null) return known;
        known = tx.execute(s -> db.find(WeatherZone.class, zone));
        if (known != null) memory.put(zone, known);
        return known;
    }

    private WeatherZone store(WeatherZone zone, long now, Long expires) {
        zone.fetchedMillis = now;
        zone.expiresMillis = Math.max(expires == null ? 0 : expires, now + HOUR);
        var saved = tx.execute(s -> db.merge(zone));
        memory.put(saved.zone, saved);
        return saved;
    }

    /** Débit global borné et pause de dix minutes si MET Norway signale un excès ou un refus. */
    private synchronized boolean permit(long now) {
        if (now < pausedUntil) return false;
        long current = now / 1000;
        if (current != second) {
            second = current;
            sent = 0;
        }
        return ++sent <= PER_SECOND;
    }

    private synchronized void pause(long now) {
        pausedUntil = Math.max(pausedUntil, now + 10 * 60_000L);
    }

    private static Forecast view(WeatherZone zone) {
        return new Forecast(zone.zone, zone.symbol, zone.temperature, zone.wind, zone.fetchedMillis, zone.expiresMillis);
    }
}

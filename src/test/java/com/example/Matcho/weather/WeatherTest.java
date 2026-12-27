package com.example.Matcho.weather;

import jakarta.persistence.EntityManager;
import java.time.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Météo partagée par zone : une seule requête MET Norway par zone, reprise sur panne, sans doublon. */
@SpringBootTest(properties = "matcho.mail.from=test@example.org")
@AutoConfigureMockMvc
class WeatherTest {
    @MockBean org.springframework.mail.javamail.JavaMailSender mail;
    @MockBean com.example.Matcho.messages.LocalTranslator translator;
    @MockBean WeatherFetcher fetcher;
    @Autowired MockMvc mvc;
    @Autowired EntityManager db;
    @Autowired TransactionTemplate tx;

    private static WeatherFetcher.Result rain(long expires) {
        return new WeatherFetcher.Result(200, "rain", 9.5, 4.0, expires, "Thu, 24 Dec 2026 10:00:00 GMT");
    }

    /** Horloge réglable pour simuler le passage des heures. */
    static class Hands extends Clock {
        long now = Instant.parse("2026-12-25T12:00:00Z").toEpochMilli();
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(now); }
    }

    @Test void membersOfTheSameZoneShareOneRequest() throws Exception {
        when(fetcher.fetch(anyDouble(), anyDouble(), any())).thenReturn(rain(System.currentTimeMillis() + 7_200_000L));
        // Deux membres du même quartier (arrondi 0,1°) : un seul appel vers MET Norway, avec la zone et non la position.
        mvc.perform(get("/api/weather?lat=48.8566&lon=2.3522").with(user("a")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.zone").value("48.9,2.4"))
                .andExpect(jsonPath("$.symbol").value("rain")).andExpect(jsonPath("$.temperature").value(9.5));
        mvc.perform(get("/api/weather?lat=48.87&lon=2.36").with(user("b"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.zone").value("48.9,2.4"));
        verify(fetcher, times(1)).fetch(eq(48.9), eq(2.4), isNull());
        // Une autre ville : une seconde requête.
        mvc.perform(get("/api/weather?lat=45.76&lon=4.83").with(user("a"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.zone").value("45.8,4.8"));
        verify(fetcher, times(2)).fetch(anyDouble(), anyDouble(), any());
    }

    @Test void requiresAccountAndValidCoordinates() throws Exception {
        mvc.perform(get("/api/weather?lat=1&lon=1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/weather?lat=91&lon=1").with(user("a"))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/weather?lat=abc&lon=1").with(user("a"))).andExpect(status().isBadRequest());
        verifyNoInteractions(fetcher);
    }

    @Test void respectsExpiryRevalidatesAndSurvivesOutages() {
        var clock = new Hands();
        var calls = new AtomicInteger();
        var replies = new LinkedBlockingQueue<WeatherFetcher.Result>();
        WeatherFetcher fake = (lat, lon, since) -> { calls.incrementAndGet(); return replies.remove(); };
        var service = new WeatherService(fake, db, tx, clock, true);
        replies.add(rain(clock.now + 2 * WeatherService.HOUR));
        assertEquals("rain", service.forecast(-33.86, 151.21).symbol());
        // Avant l'expiration annoncée (2 h) : aucune nouvelle requête.
        clock.now += 90 * 60_000L;
        assertEquals("rain", service.forecast(-33.86, 151.21).symbol());
        assertEquals(1, calls.get());
        // Après : revalidation, 304 inchangé.
        clock.now += 40 * 60_000L;
        replies.add(new WeatherFetcher.Result(304, null, null, null, null, null));
        assertEquals("rain", service.forecast(-33.86, 151.21).symbol());
        assertEquals(2, calls.get());
        // Panne réseau une heure plus tard : la dernière prévision reste servie.
        clock.now += 61 * 60_000L;
        replies.add(WeatherFetcher.Result.failed(-1));
        assertEquals("rain", service.forecast(-33.86, 151.21).symbol());
        // MET Norway refuse (429) : pause, pas de nouvel appel pendant dix minutes.
        clock.now += 2 * WeatherService.HOUR;
        replies.add(WeatherFetcher.Result.failed(429));
        assertThrows(ResponseStatusException.class, () -> service.forecast(-33.86, 151.21));
        int before = calls.get();
        clock.now += 60_000L;
        assertThrows(ResponseStatusException.class, () -> service.forecast(-33.86, 151.21));
        assertEquals(before, calls.get());
        // Redémarrage du serveur : la prévision enregistrée en base est relue sans appel.
        clock.now += 15 * 60_000L;
        replies.add(rain(clock.now + WeatherService.HOUR));
        service.forecast(-33.86, 151.21);
        int stored = calls.get();
        var restarted = new WeatherService(fake, db, tx, clock, true);
        assertEquals("rain", restarted.forecast(-33.86, 151.21).symbol());
        assertEquals(stored, calls.get());
    }

    @Test void concurrentMembersDoNotDuplicateTheRequest() throws Exception {
        var calls = new AtomicInteger();
        WeatherFetcher slow = (lat, lon, since) -> {
            calls.incrementAndGet();
            try { Thread.sleep(150); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            return rain(System.currentTimeMillis() + WeatherService.HOUR);
        };
        var service = new WeatherService(slow, db, tx, Clock.systemUTC(), true);
        var pool = Executors.newFixedThreadPool(8);
        var futures = new java.util.ArrayList<Future<WeatherService.Forecast>>();
        for (int i = 0; i < 8; i++) futures.add(pool.submit(() -> service.forecast(64.13, -21.9)));
        for (var f : futures) assertEquals("64.1,-21.9", f.get(5, TimeUnit.SECONDS).zone());
        pool.shutdown();
        assertEquals(1, calls.get());
    }

    @Test void zonesAreRounded() {
        assertEquals("0.0,0.0", WeatherService.zoneOf(-0.04, 0.04));
        assertEquals("-33.9,151.2", WeatherService.zoneOf(-33.86, 151.21));
    }
}

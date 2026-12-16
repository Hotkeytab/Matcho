package com.example.Matcho;

import com.example.Matcho.Config.Security.RateLimits;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static com.example.Matcho.Config.Security.RateLimits.Action.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Une horloge contrôlée permet de vérifier les bornes des fenêtres sans attente réelle. */
class RateLimitsTest {
    @Test void quotasAreIndependentAndExpire() {
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenReturn(Instant.EPOCH);
        var limits = new RateLimits(clock, new int[]{1,1,1,1,1,1,1,1,1,1});
        limits.check(LOGIN, "a");
        limits.check(REGISTER, "a");
        limits.check(LOGIN, "b");
        assertEquals(429, assertThrows(ResponseStatusException.class, () -> limits.check(LOGIN, "a")).getStatusCode().value());
        when(clock.instant()).thenReturn(Instant.EPOCH.plusSeconds(60));
        limits.check(LOGIN, "a");
        assertThrows(ResponseStatusException.class, () -> limits.check(REGISTER, "a"));
    }
}

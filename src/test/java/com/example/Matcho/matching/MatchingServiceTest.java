package com.example.Matcho.matching;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Vérifie l’appariement, les départs et la confidentialité des salles sans démarrer le serveur HTTP. */
class MatchingServiceTest {
    private final Incidents incidents = mock(Incidents.class);
    private final MatchingService service = new MatchingService(incidents, 60);

    @Test
    void thirdUserWaitsUntilAnotherArrives() {
        service.join(1);
        var first = service.join(2).orElseThrow();
        assertTrue(service.join(3).isEmpty());
        var second = service.join(4).orElseThrow();
        assertNotEquals(first.room(), second.room());
        assertEquals(3, second.peer());
        assertEquals(first, service.join(2).orElseThrow());
    }

    @Test
    void invalidReportDoesNotCloseCall() {
        service.join(1);
        var call = service.join(2).orElseThrow();
        assertThrows(ResponseStatusException.class, () -> service.report(2, call.room(), " "));
        verify(incidents, never()).save(any());
        assertEquals(call, service.join(2).orElseThrow());
    }

    @Test
    void invalidSignalDoesNotReachPeer() {
        service.join(1);
        var call = service.join(2).orElseThrow();
        var invalid = new MatchingService.Signal(null, "data");
        assertThrows(ResponseStatusException.class, () -> service.send(2, call.room(), invalid));
        assertTrue(service.receive(1, call.room()).isEmpty());
    }

    @Test
    void concurrentSearchesProduceDisjointPairs() throws Exception {
        var pool = java.util.concurrent.Executors.newFixedThreadPool(8);
        try {
            var tasks = java.util.stream.LongStream.range(1, 101)
                    .mapToObj(id -> pool.submit(() -> service.join(id))).toList();
            for (var task : tasks) task.get(5, java.util.concurrent.TimeUnit.SECONDS);
            var rooms = new java.util.HashSet<java.util.UUID>();
            for (long id = 1; id <= 100; id++) {
                var call = service.join(id).orElseThrow();
                var peer = service.join(call.peer()).orElseThrow();
                assertEquals(id, peer.peer());
                assertEquals(call.room(), peer.room());
                assertNotEquals(call.initiator(), peer.initiator());
                rooms.add(call.room());
            }
            assertEquals(50, rooms.size());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void inactivePeerExpiresDespiteKeepalive() {
        var clock = mock(java.time.Clock.class);
        var now = java.time.Instant.EPOCH;
        when(clock.instant()).thenReturn(now);
        var calls = new MatchingService(incidents, 60, clock);
        calls.join(1);
        var room = calls.join(2).orElseThrow().room();
        when(clock.instant()).thenReturn(now.plusSeconds(40));
        calls.receive(1, room);
        when(clock.instant()).thenReturn(now.plusSeconds(61));
        calls.expire();
        assertThrows(ResponseStatusException.class, () -> calls.receive(1, room));
        assertTrue(calls.join(3).isEmpty());
    }

    @Test
    void staleSwipeCannotCancelNewRoomOrDeliverOldMessages() {
        service.join(1);
        var room = service.join(2).orElseThrow().room();
        service.send(2, room, new MatchingService.Signal(MatchingService.Kind.TEXT, "private"));
        assertTrue(service.next(1, room).isEmpty());
        assertTrue(service.join(2).isEmpty());
        var next = service.join(3).orElseThrow();
        assertThrows(ResponseStatusException.class, () -> service.next(next.peer(), room));
        assertTrue(service.receive(next.peer(), next.room()).isEmpty());
    }
}

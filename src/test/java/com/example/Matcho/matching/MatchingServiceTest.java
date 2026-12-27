package com.example.Matcho.matching;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Vérifie l’appariement, les départs et la confidentialité des salles sans démarrer le serveur HTTP. */
class MatchingServiceTest {
    private final Incidents incidents = mock(Incidents.class);
    private final MatchDirectory directory = mock(MatchDirectory.class);
    private final MatchingService service = new MatchingService(incidents, 60, directory);

    @org.junit.jupiter.api.BeforeEach
    void defaults() {
        when(directory.lookup(anyLong(), anySet())).thenReturn(new SearchProfile(null, null, null,
                com.example.Matcho.social.Preferences.defaults(), java.util.Set.of()));
    }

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
        var calls = new MatchingService(incidents, 60, clock, directory);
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

    @Test void directCallKeepsSignalsUntilTheInviteeAttaches() {
        var call = service.direct(101,102,false);
        assertFalse(call.voice());
        var offer = new MatchingService.Signal(MatchingService.Kind.OFFER, "first");
        service.send(101,call.room(),offer);
        var received = new java.util.ArrayList<MatchingService.Event>();
        MatchingService.Channel channel = received::add;
        assertThrows(ResponseStatusException.class, () -> service.attach(103,call.room(),channel));
        service.attach(102,call.room(),channel);
        assertEquals("MATCHED",received.get(0).type());
        assertEquals(offer,received.get(1).signal());
        assertTrue(service.receive(102,call.room()).isEmpty());
        service.exclude(101,102);
        assertEquals("ENDED",received.get(2).type());
        assertFalse(service.paired(101,102));
        assertThrows(ResponseStatusException.class, () -> service.send(101,call.room(),offer));
    }

    @Test void voiceCallIsSharedByBothSidesAndCameraSignalsAreChecked() {
        var call = service.direct(201,202,true);
        assertTrue(call.voice());
        var received = new java.util.ArrayList<MatchingService.Event>();
        service.attach(201,call.room(),received::add);
        assertTrue(received.get(0).match().voice());
        var on = new MatchingService.Signal(MatchingService.Kind.CAMERA, "on");
        service.send(202,call.room(),on);
        assertEquals(on,received.get(1).signal());
        service.send(202,call.room(),new MatchingService.Signal(MatchingService.Kind.CAMERA, "off"));
        assertThrows(ResponseStatusException.class, () -> service.send(202,call.room(),new MatchingService.Signal(MatchingService.Kind.CAMERA, "maybe")));
        service.exclude(201,202);
    }

    @Test void bothFiltersMustAcceptTheOtherMember() {
        var any = com.example.Matcho.social.Preferences.defaults();
        var french = new com.example.Matcho.social.Preferences.Settings("FR",null,21,30,null,false,true,true);
        var first = new SearchProfile("CA","female",25,any,java.util.Set.of());
        var second = new SearchProfile("DE","male",22,french,java.util.Set.of());
        when(directory.lookup(eq(1L),anySet())).thenReturn(first);
        when(directory.lookup(eq(2L),anySet())).thenReturn(second);
        service.join(1);
        assertTrue(service.join(2).isEmpty());
        assertTrue(second.accepts(3,new SearchProfile("FR","male",21,any,java.util.Set.of())));
        assertTrue(second.accepts(3,new SearchProfile("FR","male",30,any,java.util.Set.of())));
        assertFalse(second.accepts(3,new SearchProfile("FR","male",31,any,java.util.Set.of())));
        assertFalse(second.accepts(3,new SearchProfile("FR","male",null,any,java.util.Set.of())));
    }
}

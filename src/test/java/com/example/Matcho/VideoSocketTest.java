package com.example.Matcho;

import com.example.Matcho.Utils.JwtUtil;
import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.User.service.CustomUserDetailsService;
import com.fasterxml.jackson.databind.*;
import java.net.URI;
import java.net.http.*;
import java.security.Principal;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.core.userdetails.User;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"matcho.ice.turn=turn:relay.example.org:3478", "matcho.ice.secret=local-test"})

/**
 * Exerce de vraies connexions WebSocket locales avec une résolution de comptes simulée. Aucun flux média
 * ne transite dans ces tests.
 */
class VideoSocketTest {
    @LocalServerPort int port;
    @Autowired com.example.Matcho.Auth.Sessions sessions;
    @Autowired ObjectMapper mapper;
    @MockBean CustomUserDetailsService details;
    @MockBean CurrentUser users;
    private final java.util.Map<String,String> refresh=new ConcurrentHashMap<>();
    private final HttpClient http = HttpClient.newHttpClient();

    /** Ouvre une session de test signée pour le principal simulé du client. */
    private String bearer(String name) {
        var user = User.withUsername(name).password("hash").roles("USER").build();
        when(details.loadUserByUsername(name)).thenReturn(user);
        var pair=sessions.open(user,"test");
        refresh.put(name,pair.refreshToken());
        return "Bearer " + pair.jwt();
    }

    private class Client implements WebSocket.Listener, AutoCloseable {
        final BlockingQueue<String> events = new LinkedBlockingQueue<>();
        final WebSocket ws;
        final StringBuilder buffer = new StringBuilder();

        Client(String name) {
            ws = http.newWebSocketBuilder().header("Authorization", bearer(name))
                .buildAsync(URI.create("ws://localhost:" + port + "/ws/video"), this).join();
        }

        /** Assemble les fragments d’une même trame avant de rendre le message disponible aux assertions. */
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                events.add(buffer.toString());
                buffer.setLength(0);
            }
            ws.request(1);
            return null;
        }

        void send(String payload) {
            ws.sendText(payload, true).join();
        }

        /**
         * Attend au plus cinq secondes et vérifie le type du prochain événement dans l’ordre de
         * réception.
         */
        JsonNode expect(String type) throws Exception {
            String message = events.poll(5, TimeUnit.SECONDS);
            assertNotNull(message, type);
            var event = mapper.readTree(message);
            assertEquals(type, event.path("type").asText(), message);
            return event;
        }

        public void close() {
            if (!ws.isOutputClosed()) ws.sendClose(1000, "done").join();
        }
    }

    @Test
    void privateVideoExchangeAndSwipe() throws Exception {
        when(users.id(any(Principal.class))).thenAnswer(call ->
            Long.parseLong(call.getArgument(0, Principal.class).getName()));
        try (Client a = new Client("11"); Client b = new Client("12"); Client c = new Client("13")) {
            String join = "{\"type\":\"JOIN\"}";
            a.send(join);
            a.expect("WAITING");
            b.send(join);
            String room = a.expect("MATCHED").get("room").asText();
            assertEquals(room, b.expect("MATCHED").get("room").asText());
            c.send(join);
            c.expect("WAITING");
            String offer = """
                {"type":"SIGNAL","room":"%s","signal":{"kind":"OFFER","data":"sdp"}}
                """.formatted(room);
            c.send(offer);
            c.expect("ERROR_409");
            b.send(mapper.writeValueAsString(java.util.Map.of("type","REFRESH","refreshToken",refresh.get("11"))));
            b.expect("ERROR_401");
            b.send(mapper.writeValueAsString(java.util.Map.of("type","REFRESH","refreshToken",refresh.get("12"))));
            var rotated=b.expect("REFRESHED").get("tokens");
            assertNotEquals(refresh.get("12"),rotated.get("refreshToken").asText());
            assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> sessions.refresh(refresh.get("12")));
            b.send(offer);
            assertEquals("sdp", a.expect("SIGNAL").path("signal").path("data").asText());
            a.send("{\"type\":\"NEXT\",\"room\":\"" + room + "\"}");
            b.expect("ENDED");
            a.expect("ENDED");
            assertNotEquals(room, a.expect("MATCHED").get("room").asText());
            c.expect("MATCHED");
            a.send(offer);
            a.expect("ERROR_409");
            c.close();
            a.expect("ENDED");
        }
    }

    @Test
    void anonymousHandshakeRejected() {
        var result = http.newWebSocketBuilder().buildAsync(
            URI.create("ws://localhost:" + port + "/ws/video"), new WebSocket.Listener() {});
        var error = assertThrows(CompletionException.class, result::join);
        var rejected = assertInstanceOf(WebSocketHandshakeException.class, error.getCause());
        assertTrue(java.util.Set.of(401, 403).contains(rejected.getResponse().statusCode()));
    }

    @Test
    void temporaryRelayCredentials() throws Exception {
        when(users.id(any(Principal.class))).thenReturn(11L);
        when(users.adult(org.mockito.ArgumentMatchers.anyLong())).thenReturn(true);
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/matches/ice"))
            .header("Authorization", bearer("11")).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        var config = mapper.readTree(response.body());
        var relay = config.get("iceServers").get(0);
        assertEquals(config.get("expiresAt").asLong() + ":11", relay.get("username").asText());
        assertFalse(relay.get("credential").asText().isBlank());
        assertFalse(response.body().contains("local-test"));
    }
}

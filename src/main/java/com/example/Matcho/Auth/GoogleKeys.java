package com.example.Matcho.Auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Clés publiques de Google (JWKS), mises en cache selon l'en-tête Cache-Control. Délai réseau borné à
 * 5 s ; une clé inconnue déclenche au plus un rechargement par minute. Panne : la connexion Google
 * échoue proprement (401), les autres connexions ne sont pas touchées.
 */
@Component
class GoogleKeys implements GoogleIdTokens.KeySource {
    private static final Logger log = LoggerFactory.getLogger(GoogleKeys.class);
    private static final URI JWKS = URI.create("https://www.googleapis.com/oauth2/v3/certs");
    private static final Pattern MAX_AGE = Pattern.compile("max-age=(\\d{1,7})");
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper json = new ObjectMapper();
    private Map<String, PublicKey> keys = Map.of();
    private Instant expires = Instant.EPOCH;
    private Instant lastFetch = Instant.EPOCH;

    @Override
    public synchronized PublicKey key(String kid) {
        Instant now = Instant.now();
        boolean stale = now.isAfter(expires);
        if ((stale || !keys.containsKey(kid)) && (stale || now.isAfter(lastFetch.plusSeconds(60)))) fetch(now);
        return keys.get(kid);
    }

    private void fetch(Instant now) {
        lastFetch = now;
        try {
            var reply = http.send(HttpRequest.newBuilder(JWKS).timeout(Duration.ofSeconds(5)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            if (reply.statusCode() != 200) { log.warn("Clés Google indisponibles : HTTP {}", reply.statusCode()); return; }
            Map<String, PublicKey> next = new HashMap<>();
            var factory = KeyFactory.getInstance("RSA");
            var decoder = Base64.getUrlDecoder();
            for (var key : json.readTree(reply.body()).path("keys")) {
                if (!"RSA".equals(key.path("kty").asText()) || key.path("kid").asText().isEmpty()) continue;
                var spec = new RSAPublicKeySpec(new BigInteger(1, decoder.decode(key.path("n").asText())),
                        new BigInteger(1, decoder.decode(key.path("e").asText())));
                next.put(key.path("kid").asText(), factory.generatePublic(spec));
            }
            if (next.isEmpty()) return;
            var age = reply.headers().firstValue("Cache-Control").map(MAX_AGE::matcher)
                    .filter(java.util.regex.Matcher::find).map(m -> Long.parseLong(m.group(1))).orElse(3600L);
            keys = Map.copyOf(next);
            expires = now.plusSeconds(Math.max(300, Math.min(age, 86400)));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("Clés Google illisibles : {}", e.getClass().getSimpleName());
        }
    }
}

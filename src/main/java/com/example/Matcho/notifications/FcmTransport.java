package com.example.Matcho.notifications;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * API HTTP v1 de Firebase Cloud Messaging (gratuite), sans SDK : jeton OAuth signé localement avec la clé
 * de compte de service (jjwt, déjà présent), puis envoi par le client HTTP du JDK. Actif seulement si
 * {@code matcho.push.credentials} désigne le fichier JSON du compte de service, gardé hors de Git
 * (.matcho-local). Ni la clé ni les jetons ne sont journalisés.
 */
@Component
@ConditionalOnProperty(name = "matcho.push.credentials")
class FcmTransport implements PushSender.Transport {
    private static final String SCOPE = "https://www.googleapis.com/auth/firebase.messaging";
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final String project;
    private final String email;
    private final String tokenUri;
    private final PrivateKey key;
    private volatile String access;
    private volatile long accessUntil;

    FcmTransport(@Value("${matcho.push.credentials}") String path) throws Exception {
        var account = json.readTree(Files.readString(Path.of(path)));
        project = account.path("project_id").asText();
        email = account.path("client_email").asText();
        tokenUri = account.path("token_uri").asText("https://oauth2.googleapis.com/token");
        String pem = account.path("private_key").asText()
            .replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");
        if (project.isBlank() || email.isBlank() || pem.isBlank()) throw new IllegalStateException("matcho.push.credentials incomplet");
        key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
    }

    private synchronized String access() throws Exception {
        long now = System.currentTimeMillis();
        if (access != null && now < accessUntil) return access;
        String assertion = Jwts.builder().setIssuer(email).setAudience(tokenUri).claim("scope", SCOPE)
            .setIssuedAt(new Date(now)).setExpiration(new Date(now + 3600_000L))
            .signWith(key, SignatureAlgorithm.RS256).compact();
        String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8)
            + "&assertion=" + URLEncoder.encode(assertion, StandardCharsets.UTF_8);
        var reply = http.send(HttpRequest.newBuilder(URI.create(tokenUri)).timeout(Duration.ofSeconds(10))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        if (reply.statusCode() != 200) throw new IllegalStateException("OAuth FCM " + reply.statusCode());
        var body = json.readTree(reply.body());
        access = body.path("access_token").asText();
        accessUntil = now + Math.max(60, body.path("expires_in").asLong(3600) - 120) * 1000L;
        return access;
    }

    @Override
    public Reply send(String token, String type, int ttlSeconds) throws Exception {
        var message = Map.of("message", Map.of(
            "token", token,
            "data", Map.of("t", type),
            "android", Map.of("priority", "HIGH", "ttl", ttlSeconds + "s", "collapse_key", type)));
        var request = HttpRequest.newBuilder(URI.create("https://fcm.googleapis.com/v1/projects/" + project + "/messages:send"))
            .timeout(Duration.ofSeconds(10))
            .header("Authorization", "Bearer " + access())
            .header("Content-Type", "application/json; charset=UTF-8")
            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(message))).build();
        var reply = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (reply.statusCode() == 401) { access = null; }
        return new Reply(reply.statusCode(), reply.body());
    }
}

package com.example.Matcho.Utils;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Signe et lit les JWT Matcho. Le contrôle de la session en base relève du service Sessions. */
@Component
public class JwtUtil {
    private final SecretKey key;
    private final JwtParser parser;
    private final long lifetime;

    /**
     * Construit le parseur avec la clé de signature et l’émetteur attendus. La durée est exprimée en
     * secondes et limitée à une heure.
     *
     * @param secret clé de signature injectée par la configuration
     * @param lifetime durée du jeton en secondes, entre 1 et 3 600
     */
    public JwtUtil(@Value("${jwt.secret}") String secret, @Value("${jwt.seconds:900}") long lifetime) {
        key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        if (lifetime < 1 || lifetime > 3600) throw new IllegalArgumentException("Invalid JWT lifetime");
        this.lifetime = lifetime;
        parser = Jwts.parserBuilder().requireIssuer("matcho").setSigningKey(key).build();
    }

    /**
     * Signe un jeton liant le pseudonyme à une session et à sa génération courante. L’identifiant du JWT
     * change à chaque rotation.
     *
     * @param subject pseudonyme du titulaire
     * @param session identifiant de la session persistée
     * @param version identifiant de la génération courante
     * @return JWT signé au format compact
     */
    public String issue(String subject, String session, String version) {
        Instant now = Instant.now();
        return Jwts.builder().setIssuer("matcho").setSubject(subject).setId(version)
                .claim("sid", session).setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plusSeconds(lifetime))).signWith(key).compact();
    }

    /**
     * Vérifie la signature, l’émetteur, l’expiration et les champs obligatoires. Retourne les données
     * signées ou lève une exception JWT.
     *
     * @param token JWT signé au format compact
     * @return données vérifiées du jeton
     */
    public Claims claims(String token) {
        var claims = parser.parseClaimsJws(token).getBody();
        if (claims.getExpiration() == null || claims.getSubject() == null || claims.getId() == null
                || claims.get("sid", String.class) == null) throw new MalformedJwtException("Missing claims");
        return claims;
    }

    /**
     * Retourne l’échéance du jeton après les mêmes contrôles que la lecture complète.
     *
     * @param token JWT signé au format compact
     * @return date d’expiration du JWT
     */
    public Date extractExpiration(String token) { return claims(token).getExpiration(); }
}

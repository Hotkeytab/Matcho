package com.example.Matcho.Auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwsHeader;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SigningKeyResolverAdapter;
import java.security.Key;
import java.security.PublicKey;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

/**
 * Vérifie localement un jeton d'identité Google (Sign in with Google) : signature RS256 par une clé
 * publiée par Google, émetteur Google, audience égale au client Web de Matcho, validité et adresse
 * confirmée par Google. Aucune donnée n'est envoyée à Google, seules ses clés publiques sont lues.
 */
@Component
public class GoogleIdTokens {
    /** Identité vérifiée extraite du jeton. */
    public record Identity(String subject, String email, String givenName, String familyName) {}

    /** Source des clés publiques de Google, par identifiant de clé (« kid »). */
    public interface KeySource {
        /**
         * @param kid identifiant de clé de l'en-tête du jeton
         * @return clé publique correspondante, ou null si inconnue
         */
        PublicKey key(String kid);
    }

    private static final Set<String> ISSUERS = Set.of("accounts.google.com", "https://accounts.google.com");
    private final String clientId;
    private final KeySource keys;

    GoogleIdTokens(@Value("${matcho.google.client-id:}") String clientId, KeySource keys) {
        this.clientId = clientId == null ? "" : clientId.trim();
        this.keys = keys;
    }

    /** @return vrai si l'identifiant du client Web est configuré */
    public boolean configured() { return !clientId.isEmpty(); }

    /**
     * @param idToken jeton reçu de l'appli
     * @return identité vérifiée
     * @throws ResponseStatusException 401 pour tout jeton invalide, expiré, d'un autre client ou sans adresse confirmée
     */
    public Identity verify(String idToken) {
        Claims claims;
        try {
            claims = Jwts.parserBuilder()
                    .setSigningKeyResolver(new SigningKeyResolverAdapter() {
                        @Override
                        public Key resolveSigningKey(JwsHeader header, Claims body) {
                            PublicKey key = header.getKeyId() == null ? null : keys.key(header.getKeyId());
                            if (key == null) throw new JwtException("unknown key");
                            return key;
                        }
                    })
                    .setAllowedClockSkewSeconds(60)
                    .requireAudience(clientId)
                    .build()
                    .parseClaimsJws(idToken)
                    .getBody();
        } catch (JwtException | IllegalArgumentException e) {
            throw new ResponseStatusException(UNAUTHORIZED);
        }
        String subject = claims.getSubject();
        String email = claims.get("email", String.class);
        Object verified = claims.get("email_verified");
        if (!ISSUERS.contains(claims.getIssuer()) || claims.getExpiration() == null
                || subject == null || subject.isBlank() || subject.length() > 64
                || email == null || email.isBlank() || email.length() > 254
                || !(Boolean.TRUE.equals(verified) || "true".equals(verified)))
            throw new ResponseStatusException(UNAUTHORIZED);
        return new Identity(subject, email, trim(claims.get("given_name", String.class)), trim(claims.get("family_name", String.class)));
    }

    private static String trim(String value) {
        if (value == null || value.isBlank()) return null;
        value = value.strip();
        return value.length() > 100 ? value.substring(0, 100) : value;
    }
}

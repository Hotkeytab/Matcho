package com.example.Matcho.Auth;

import com.example.Matcho.Utils.JwtUtil;
import io.jsonwebtoken.Claims;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/**
 * Émet et révoque les jetons par appareil. La durée de la session est fixée à la connexion, même après
 * plusieurs rotations.
 */
@Service
@Transactional
public class Sessions {
    /**
     * Paire remise au client. Le champ expiresAt indique l’expiration du JWT court. Le jeton de
     * renouvellement reste confidentiel.
     */
    public record Tokens(String jwt, String refreshToken, String sessionId, Instant expiresAt,
                         String userName, String rolename, long userId) {}

    /** Vue sans secrets d’une session. Le nom de l’appareil provient du User-Agent déclaré par le client. */
    public record Device(String id, String device, Instant createdAt, Instant expiresAt) {}
    private final SessionRepository store;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final JwtUtil jwt;
    private final UserDetailsService accounts;
    private final SecureRandom random = new SecureRandom();
    private final long days;

    private final com.example.Matcho.User.CurrentUser users;

    Sessions(SessionRepository store, JwtUtil jwt, UserDetailsService accounts,
             org.springframework.context.ApplicationEventPublisher events,
             com.example.Matcho.User.CurrentUser users,
             @Value("${matcho.refresh-days:30}") long days) {
        this.users = users;
        this.store = store;
        this.events = events;
        this.jwt = jwt;
        this.accounts = accounts;
        this.days = days;
    }

    /** Représente une empreinte SHA-256 en hexadécimal pour le stockage et la comparaison. */
    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Ouvre une session pour un compte déjà authentifié et actif. Renvoie la première paire et conserve
     * uniquement les empreintes des secrets.
     *
     * @param account compte authentifié
     * @param device User-Agent déclaré par le client, éventuellement absent
     * @return jetons de la nouvelle session
     */
    public Tokens open(UserDetails account, String device) {
        if (!account.isEnabled()) throw denied();
        var session = new LoginSession();
        session.username = account.getUsername();
        session.credentialHash = digest(account.getPassword() + account.getAuthorities());
        session.device = device == null ? "unknown" : device.substring(0, Math.min(120, device.length()));
        session.createdAt = Instant.now();
        session.expiresAt = session.createdAt.plus(days, java.time.temporal.ChronoUnit.DAYS);
        Tokens tokens = rotate(session, account);
        store.save(session);
        return tokens;
    }

    /**
     * Remplace la génération du JWT et l’empreinte du jeton de renouvellement sans prolonger l’échéance
     * de la session.
     */
    private Tokens rotate(LoginSession session, UserDetails account) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refresh = session.id + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        session.refreshHash = digest(refresh);
        session.generation = UUID.randomUUID().toString();
        String access = jwt.issue(session.username, session.id, session.generation);
        String role = account.getAuthorities().stream().map(a -> a.getAuthority().replaceFirst("^ROLE_", ""))
                .findFirst().orElse("USER");
        long id = users.id(() -> session.username);
        return new Tokens(access, refresh, session.id, jwt.extractExpiration(access).toInstant(), session.username, role, id);
    }

    /**
     * Échange un jeton opaque à usage unique sous verrou d’écriture. Une référence inconnue ou une
     * empreinte différente entraîne une réponse 401.
     *
     * @param token jeton de renouvellement opaque à usage unique
     * @return nouvelle paire de jetons de la même session
     */
    public Tokens refresh(String token) {
        if (token == null || token.length() != 80 || token.charAt(36) != '.') throw denied();
        var session = store.lock(token.substring(0, 36)).orElseThrow(Sessions::denied);
        if (!MessageDigest.isEqual(session.refreshHash.getBytes(StandardCharsets.US_ASCII),
                digest(token).getBytes(StandardCharsets.US_ASCII))) throw denied();
        events.publishEvent(new LiveConnections.Revoked(session.username, session.id, session.generation));
        return rotate(session, account(session));
    }

    /**
     * Recharge le titulaire et refuse une session expirée, un compte désactivé ou une modification du
     * mot de passe ou des autorités.
     */
    private UserDetails account(LoginSession session) {
        if (!session.expiresAt.isAfter(Instant.now())) throw denied();
        UserDetails account;
        try {
            account = accounts.loadUserByUsername(session.username);
        } catch (UsernameNotFoundException e) {
            throw denied();
        }
        if (!account.isEnabled() || !session.credentialHash.equals(digest(account.getPassword() + account.getAuthorities()))) throw denied();
        return account;
    }

    /**
     * À partir de données JWT déjà signées et vérifiées, contrôle le titulaire et la génération en base
     * puis retourne les droits actuels.
     *
     * @param claims données du JWT après contrôle de la signature
     * @return identité et autorités actuelles du titulaire
     */
    @Transactional(readOnly = true)
    public UserDetails validate(Claims claims) {
        var session = store.findById(claims.get("sid", String.class)).orElseThrow(Sessions::denied);
        if (!session.username.equals(claims.getSubject()) || !session.generation.equals(claims.getId())) throw denied();
        return account(session);
    }

    /**
     * Retourne les appareils non expirés du titulaire sans transmettre les empreintes ni les jetons.
     *
     * @param name pseudonyme du titulaire
     * @return sessions non expirées du titulaire
     */
    public List<Device> list(String name) {
        return store.findByUsernameAndExpiresAtAfter(name, Instant.now()).stream()
                .map(s -> new Device(s.id, s.device, s.createdAt, s.expiresAt)).toList();
    }

    /**
     * Révoque une session du titulaire. La même erreur 404 couvre les sessions inconnues et celles d’un
     * autre compte.
     *
     * @param name pseudonyme du titulaire
     * @param id identifiant de la session à révoquer
     */
    public void revoke(String name, String id) {
        var session = store.lock(id).filter(s -> s.username.equals(name))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        store.delete(session);
        events.publishEvent(new LiveConnections.Revoked(name, id, null));
    }

    /**
     * Supprime toutes les sessions du compte et publie la demande de fermeture de ses flux.
     *
     * @param name pseudonyme du titulaire
     */
    public void revokeAll(String name) {
        store.revokeAll(name);
        events.publishEvent(new LiveConnections.Revoked(name, null, null));
    }

    /** Nettoie périodiquement la base. Les contrôles d’accès refusent déjà les sessions expirées. */
    @Scheduled(fixedDelay = 3600000)
    public void purge() { store.purge(Instant.now()); }

    /** Uniformise le refus d’authentification afin de ne pas révéler quelle vérification a échoué. */
    private static ResponseStatusException denied() { return new ResponseStatusException(UNAUTHORIZED); }
}

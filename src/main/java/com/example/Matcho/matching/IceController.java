package com.example.Matcho.matching;

import com.example.Matcho.User.CurrentUser;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

/** Prépare les paramètres de connexion WebRTC sans communiquer le secret partagé du relais. */
@RestController
class IceController {
    /** Groupe d’URI ICE. Les identifiants sont absents pour STUN et temporaires pour TURN. */
    record IceServer(List<String> urls, String username, String credential) {}

    /** L’échéance TURN est exprimée en secondes Unix et reste absente si aucun relais n’est configuré. */
    record Configuration(List<IceServer> iceServers, Long expiresAt) {}

    private final CurrentUser users;
    private final List<String> stun;
    private final List<String> turn;
    private final String secret;
    private final int lifetime;

    IceController(CurrentUser users, @Value("${matcho.ice.stun:}") List<String> stun,
                  @Value("${matcho.ice.turn:}") List<String> turn,
                  @Value("${matcho.ice.secret:}") String secret,
                  @Value("${matcho.ice.ttl:3600}") int lifetime) {
        this.users = users;
        this.stun = stun;
        this.turn = turn;
        this.secret = secret;
        this.lifetime = lifetime;
        if ((!turn.isEmpty() && secret.isBlank()) || lifetime <= 0)
            throw new IllegalArgumentException("Invalid TURN configuration");
    }

    /**
     * JWT en entrée. Retourne les serveurs ICE configurés et les identifiants TURN temporaires.
     *
     * @param principal identité authentifiée par Spring Security
     * @return liste des serveurs ICE et échéance éventuelle des identifiants
     * @throws GeneralSecurityException si la signature des identifiants TURN échoue
     */
    @GetMapping("/api/matches/ice")
    ResponseEntity<Configuration> configuration(Principal principal) throws GeneralSecurityException {
        long user = users.id(principal);
        List<IceServer> servers = new ArrayList<>();
        if (!stun.isEmpty()) servers.add(new IceServer(stun, null, null));
        Long expiry = null;
        if (!turn.isEmpty()) {
            expiry = Instant.now().getEpochSecond() + lifetime;
            String name = expiry + ":" + user;
            // Le relais coturn vérifie cette signature à partir du même secret partagé.
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
            String password = Base64.getEncoder().encodeToString(mac.doFinal(name.getBytes(StandardCharsets.UTF_8)));
            servers.add(new IceServer(turn, name, password));
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Configuration(servers, expiry));
    }
}

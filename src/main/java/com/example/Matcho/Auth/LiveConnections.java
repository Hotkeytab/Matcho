package com.example.Matcho.Auth;

import io.jsonwebtoken.Claims;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Associe chaque flux SSE ou WebSocket local à la génération de JWT qui l’a ouvert. */
@Component
public class LiveConnections {
    /**
     * Un identifiant de session absent cible le compte entier. Une génération absente cible toutes les
     * générations de la session.
     */
    public record Revoked(String name, String sessionId, String generation) {}
    private record Binding(String name, String session, String generation, Instant expires, Runnable close) {}
    private final ConcurrentHashMap<Object, Binding> active = new ConcurrentHashMap<>();
    private static final org.slf4j.Logger audit = org.slf4j.LoggerFactory.getLogger("matcho.audit");

    /**
     * Enregistre le rappel de fermeture avec le titulaire, la session et l’expiration extraits du JWT
     * validé.
     *
     * @param connection clé locale du flux à suivre
     * @param claims données du JWT après contrôle de la signature
     * @param close rappel de fermeture du transport
     */
    public void add(Object connection, Claims claims, Runnable close) {
        active.put(connection, new Binding(claims.getSubject(), claims.get("sid", String.class),
                claims.getId(), claims.getExpiration().toInstant(), close));
    }

    /**
     * Oublie une connexion déjà fermée par le transport sans rappeler sa procédure de fermeture.
     *
     * @param connection clé locale du flux à suivre
     */
    public void remove(Object connection) { active.remove(connection); }

    /**
     * Après validation de la transaction, ferme les flux concernés. Lors d’une rotation, les flux de la
     * nouvelle génération restent ouverts.
     *
     * @param event événement à traiter
     */
    @TransactionalEventListener
    public void revoke(Revoked event) {
        audit.info("session invalidated scope={}", event.sessionId() == null ? "account" : "device");
        active.forEach((key, binding) -> {
            if (event.name().equals(binding.name()) &&
                    (event.sessionId() == null || event.sessionId().equals(binding.session())) &&
                    (event.generation() == null || event.generation().equals(binding.generation())))
                close(key, binding);
        });
    }

    /** Ferme les connexions dont le JWT est expiré, même si le client n’émet plus de trames. */
    @Scheduled(fixedDelay = 5000)
    public void expire() {
        Instant now = Instant.now();
        active.forEach((key, binding) -> {
            if (!now.isBefore(binding.expires())) close(key, binding);
        });
    }

    /**
     * Retire uniquement la liaison observée avant d’appeler le transport pour éviter deux fermetures
     * concurrentes.
     */
    private void close(Object key, Binding binding) {
        if (active.remove(key, binding)) {
            try {
                binding.close().run();
            } catch (RuntimeException failure) {
                audit.warn("Could not close invalidated connection");
            }
        }
    }
}

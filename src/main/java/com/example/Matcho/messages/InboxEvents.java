package com.example.Matcho.messages;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.Auth.LiveConnections;
import com.example.Matcho.Utils.JwtUtil;
import java.io.IOException;
import java.security.Principal;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.http.*;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.web.server.ResponseStatusException;

/**
 * Flux SSE locaux au serveur. Les notifications invitent le destinataire à recharger sa boîte sans
 * transporter le texte privé.
 */
@RestController
class InboxEvents {
    private final Map<Long, Set<SseEmitter>> streams = new ConcurrentHashMap<>();
    private final CurrentUser users;
    private final LiveConnections live;
    private final JwtUtil tokens;

    InboxEvents(LiveConnections live, CurrentUser users, JwtUtil tokens) {
        this.users = users;
        this.live = live;
        this.tokens = tokens;
    }

    /**
     * JWT en entrée. Retourne un flux SSE ready et message sans contenu privé, ou 429 si quota dépassé.
     *
     * @param principal identité authentifiée par Spring Security
     * @param authorization en-tête Authorization contenant le jeton Bearer
     * @return flux privé de notifications de la boîte de réception
     * @throws IOException si le transport échoue
     */
    @GetMapping(value = "/api/messages/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter subscribe(Principal principal, @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization)
            throws IOException {
        long id = users.id(principal);
        if (!authorization.startsWith("Bearer ")) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var claims = tokens.claims(authorization.substring(7));
        long remaining = claims.getExpiration().getTime() - System.currentTimeMillis();
        if (remaining <= 0) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        var stream = new SseEmitter(Math.min(remaining, 60000L));
        Runnable cleanup = () -> {
            live.remove(stream);
            streams.computeIfPresent(id, (key, set) -> {
                set.remove(stream);
                return set.isEmpty() ? null : set;
            });
        };
        stream.onCompletion(cleanup);
        stream.onTimeout(cleanup);
        stream.onError(error -> cleanup.run());
        streams.compute(id, (key, set) -> {
            if (set == null) set = ConcurrentHashMap.newKeySet();
            if (set.size() >= 5) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
            set.add(stream);
            return set;
        });
        live.add(stream, claims, () -> {
            cleanup.run();
            stream.complete();
        });
        stream.send(SseEmitter.event().name("ready").data("refresh"));
        return stream;
    }

    /**
     * Après validation de l’envoi en base, avertit chaque flux du destinataire. Une erreur de transport
     * ne remet pas en cause le message enregistré.
     *
     * @param event événement à traiter
     */
    @TransactionalEventListener
    void notifyRecipient(MessageController.InboxChanged event) {
        for (var stream : streams.getOrDefault(event.recipient(), Set.of())) {
            try {
                stream.send(SseEmitter.event().name("message").data("refresh"));
            } catch (IOException | IllegalStateException ignored) {
                // Le client recharge sa boîte à la reconnexion, même si cette notification est perdue.
            }
        }
    }
}

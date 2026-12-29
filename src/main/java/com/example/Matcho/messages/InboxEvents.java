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
public class InboxEvents {
    private final Map<Long, Set<SseEmitter>> streams = new ConcurrentHashMap<>();
    private final CurrentUser users;
    private final com.example.Matcho.social.PreferenceStore preferences;
    private final LiveConnections live;
    private final JwtUtil tokens;
    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.beans.factory.ObjectProvider<InboxRelay> relay;

    InboxEvents(LiveConnections live, CurrentUser users, JwtUtil tokens, com.example.Matcho.social.PreferenceStore preferences) {
        this.preferences=preferences;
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
    public void notifyRecipient(MessageController.InboxChanged event) {
        alert(event.recipient(),"message");
    }

    /**
     * Réaction posée, changée ou retirée : l'autre participant recharge la conversation.
     *
     * @param event événement de synchronisation
     */
    @TransactionalEventListener
    void refreshHistory(MessageActions.Refresh event) {
        alert(event.member(), "history");
    }

    @TransactionalEventListener
    void capture(MessageActions.Captured event) {
        alert(event.recipient(), "capture");
    }

    @TransactionalEventListener
    void reaction(ReactionController.ReactionChanged event) {
        alert(event.recipient(),"reaction");
    }

    /**
     * Invite l’application connectée à consulter la liste des appels sans communiquer d’identité.
     *
     * @param event événement de synchronisation
     */
    @org.springframework.context.event.EventListener
    void incomingCall(com.example.Matcho.matching.CallController.Ring event) {
        alert(event.recipient(),"call");
    }

    /**
     * Avertit les appareils connectés une fois la demande d’amitié enregistrée.
     *
     * @param event événement de synchronisation
     */
    @TransactionalEventListener
    void incomingFriend(com.example.Matcho.social.Contacts.Invitation event) {
        alert(event.recipient(),"friend");
    }

    /**
     * Signale un like réciproque après validation de la transaction.
     *
     * @param event événement de match
     */
    @TransactionalEventListener
    void matched(com.example.Matcho.social.Contacts.Matched event) {
        alert(event.recipient(),"match");
    }

    /**
     * Avertit les flux actifs sans inclure le texte, les jetons ou le nom du contact.
     *
     * @param recipient identifiant du destinataire
     * @param event événement de synchronisation
     */
    public void alert(long recipient,String event) {
        alert(recipient,event,"refresh");
    }

    /**
     * Variante avec une donnée courte non privée (identifiant numérique), par exemple l'auteur de la frappe.
     *
     * @param recipient identifiant du destinataire
     * @param event événement de synchronisation
     * @param data "refresh" ou nombre décimal
     */
    public void alert(long recipient,String event,String data) {
        var bridge=relay.getIfAvailable();
        if (bridge!=null) bridge.publish(recipient,event,data);
        deliver(recipient,event,data);
        var push=pushes.getIfAvailable();
        if (push!=null && !event.startsWith("pet-")) push.signal(recipient,event);
    }

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.beans.factory.ObjectProvider<com.example.Matcho.notifications.PushSender> pushes;

    /** Vrai si au moins un flux SSE du membre est ouvert sur ce serveur. */
    public boolean connected(long member) { return streams.containsKey(member); }

    void deliver(long recipient,String event) { deliver(recipient,event,"refresh"); }

    void deliver(long recipient,String event,String data) {
        // Signal de synchronisation toujours envoyé : sans lui, désactiver les alertes coupait aussi la
        // boîte de réception en direct et la sonnerie des appels. Le réglage notifications ne gouverne que
        // les alertes persistées (NotificationController) et l'affichage d'alertes côté client.
        if (!streams.containsKey(recipient)) return;
        for (var stream : streams.getOrDefault(recipient, Set.of())) {
            try {
                stream.send(SseEmitter.event().name(event).data(data));
            } catch (IOException | IllegalStateException ignored) {
                // Le client recharge sa boîte à la reconnexion, même si cette notification est perdue.
            }
        }
    }
}

package com.example.Matcho.notifications;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.matching.CallController;
import com.example.Matcho.messages.MessageController;
import com.example.Matcho.social.*;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import org.springframework.context.event.EventListener;
import org.springframework.web.bind.annotation.*;

/** Boîte locale d’alertes. Aucun jeton de notification ni service tiers. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {
    /** Information de synchronisation dépourvue du contenu du message. */
    public record Item(long id,String kind,String resourceId,Instant createdAt,Instant readAt) {}
    /** Compteur global non lu et tranche triée des alertes. */
    public record Page(long unread,List<Item> items) {}
    private final com.example.Matcho.messages.ConversationMutes mutes;
    private final Notices notices;
    private final CurrentUser users;
    private final PreferenceStore settings;

    NotificationController(Notices notices,CurrentUser users,PreferenceStore settings, com.example.Matcho.messages.ConversationMutes mutes) {
        this.mutes = mutes;
        this.notices=notices;
        this.users=users;
        this.settings=settings;
    }

    private void record(long member,String type,String resource) {
        if (settings.settings(member).notifications()) notices.save(new Notice(member,type,resource));
    }

    // Les événements d’écriture participent à la transaction de la ressource.
    @EventListener
    void message(MessageController.InboxChanged event) {
        if (!mutes.existsByOwnerIdAndPeer(event.recipient(), event.sender()))
            record(event.recipient(),"MESSAGE",String.valueOf(event.messageId()));
    }

    @EventListener
    void hidden(com.example.Matcho.messages.MessageActions.Hidden event) {
        notices.removeHidden(event.member(), event.peer(), event.first(), event.through());
    }

    @EventListener
    void capture(com.example.Matcho.messages.MessageActions.Captured event) {
        record(event.recipient(), "CAPTURE", String.valueOf(event.actor()));
    }

    // Seulement quand on réagit au message de l'autre (pas au sien), et pas pour un retrait.
    // resourceId = "membre:message:code" pour afficher « X a réagi ❤️ » sans requête supplémentaire.
    @EventListener
    void reaction(com.example.Matcho.messages.ReactionController.ReactionChanged event) {
        if (event.emoji() != null && event.messageSender() == event.recipient()
                && !mutes.existsByOwnerIdAndPeer(event.recipient(), event.reactor()))
            record(event.recipient(),"REACTION",event.reactor()+":"+event.messageId()+":"+event.emoji());
    }

    @EventListener
    void friend(Contacts.Invitation event) { record(event.recipient(),"FRIEND",null); }

    @EventListener
    void match(Contacts.Matched event) { record(event.recipient(),"MATCH",String.valueOf(event.peer())); }

    @EventListener
    @org.springframework.core.annotation.Order(0)
    void call(CallController.Ring event) { record(event.recipient(),"CALL",event.id().toString()); }

    /**
     * Retourne le total non lu et jusqu’à 50 alertes antérieures au curseur exclusif before.
     *
     * @param principal titulaire authentifié
     * @param before curseur exclusif ou null pour la page récente
     * @return compteur non lu et page de notifications
     */
    @GetMapping
    public Page sync(Principal principal,@RequestParam(required=false) Long before) {
        long id=users.id(principal);
        return new Page(notices.countByRecipientAndReadAtIsNull(id),
                notices.findTop50ByRecipientAndIdLessThanOrderByIdDesc(id,before==null?Long.MAX_VALUE:before)
                        .stream().map(Notice::view).toList());
    }

    /**
     * Marque les seules alertes du titulaire jusqu’à l’identifiant inclus. Retourne le nombre modifié.
     *
     * @param principal titulaire authentifié
     * @param through dernier identifiant à inclure
     * @return nombre de notifications mises à jour
     */
    @PutMapping("/read")
    public int read(Principal principal,@RequestParam long through) {
        return notices.read(users.id(principal),through,Instant.now());
    }
}

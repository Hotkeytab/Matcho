package com.example.Matcho.messages;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import com.example.Matcho.social.Contacts;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Point d’écriture commun au texte, aux pièces jointes et aux cadeaux. */
@Service
public class Outbox {
    private final MessageRepository messages;
    private final ApplicationEventPublisher events;
    private final Contacts contacts;
    private final com.example.Matcho.astral.ComplimentProgress progress;
    private final com.example.Matcho.social.PreferenceStore settings;

    Outbox(MessageRepository messages, ApplicationEventPublisher events, Contacts contacts,
           com.example.Matcho.social.PreferenceStore settings,
           com.example.Matcho.astral.ComplimentProgress progress) {
        this.progress=progress;
        this.settings=settings;
        this.messages=messages;
        this.events=events;
        this.contacts=contacts;
    }

    // Réutilise l'index unique existant, dans un espace distinct des références de cadeaux.
    public static String clientReference(long sender, java.util.UUID key) {
        return key == null ? null : "msg:" + sender + ":" + key;
    }

    public DirectMessage previous(String ref, long peer, String kind) {
        if (ref == null) return null;
        var message = messages.findByGiftReference(ref).orElse(null);
        if (message != null && (!message.visibleTo(message.getSender()) || message.getRecipient() != peer || !kind.equals(message.getKind())))
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT);
        return message;
    }

    /**
     * Valide l’amitié puis enregistre le message et notifie les abonnés après validation.
     *
     * @param me identifiant du titulaire
     * @param peer identifiant de l’autre membre
     * @param kind type du contenu
     * @param body texte ou référence du contenu
     * @param reference référence idempotente du cadeau
     * @return message persisté
     */
    @Transactional
    public DirectMessage publish(long me,long peer,String kind,String body,String reference) {
        return publish(me,peer,kind,body,reference,null);
    }

    @Transactional
    public DirectMessage publish(long me,long peer,String kind,String body,String reference,Long replyTo) {
        contacts.requireFriends(me,peer);
        if (replyTo!=null) {
            var target=messages.lockPair(me,peer,replyTo).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
            if (!target.visibleTo(me)) throw new ResponseStatusException(NOT_FOUND);
        }
        int moment=progress.record(me,peer,kind);
        var message=new DirectMessage(me,peer,kind,body,reference);
        message.mark(moment);
        message.replyTo(replyTo);
        var saved=messages.save(message);
        events.publishEvent(new MessageController.InboxChanged(peer,saved.getId(),me));
        if ("TEXT".equals(kind))
            events.publishEvent(new com.example.Matcho.safety.SafetyEvents.TextAuthored(me,peer,body,
                    com.example.Matcho.safety.SafetyTicket.Source.MESSAGE,saved.getId()));
        if ("TEXT".equals(kind) && settings.settings(peer).translation() && settings.settings(me).translation())
            events.publishEvent(new TranslationWorker.Request(saved.getId()));
        return saved;
    }
}

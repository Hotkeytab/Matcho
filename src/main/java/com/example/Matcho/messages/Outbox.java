package com.example.Matcho.messages;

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
    private final com.example.Matcho.social.PreferenceStore settings;

    Outbox(MessageRepository messages, ApplicationEventPublisher events, Contacts contacts,
           com.example.Matcho.social.PreferenceStore settings) {
        this.settings=settings;
        this.messages=messages;
        this.events=events;
        this.contacts=contacts;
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
        contacts.requireFriends(me,peer);
        var saved=messages.save(new DirectMessage(me,peer,kind,body,reference));
        events.publishEvent(new MessageController.InboxChanged(peer,saved.getId()));
        if ("TEXT".equals(kind) && settings.settings(peer).translation() && settings.settings(me).translation())
            events.publishEvent(new TranslationWorker.Request(saved.getId()));
        return saved;
    }
}

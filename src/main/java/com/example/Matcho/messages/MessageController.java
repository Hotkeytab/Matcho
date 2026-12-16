package com.example.Matcho.messages;

import com.example.Matcho.User.CurrentUser;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/**
 * Messagerie persistante entre contacts réciproques. Retirer un contact bloque les nouveaux envois et
 * préserve l’historique.
 */
@RestController
@RequestMapping("/api/messages")
public class MessageController {
    /** Corps texte du message privé sans identifiant d’émetteur fourni par le client. */
    public record Text(String body) {}

    /** Événement interne émis dans la transaction d’envoi et traité uniquement après sa validation. */
    record InboxChanged(long recipient) {}
    private final MessageRepository messages;
    private final CurrentUser users;
    private final ApplicationEventPublisher events;

    MessageController(MessageRepository messages, CurrentUser users, ApplicationEventPublisher events) {
        this.messages = messages;
        this.users = users;
        this.events = events;
    }

    /**
     * Numéro de page à partir de zéro. Retourne 50 conversations du titulaire avec compteur non lu.
     *
     * @param principal identité authentifiée par Spring Security
     * @param page numéro de page à partir de zéro
     * @return résumés des conversations par activité décroissante
     */
    @GetMapping
    public List<MessageRepository.Conversation> conversations(Principal principal,
            @RequestParam(defaultValue = "0") int page) {
        if (page < 0 || page > Integer.MAX_VALUE / 50) throw new ResponseStatusException(BAD_REQUEST);
        return messages.conversations(users.id(principal), PageRequest.of(page, 50));
    }

    /**
     * ID du contact et curseur before facultatif. Retourne au plus 50 messages privés du titulaire.
     *
     * @param principal identité authentifiée par Spring Security
     * @param peer identifiant de l’autre compte
     * @param before curseur exclusif ou null pour les messages les plus récents
     * @return messages antérieurs au curseur, les plus récents en premier
     */
    @GetMapping("/{peer}")
    public List<DirectMessage> history(Principal principal, @PathVariable long peer,
            @RequestParam(required = false) Long before) {
        return messages.history(users.id(principal), peer, before == null ? Long.MAX_VALUE : before,
                PageRequest.of(0, 50));
    }

    /**
     * ID du contact et JSON body. Retourne le message créé (201), 400 si invalide ou 403 sans accord réciproque.
     *
     * @param principal identité authentifiée par Spring Security
     * @param peer identifiant de l’autre compte
     * @param text texte privé de 1 à 2 000 caractères
     * @return message enregistré avec son identifiant et sa date d’envoi
     */
    @PostMapping("/{peer}")
    @ResponseStatus(CREATED)
    @Transactional
    public DirectMessage send(Principal principal, @PathVariable long peer, @RequestBody Text text) {
        long me = users.id(principal);
        if (me == peer || text.body() == null || text.body().isBlank() || text.body().length() > 2000)
            throw new ResponseStatusException(BAD_REQUEST);
        if (messages.permitted(me, peer) == 0) throw new ResponseStatusException(FORBIDDEN);
        var saved = messages.save(new DirectMessage(me, peer, text.body().strip()));
        events.publishEvent(new InboxChanged(peer));
        return saved;
    }

    /**
     * ID du contact et dernier ID visible through. Retourne le nombre de messages entrants marqués lus.
     *
     * @param principal identité authentifiée par Spring Security
     * @param peer identifiant de l’autre compte
     * @param through dernier identifiant de message inclus dans la lecture
     * @return nombre de messages qui viennent de passer à l’état lu
     */
    @PutMapping("/{peer}/read")
    @Transactional
    public int read(Principal principal, @PathVariable long peer, @RequestParam long through) {
        return messages.read(users.id(principal), peer, through, Instant.now());
    }
}

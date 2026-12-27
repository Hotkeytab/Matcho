package com.example.Matcho.messages;

import com.example.Matcho.User.CurrentUser;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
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
    public record InboxChanged(long recipient,long messageId,long sender) {}
    public record Conversation(long peer, long lastId, long unread, boolean muted, Instant lastEditedAt) {}
    private final ConversationMutes mutes;
    private final MessageRepository messages;
    private final CurrentUser users;
    private final Outbox outbox;
    private final MessageReactionRepository reactions;

    MessageController(MessageRepository messages, CurrentUser users, Outbox outbox, MessageReactionRepository reactions, ConversationMutes mutes) {
        this.mutes = mutes;
        this.reactions = reactions;
        this.messages = messages;
        this.users = users;
        this.outbox = outbox;
    }

    /**
     * Numéro de page à partir de zéro. Retourne 50 conversations du titulaire avec compteur non lu.
     *
     * @param principal identité authentifiée par Spring Security
     * @param page numéro de page à partir de zéro
     * @return résumés des conversations par activité décroissante
     */
    @GetMapping
    public List<Conversation> conversations(Principal principal,
            @RequestParam(defaultValue = "0") int page) {
        if (page < 0 || page > Integer.MAX_VALUE / 50) throw new ResponseStatusException(BAD_REQUEST);
        long me = users.id(principal);
        var rows = messages.conversations(me, PageRequest.of(page, 50));
        if (rows.isEmpty()) return List.of();
        var muted = mutes.mutedPeers(me, rows.stream().map(MessageRepository.Conversation::getPeer).toList());
        var edits = new java.util.HashMap<Long, Instant>();
        messages.findAllById(rows.stream().map(MessageRepository.Conversation::getLastId).toList())
                .forEach(m -> edits.put(m.getId(), m.getEditedAt()));
        return rows.stream().map(row -> new Conversation(row.getPeer(), row.getLastId(), row.getUnread(),
                muted.contains(row.getPeer()), edits.get(row.getLastId()))).toList();
    }

    /** Une alerte privée ne permet de retrouver que les messages reçus par ce compte. */
    @GetMapping("/incoming/{messageId}")
    public DirectMessage.View incoming(Principal principal, @PathVariable long messageId) {
        long me = users.id(principal);
        return messages.findById(messageId).filter(m -> m.getRecipient() == me && m.visibleTo(me))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND)).view(me);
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
    public List<DirectMessage.View> history(Principal principal, @PathVariable long peer,
            @RequestParam(required = false) Long before) {
        long me=users.id(principal);
        var page = messages.history(me, peer, before == null ? Long.MAX_VALUE : before, PageRequest.of(0, 50));
        return views(me, page);
    }

    /** Vérification bornée des messages déjà chargés par le client après une reconnexion. */
    @GetMapping("/{peer}/visible")
    public List<DirectMessage.View> visible(Principal principal, @PathVariable long peer, @RequestParam List<Long> ids) {
        if (ids.isEmpty() || ids.size() > 300) throw new ResponseStatusException(BAD_REQUEST);
        long me = users.id(principal);
        return views(me, messages.visible(me, peer, ids));
    }

    private List<DirectMessage.View> views(long me, List<DirectMessage> page) {
        if (page.isEmpty()) return List.of();
        // Réactions de la page en une seule requête.
        var byMessage = reactions.findByMessageIdIn(page.stream().map(DirectMessage::getId).toList()).stream()
                .collect(java.util.stream.Collectors.groupingBy(MessageReaction::getMessageId,
                        java.util.stream.Collectors.mapping(MessageReaction::view, java.util.stream.Collectors.toList())));
        var first = page.get(0);
        long other = first.getSender() == me ? first.getRecipient() : first.getSender();
        boolean canReact = messages.permitted(me, other) > 0;
        return page.stream().map(m -> m.view(me, byMessage.getOrDefault(m.getId(), List.of()), canReact)).toList();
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
    public DirectMessage send(Principal principal, @PathVariable long peer, @RequestBody Text text,
                              @RequestHeader(value="Idempotency-Key", required=false) java.util.UUID key,
                              @RequestHeader(value="Reply-To", required=false) Long replyTo) {
        long me = users.id(principal);
        if (me == peer || text.body() == null || text.body().isBlank() || text.body().length() > 2000)
            throw new ResponseStatusException(BAD_REQUEST);
        String body = cleanText(text.body());
        String ref = Outbox.clientReference(me, key);
        var previous = outbox.previous(ref, peer, "TEXT");
        if (previous != null) {
            if (!java.util.Objects.equals(previous.getReplyTo(),replyTo) || !previous.getBody().equals(body)) throw new ResponseStatusException(CONFLICT);
            return previous;
        }
        return outbox.publish(me,peer,"TEXT",body,ref,replyTo);
    }

    public static String cleanText(String input) {
        if (TextPolicy.sharesAccount(input)) throw new ResponseStatusException(org.springframework.http.HttpStatus.valueOf(422));
        String body = TextPolicy.mask(input.strip());
        if (body.length() > 2000) throw new ResponseStatusException(BAD_REQUEST);
        return body;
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

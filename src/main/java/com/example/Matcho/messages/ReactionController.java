package com.example.Matcho.messages;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.social.Contacts;
import java.security.Principal;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/**
 * Réactions façon messagerie : un participant de la conversation pose, change ou retire sa réaction sur
 * un message. Les deux routes sont idempotentes (rejouées sans doublon par la file hors ligne du client).
 */
@RestController
@RequestMapping("/api/messages/{peer}/{messageId}/reaction")
public class ReactionController {
    /** Après validation : l'autre participant recharge la conversation ; [emoji] absent = réaction retirée. */
    public record ReactionChanged(long recipient, long reactor, long messageId, long messageSender, String emoji) {}

    private final MessageRepository messages;
    private final MessageReactionRepository reactions;
    private final CurrentUser users;
    private final Contacts contacts;
    private final ApplicationEventPublisher events;

    ReactionController(MessageRepository messages, MessageReactionRepository reactions, CurrentUser users,
                       Contacts contacts, ApplicationEventPublisher events) {
        this.messages = messages;
        this.reactions = reactions;
        this.users = users;
        this.contacts = contacts;
        this.events = events;
    }

    /** Message de la paire (me, peer) uniquement : 404 sinon, sans révéler s'il existe ailleurs. */
    private DirectMessage message(long me, long peer, long messageId) {
        if (me == peer) throw new ResponseStatusException(BAD_REQUEST);
        return messages.lockPair(me, peer, messageId)
                .filter(m -> m.visibleTo(me))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    /**
     * Pose ou remplace la réaction du titulaire. 400 si le code n'est pas autorisé, 403 hors contact
     * réciproque, 404 si le message n'appartient pas à la conversation.
     *
     * @param emoji love, haha, wow, sad, angry ou like
     * @return réaction enregistrée
     */
    @PutMapping
    @Transactional
    public MessageReaction.View react(Principal principal, @PathVariable long peer, @PathVariable long messageId,
                                      @RequestParam String emoji) {
        long me = users.id(principal);
        if (!MessageReaction.ALLOWED.contains(emoji)) throw new ResponseStatusException(BAD_REQUEST);
        var message = message(me, peer, messageId);
        contacts.requireFriends(me, peer);
        var existing = reactions.findByMessageIdAndMember(messageId, me);
        if (existing.isPresent() && existing.get().getEmoji().equals(emoji)) return existing.get().view();
        var saved = existing.map(r -> { r.change(emoji); return r; })
                .orElseGet(() -> reactions.save(new MessageReaction(messageId, me, emoji)));
        if (message.visibleTo(peer)) events.publishEvent(new ReactionChanged(peer, me, messageId, message.getSender(), emoji));
        return saved.view();
    }

    /** Retire la réaction du titulaire (204, même si elle n'existait plus). */
    @DeleteMapping
    @ResponseStatus(NO_CONTENT)
    @Transactional
    public void remove(Principal principal, @PathVariable long peer, @PathVariable long messageId) {
        long me = users.id(principal);
        var message = message(me, peer, messageId);
        if (reactions.remove(messageId, me) > 0 && message.visibleTo(peer))
            events.publishEvent(new ReactionChanged(peer, me, messageId, message.getSender(), null));
    }
}

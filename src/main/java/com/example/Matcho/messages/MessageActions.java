package com.example.Matcho.messages;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.social.Contacts;
import java.security.Principal;
import java.time.Instant;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Chaque suppression personnelle ne change que la visibilité du titulaire. */
@RestController
@RequestMapping("/api/messages/{peer}")
@Transactional
public class MessageActions {
    public record Captured(long recipient, long actor) {}

    @PostMapping("/capture")
    @ResponseStatus(NO_CONTENT)
    public void capture(Principal principal, @PathVariable long peer) {
        long me = users.id(principal);
        contacts.requireFriends(me, peer);
        if (!mutes.existsByOwnerIdAndPeer(peer, me))
            events.publishEvent(new Captured(peer, me));
    }

    public record Refresh(long member) {}
    public record Hidden(long member, long peer, long first, long through) {}
    public record WithdrawnMedia(String key) {}

    private final CurrentUser users;
    private final MessageRepository messages;
    private final MessageReactionRepository reactions;
    private final ConversationMutes mutes;
    private final Contacts contacts;
    private final ApplicationEventPublisher events;

    MessageActions(CurrentUser users, MessageRepository messages, MessageReactionRepository reactions,
                   ConversationMutes mutes, Contacts contacts, ApplicationEventPublisher events) {
        this.users = users;
        this.messages = messages;
        this.reactions = reactions;
        this.mutes = mutes;
        this.contacts = contacts;
        this.events = events;
    }

    private DirectMessage lock(long me, long peer, long id) {
        return messages.lockPair(me, peer, id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    private void requireAuthor(DirectMessage message, long me, Instant now) {
        if (message.getSender() != me) throw new ResponseStatusException(FORBIDDEN);
        if (!message.visibleTo(me)) throw new ResponseStatusException(NOT_FOUND);
        if (message.getSentAt() == null || !now.isBefore(message.getSentAt().plusSeconds(3600)))
            throw new ResponseStatusException(GONE);
    }

    @PutMapping("/{id}")
    public DirectMessage.View edit(Principal principal, @PathVariable long peer, @PathVariable long id,
                                   @RequestBody MessageController.Text text) {
        long me = users.id(principal);
        var message = lock(me, peer, id);
        var now = Instant.now();
        requireAuthor(message, me, now);
        if (!"TEXT".equals(message.getKind()) || text.body() == null || text.body().isBlank()
                || text.body().length() > 2000) throw new ResponseStatusException(BAD_REQUEST);
        contacts.requireFriends(me, peer);
        String body = MessageController.cleanText(text.body());
        if (!message.getBody().equals(body)) {
            message.edit(body, now);
            events.publishEvent(new Refresh(me));
            events.publishEvent(new com.example.Matcho.safety.SafetyEvents.TextAuthored(me, peer, body,
                    com.example.Matcho.safety.SafetyTicket.Source.EDIT, id));
            if (message.visibleTo(peer)) {
                events.publishEvent(new Refresh(peer));
                events.publishEvent(new TranslationWorker.Request(id));
            }
        }
        var values = reactions.findByMessageIdIn(java.util.List.of(id));
        return message.view(me, values.stream().map(MessageReaction::view).toList(), true);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(NO_CONTENT)
    public void delete(Principal principal, @PathVariable long peer, @PathVariable long id,
                       @RequestParam(defaultValue = "false") boolean everyone) {
        long me = users.id(principal);
        var message = lock(me, peer, id);
        var now = Instant.now();
        if (everyone) {
            if (message.withdrawn() && message.getSender() == me) return;
            requireAuthor(message, me, now);
            if (java.util.Set.of("PHOTO", "GIF", "VOICE", "ONCE").contains(message.getKind())
                    && message.getBody().startsWith("/api/media/"))
                events.publishEvent(new WithdrawnMedia(message.getBody().substring("/api/media/".length())));
            message.withdraw(now);
            reactions.removeAllForMessage(id);
            hidden(peer, me, id, id);
        } else {
            if (!message.visibleTo(me) && !message.withdrawn()) return;
            message.hide(me, now);
        }
        hidden(me, peer, id, id);
    }

    private void hidden(long me, long peer, long first, long through) {
        events.publishEvent(new Hidden(me, peer, first, through));
        events.publishEvent(new Refresh(me));
    }

    @DeleteMapping
    @ResponseStatus(NO_CONTENT)
    public void clear(Principal principal, @PathVariable long peer, @RequestParam long through) {
        long me = users.id(principal);
        if (through <= 0 || me == peer) throw new ResponseStatusException(BAD_REQUEST);
        var now = Instant.now();
        int count = messages.clearSent(me, peer, through, now) + messages.clearReceived(me, peer, through, now);
        if (count > 0) hidden(me, peer, 1, through);
    }

    @PutMapping("/mute")
    @ResponseStatus(NO_CONTENT)
    public void mute(Principal principal, @PathVariable long peer, @RequestParam boolean muted) {
        long me = users.id(principal);
        if (muted) {
            if (mutes.existsByOwnerIdAndPeer(me, peer)) return;
            if (messages.history(me, peer, Long.MAX_VALUE, PageRequest.of(0, 1)).isEmpty())
                throw new ResponseStatusException(NOT_FOUND);
            mutes.save(new ConversationMute(me, peer));
        } else {
            mutes.deleteByOwnerIdAndPeer(me, peer);
        }
        events.publishEvent(new Refresh(me));
    }
}

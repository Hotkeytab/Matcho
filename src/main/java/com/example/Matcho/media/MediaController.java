package com.example.Matcho.media;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.matching.MatchingService;
import com.example.Matcho.messages.*;
import com.example.Matcho.social.Contacts;
import java.security.Principal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Photos de profil et pièces jointes. Les liens ne sont jamais publics. */
@RestController
@RequestMapping("/api")
public class MediaController {
    private final com.example.Matcho.Profile.repository.ProfileRepository profiles;
    private final MessageRepository messages;
    private final MediaStore media;
    @org.springframework.beans.factory.annotation.Autowired private MediaBudget budget;
    private final MediaCodec codec;
    private final CurrentUser users;
    private final Contacts contacts;
    private final MatchingService matches;
    private final Outbox outbox;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final org.springframework.transaction.support.TransactionTemplate tx;

    MediaController(com.example.Matcho.Profile.repository.ProfileRepository profiles,
                    MediaStore media, MediaCodec codec, CurrentUser users, Contacts contacts,
                    MatchingService matches, Outbox outbox, MessageRepository messages,
                    org.springframework.context.ApplicationEventPublisher events,
                    org.springframework.transaction.support.TransactionTemplate tx) {
        this.events = events;
        this.tx = tx;
        this.messages = messages;
        this.profiles=profiles;
        this.media=media;
        this.codec=codec;
        this.users=users;
        this.contacts=contacts;
        this.matches=matches;
        this.outbox=outbox;
    }

    /**
     * Remplace la photo du titulaire. Le champ multipart file reçoit un JPEG ou un PNG.
     *
     * @param principal titulaire authentifié
     * @param file pièce multipart de six Mio au maximum
     * @return adresse de la photo personnelle
     */
    @PutMapping("/photo")
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Map<String,String> replace(Principal principal,@RequestParam MultipartFile file) {
        long id=users.id(principal);
        var portrait=codec.decode(file,false);
        budget.reserve(id,"AVATAR",portrait.bytes().length);
        users.resetSelfie(principal);
        media.save(new MediaAsset("avatar:"+id,id,null,portrait));
        String url="/api/photo/"+id;
        profiles.findByUserId(id).ifPresent(profile -> profile.setPhoto(url));
        return Map.of("url",url);
    }

    /**
     * Retourne le JPEG au titulaire, à ses amis ou au partenaire de la rencontre active.
     *
     * @param principal titulaire authentifié
     * @param owner identifiant du propriétaire de la photo
     * @return photo JPEG sans mise en cache
     */
    @GetMapping("/photo/{owner}")
    public ResponseEntity<byte[]> photo(Principal principal,@PathVariable long owner) {
        long id=users.id(principal);
        if (owner!=id && !matches.paired(id,owner)) contacts.requireFriends(id,owner);
        return response(asset("avatar:"+owner));
    }

    /**
     * Efface la photo personnelle. Une suppression répétée est sans effet.
     *
     * @param principal titulaire authentifié
     */
    @DeleteMapping("/photo")
    @Transactional
    @ResponseStatus(NO_CONTENT)
    public void delete(Principal principal) {
        long id=users.id(principal);
        users.resetSelfie(principal);
        media.deleteById("avatar:"+id);
        profiles.findByUserId(id).ifPresent(profile -> profile.setPhoto(null));
    }

    /**
     * Enregistre une image ou un vocal et son message dans une seule transaction.
     *
     * @param principal titulaire authentifié
     * @param peer identifiant de l’autre membre
     * @param kind PHOTO, VOICE ou GIF (animé, conservé tel quel)
     * @param file pièce multipart de six Mio au maximum
     * @return message privé enregistré
     */
    @PostMapping("/messages/{peer}/media")
    @ResponseStatus(CREATED)
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public DirectMessage send(Principal principal,@PathVariable long peer,@RequestParam String kind,
                              @RequestParam MultipartFile file, @RequestHeader(value="Idempotency-Key", required=false) java.util.UUID key,
                              @RequestHeader(value="Reply-To", required=false) Long replyTo) {
        long me=users.id(principal);
        budget.lockAccount(me);
        contacts.requireFriends(me,peer);
        if (!Set.of("PHOTO","VOICE","GIF","ONCE").contains(kind)) throw new ResponseStatusException(BAD_REQUEST);
        String ref = Outbox.clientReference(me,key);
        var previous = outbox.previous(ref,peer,kind);
        if (previous != null) {
            if (!java.util.Objects.equals(previous.getReplyTo(),replyTo)) throw new ResponseStatusException(CONFLICT);
            return previous;
        }
        String id=UUID.randomUUID().toString();
        var content=kind.equals("GIF") ? codec.gif(file) : codec.decode(file,kind.equals("VOICE"));
        budget.reserve(me,kind,content.bytes().length);
        media.save(new MediaAsset(id,me,peer,content));
        return outbox.publish(me,peer,kind,"/api/media/"+id,ref,replyTo);
    }

    /**
     * Restitue le contenu uniquement aux participants de la conversation, sinon 404.
     *
     * @param principal titulaire authentifié
     * @param id identifiant de la pièce jointe
     * @return contenu de la pièce jointe autorisée
     */
    @GetMapping("/media/{id}")
    public ResponseEntity<byte[]> download(Principal principal,@PathVariable UUID id) {
        long me=users.id(principal);
        var item=asset(id.toString());
        if (item.ownerId!=me && !Objects.equals(item.recipientId,me)) throw new ResponseStatusException(NOT_FOUND);
        long peer = item.ownerId == me ? item.recipientId : item.ownerId;
        if (messages.visibleMedia(me, peer, "/api/media/" + id) == 0) throw new ResponseStatusException(NOT_FOUND);
        return response(item);
    }

    /**
     * Ouvre une photo à vue unique, réservée au destinataire. La première ouverture est enregistrée
     * et l'expéditeur prévenu ; une reprise reste possible 60 secondes (coupure réseau), puis le
     * contenu est effacé du serveur. Les nouveaux envois expirent après 24 h. Les anciens gardent leur délai initial.
     *
     * @return JPEG sans mise en cache, 410 si déjà vue ou expirée
     */
    @PostMapping("/messages/{peer}/{id}/open")
    public ResponseEntity<byte[]> open(Principal principal, @PathVariable long peer, @PathVariable long id) {
        long me = users.id(principal);
        contacts.requireFriends(me, peer);
        // Transaction programmée : l'effacement d'une photo périmée est validé même si l'on répond 410.
        var outcome = tx.execute(status -> {
            var message = messages.lockPair(me, peer, id).orElse(null);
            if (message == null || !message.once() || message.getRecipient() != me || !message.visibleFor(me))
                return Opened.status(NOT_FOUND);
            var now = java.time.Instant.now();
            boolean expired = message.getOpenedAt() == null && message.getSentAt() != null
                    && now.isAfter(message.getSentAt().plus(DirectMessage.ONCE_LIFETIME));
            boolean spent = message.getOpenedAt() != null && now.isAfter(message.getOpenedAt().plus(DirectMessage.ONCE_RETRY));
            if (expired || spent || !message.getBody().startsWith("/api/media/")) {
                erase(message);
                return Opened.status(GONE);
            }
            var item = media.findById(message.getBody().substring("/api/media/".length())).orElse(null);
            if (item == null) {
                message.purge();
                return Opened.status(GONE);
            }
            boolean first = message.getOpenedAt() == null;
            message.open(now);
            if (first) events.publishEvent(new MessageActions.Refresh(message.getSender()));
            return new Opened(null, item);
        });
        if (outcome.error() != null) throw new ResponseStatusException(outcome.error());
        return response(outcome.asset());
    }

    private record Opened(HttpStatus error, MediaAsset asset) {
        static Opened status(HttpStatus error) { return new Opened(error, null); }
    }

    /** Efface régulièrement le contenu des photos à vue unique vues ou expirées. */
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 60000)
    @Transactional
    public void purgeOnce() {
        var now = java.time.Instant.now();
        for (var message : messages.spentOnce(now.minus(DirectMessage.ONCE_RETRY), now.minus(DirectMessage.ONCE_LIFETIME)))
            erase(message);
    }

    private void erase(DirectMessage message) {
        if (message.getBody().startsWith("/api/media/")) media.deleteById(message.getBody().substring("/api/media/".length()));
        message.purge();
    }

    @org.springframework.context.event.EventListener
    void withdraw(MessageActions.WithdrawnMedia event) {
        media.deleteById(event.key());
    }

    private MediaAsset asset(String key) {
        return media.findById(key).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    private ResponseEntity<byte[]> response(MediaAsset asset) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(asset.mime)).body(asset.payload);
    }
}

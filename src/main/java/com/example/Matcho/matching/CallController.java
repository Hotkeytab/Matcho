package com.example.Matcho.matching;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.User.repository.UserRepository;
import com.example.Matcho.social.Contacts;
import com.example.Matcho.Config.Security.RateLimits;
import java.security.Principal;
import java.time.*;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Invitations locales entre amis. La salle de signalisation ne s’ouvre qu’après acceptation. */
@RestController
@RequestMapping("/api/calls")
public class CallController {
    /**
     * Invitation à usage unique dont l’horodatage indique la fin de la sonnerie. [voice] : appel vocal
     * (caméras éteintes au départ) plutôt que vidéo.
     */
    public record Ring(UUID id, long caller, long recipient, Instant expiresAt, boolean ringing, boolean voice) {}
    private final Map<Long,Ring> pending=new HashMap<>();
    private final Contacts contacts;
    private final CurrentUser users;
    private final UserRepository accounts;
    private final MatchingService matches;
    private final RateLimits limits;
    private final ApplicationEventPublisher events;

    CallController(Contacts contacts, CurrentUser users, UserRepository accounts, MatchingService matches,
                   RateLimits limits, ApplicationEventPublisher events) {
        this.contacts=contacts;
        this.users=users;
        this.accounts=accounts;
        this.matches=matches;
        this.limits=limits;
        this.events=events;
    }

    private void check(long caller, long recipient) {
        contacts.requireFriends(caller,recipient);
        for (long id : new long[]{caller, recipient}) {
            CurrentUser.requireEligible(accounts.findById(id).orElse(null));
        }
    }

    /**
     * Attend 15 secondes la confirmation de réception. Retourne la sonnerie ou 409 si déjà occupé.
     *
     * @param principal titulaire authentifié
     * @param peer identifiant de l’autre membre
     * @param voice vrai pour un appel vocal, faux (par défaut) pour un appel vidéo
     * @return invitation et date d’expiration
     */
    @PostMapping("/{peer}")
    public Ring invite(Principal principal,@PathVariable long peer,@RequestParam(defaultValue="false") boolean voice) {
        long me=users.id(principal);
        limits.check(RateLimits.Action.SEARCH,"user:"+principal.getName());
        check(me,peer);
        Ring ring;
        synchronized (pending) {
            expire();
            if (pending.containsKey(me) || pending.containsKey(peer) || matches.busy(me) || matches.busy(peer))
                throw new ResponseStatusException(CONFLICT);
            ring=new Ring(UUID.randomUUID(),me,peer,Instant.now().plusSeconds(15),false,voice);
            pending.put(me,ring);
            pending.put(peer,ring);
        }
        events.publishEvent(ring);
        return ring;
    }

    /**
     * Renvoie l’invitation en cours du compte, ou 404 si elle a expiré.
     *
     * @param principal titulaire authentifié
     * @return sonnerie en cours
     */
    @GetMapping
    public Ring current(Principal principal) {
        long id=users.id(principal);
        Ring ring;
        synchronized (pending) {
            expire();
            ring=pending.get(id);
        }
        if (ring==null) throw new ResponseStatusException(NOT_FOUND);
        check(ring.caller(),ring.recipient());
        return ring;
    }

    /** Seul le destinataire qui affiche l'appel peut démarrer les 45 secondes de sonnerie. */
    @PutMapping("/{invitation}/ringing")
    public Ring ringing(Principal principal, @PathVariable UUID invitation) {
        long id = users.id(principal);
        Ring current = current(principal);
        if (!current.id().equals(invitation)) throw new ResponseStatusException(NOT_FOUND);
        if (current.recipient() != id) throw new ResponseStatusException(FORBIDDEN);
        synchronized (pending) {
            expire();
            Ring ring = pending.get(id);
            if (ring == null || !ring.id().equals(invitation)) throw new ResponseStatusException(NOT_FOUND);
            if (ring.ringing()) return ring;
            Ring confirmed = new Ring(invitation, ring.caller(), id, Instant.now().plusSeconds(45), true, ring.voice());
            pending.put(id, confirmed);
            pending.put(ring.caller(), confirmed);
            return confirmed;
        }
    }

    private Ring take(long id,UUID reference,boolean accept) {
        synchronized (pending) {
            expire();
            var ring=pending.get(id);
            if (ring==null || !ring.id().equals(reference)) throw new ResponseStatusException(NOT_FOUND);
            if (accept && ring.recipient()!=id) throw new ResponseStatusException(FORBIDDEN);
            pending.remove(ring.caller());
            pending.remove(ring.recipient());
            return ring;
        }
    }

    /**
     * Seul le destinataire accepte. Retourne la salle privée partagée avec l’appelant.
     *
     * @param principal titulaire authentifié
     * @param invitation référence unique de la sonnerie
     * @return vue de la salle du destinataire
     */
    @PostMapping("/{invitation}/accept")
    public MatchingService.Match accept(Principal principal,@PathVariable UUID invitation) {
        var ring=take(users.id(principal),invitation,true);
        check(ring.caller(),ring.recipient());
        return matches.direct(ring.caller(),ring.recipient(),ring.voice());
    }

    /**
     * Refuse ou annule la sonnerie correspondante, sans affecter une autre invitation.
     *
     * @param principal titulaire authentifié
     * @param invitation référence unique de la sonnerie
     */
    @DeleteMapping("/{invitation}")
    @ResponseStatus(NO_CONTENT)
    public void decline(Principal principal,@PathVariable UUID invitation) {
        take(users.id(principal),invitation,false);
    }

    /**
     * Consulte la salle active sans démarrer de recherche aléatoire.
     *
     * @param principal titulaire authentifié
     * @return vue de la salle pour le titulaire
     */
    @GetMapping("/active")
    public MatchingService.Match active(Principal principal) { return matches.active(users.id(principal)); }

    /** Retire les sonneries sans réponse. */
    @Scheduled(fixedDelay=10000)
    public void expire() {
        synchronized (pending) {
            Instant now=Instant.now();
            pending.values().removeIf(r -> !now.isBefore(r.expiresAt()));
        }
    }
}

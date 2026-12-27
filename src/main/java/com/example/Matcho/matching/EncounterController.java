package com.example.Matcho.matching;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.social.Contacts;
import java.security.Principal;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Historique et réactions visibles du titulaire uniquement. */
@RestController
@RequestMapping("/api/encounters")
public class EncounterController {
    /** Rencontre vue par un seul titulaire. */
    public record Entry(String room, long peer, Instant startedAt, boolean direct, boolean liked, boolean favorite,
                        boolean friend, boolean matched) {}
    /** Les propriétés absentes ne modifient pas les indicateurs précédents. */
    public record Reaction(Boolean liked, Boolean favorite) {}
    private final Encounters encounters;
    private final CurrentUser users;
    private final Contacts contacts;
    private final MatchingService matches;

    EncounterController(Encounters encounters, CurrentUser users, Contacts contacts, MatchingService matches) {
        this.encounters=encounters;
        this.users=users;
        this.contacts=contacts;
        this.matches=matches;
    }

    /**
     * Liste les 50 rencontres de la page, éventuellement limitées aux favoris ou aux likes.
     *
     * @param principal titulaire authentifié
     * @param page numéro de page à partir de zéro
     * @param favorites restreindre aux rencontres favorites
     * @param likes restreindre aux rencontres aimées
     * @return rencontres du titulaire par ordre décroissant
     */
    @GetMapping
    public List<Entry> history(Principal principal, @RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="false") boolean favorites, @RequestParam(defaultValue="false") boolean likes) {
        if (page<0 || page>Integer.MAX_VALUE/50) throw new ResponseStatusException(BAD_REQUEST);
        long id=users.id(principal);
        var friends=contacts.lists(id).friends();
        var entries = encounters.history(id,favorites,likes,PageRequest.of(page,50));
        if (entries.isEmpty()) return List.of();
        var matched = encounters.matchedRooms(id, entries.stream().map(e -> e.room).toList());
        return entries.stream().map(e -> e.view(friends.contains(e.peerId), matched.contains(e.room))).toList();
    }

    /**
     * Modifie les indicateurs fournis sur sa propre rencontre. Le like reste privé tant qu’il n’est pas
     * réciproque. Si l’autre membre a déjà aimé, c’est un match : amitié créée et alerte MATCH.
     * Le champ friend de la réponse passe alors à vrai.
     *
     * @param principal titulaire authentifié
     * @param room UUID de la salle
     * @param input valeurs du corps JSON
     * @return état personnel de la rencontre
     */
    @PatchMapping("/{room}")
    @Transactional
    public Entry react(Principal principal,@PathVariable UUID room,@RequestBody Reaction input) {
        long id=users.id(principal);
        var peer = matches.peerInRoom(id, room);
        var pair = encounters.lockPair(List.of(id+":"+room, peer.orElse(id)+":"+room));
        var encounter = pair.stream().filter(e -> e.memberId == id).findFirst()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        if (input.liked()==null && input.favorite()==null) throw new ResponseStatusException(BAD_REQUEST);
        if ((Boolean.TRUE.equals(input.liked()) || Boolean.TRUE.equals(input.favorite()))
                && contacts.excluded(id,encounter.peerId)) throw new ResponseStatusException(FORBIDDEN);
        if (input.liked()!=null) {
            if (!input.liked() || encounter.directCall || peer.isEmpty() || matches.peerInRoom(id,room).isEmpty())
                throw new ResponseStatusException(CONFLICT);
            encounter.liked=true;
        }
        if (input.favorite()!=null) encounter.favorite=input.favorite();
        boolean matched = encounter.liked && encounters.matchedRooms(id, List.of(room.toString())).contains(encounter.room);
        if (input.liked()!=null && matched) contacts.match(id,encounter.peerId);
        return encounter.view(contacts.lists(id).friends().contains(encounter.peerId), matched);
    }
}

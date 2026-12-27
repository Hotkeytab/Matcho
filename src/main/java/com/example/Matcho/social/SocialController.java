package com.example.Matcho.social;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.matching.MatchingService;
import java.security.Principal;
import org.springframework.http.ResponseEntity;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Contacts, confidentialité et préférences du compte authentifié. */
@RestController
@RequestMapping("/api")
public class SocialController {
    private final Contacts contacts;
    private final CurrentUser users;
    private final PreferenceStore preferences;
    private final Presence presence;
    private final Blocks blocks;
    private final MatchingService matches;

    SocialController(Contacts contacts, CurrentUser users, PreferenceStore preferences, Presence presence,
                     Blocks blocks, MatchingService matches) {
        this.contacts=contacts;
        this.users=users;
        this.preferences=preferences;
        this.presence=presence;
        this.blocks=blocks;
        this.matches=matches;
    }

    /**
     * Retourne les identifiants des amis et des invitations entrantes et sortantes.
     *
     * @param principal titulaire authentifié
     * @return amis et demandes en attente
     */
    @GetMapping("/friends")
    public Contacts.Lists friends(Principal principal) { return contacts.lists(users.id(principal)); }

    /**
     * Invite le compte désigné. Une invitation inverse déjà présente donne 409.
     *
     * @param principal titulaire authentifié
     * @param peer identifiant de l’autre membre
     */
    @PostMapping("/friends/{peer}")
    @ResponseStatus(NO_CONTENT)
    public void invite(Principal principal, @PathVariable long peer) { contacts.invite(users.id(principal),peer); }

    /**
     * Accepte ou refuse une invitation reçue avec le paramètre accept. Retourne 204 ou 404.
     *
     * @param principal titulaire authentifié
     * @param peer identifiant de l’autre membre
     * @param accept vrai pour accepter, faux pour refuser
     */
    @PutMapping("/friends/{peer}")
    @ResponseStatus(NO_CONTENT)
    public void decide(Principal principal,@PathVariable long peer,@RequestParam boolean accept) {
        contacts.decide(users.id(principal),peer,accept);
    }

    /**
     * Retire les deux liens ou annule une invitation. Retourne 204.
     *
     * @param principal titulaire authentifié
     * @param peer identifiant de l’autre membre
     */
    @DeleteMapping("/friends/{peer}")
    @ResponseStatus(NO_CONTENT)
    public void remove(Principal principal,@PathVariable long peer) { contacts.remove(users.id(principal),peer); }

    /**
     * Liste les blocages initiés par le titulaire.
     *
     * @param principal titulaire authentifié
     * @return identifiants bloqués par le titulaire
     */
    @GetMapping("/blocks")
    public List<Long> blocks(Principal principal) { return blocks.mine(users.id(principal)); }

    @GetMapping("/blocks/profiles")
    public List<Blocks.BlockedProfile> blockedProfiles(Principal principal) {
        return blocks.profiles(users.id(principal));
    }

    /**
     * Bloque un compte et termine sa rencontre éventuelle avec le titulaire.
     *
     * @param principal titulaire authentifié
     * @param peer identifiant de l’autre membre
     */
    @PutMapping("/blocks/{peer}")
    public ResponseEntity<Void> block(Principal principal,@PathVariable long peer) {
        long id=users.id(principal);
        long seconds = contacts.block(id,peer);
        if (seconds > 0) return ResponseEntity.status(CONFLICT).header("Retry-After", Long.toString(seconds)).build();
        matches.exclude(id,peer);
        return ResponseEntity.noContent().build();
    }

    /**
     * Retire son propre blocage sans annuler les signalements ni le blocage inverse.
     *
     * @param principal titulaire authentifié
     * @param peer identifiant de l’autre membre
     */
    @DeleteMapping("/blocks/{peer}")
    @ResponseStatus(NO_CONTENT)
    public void unblock(Principal principal,@PathVariable long peer) {
        contacts.unblock(users.id(principal), peer);
    }

    /**
     * Retourne les paramètres persistés ou les valeurs par défaut.
     *
     * @param principal titulaire authentifié
     * @return valeurs des préférences de recherche et de confidentialité
     */
    @GetMapping("/preferences")
    public Preferences.Settings settings(Principal principal) { return preferences.settings(users.id(principal)); }

    /**
     * Remplace les filtres et les consentements du titulaire. Retourne les valeurs normalisées.
     *
     * @param principal titulaire authentifié
     * @param settings ensemble des nouvelles préférences
     * @return paramètres enregistrés
     */
    @PutMapping("/preferences")
    public Preferences.Settings update(Principal principal,@RequestBody Preferences.Settings settings) {
        long id=users.id(principal);
        var saved=preferences.save(new Preferences(id, settings));
        matches.stopWaiting(id);
        return saved.settings();
    }

    /**
     * Prolonge la présence de 60 secondes sans entrer dans la file vidéo.
     *
     * @param principal titulaire authentifié
     */
    @PutMapping("/presence")
    @ResponseStatus(NO_CONTENT)
    public void online(Principal principal) { presence.touch(users.id(principal)); }

    /**
     * Retire la présence du compte dès le passage hors ligne.
     *
     * @param principal titulaire authentifié
     */
    @DeleteMapping("/presence")
    @ResponseStatus(NO_CONTENT)
    public void offline(Principal principal) { presence.offline(users.id(principal)); }

    /**
     * Retourne vrai pour un ami présent et visible, 403 sans amitié active.
     *
     * @param principal titulaire authentifié
     * @param peer identifiant de l’autre membre
     * @return visibilité en ligne du contact
     */
    @GetMapping("/presence/{peer}")
    public boolean status(Principal principal,@PathVariable long peer) {
        contacts.requireFriends(users.id(principal),peer);
        return preferences.settings(peer).showPresence() && presence.online(peer);
    }
}

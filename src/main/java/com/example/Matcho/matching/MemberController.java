package com.example.Matcho.matching;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import java.security.Principal;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.example.Matcho.Profile.repository.ProfileRepository;
import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.User.repository.UserRepository;

/** Compte du titulaire et fiches publiques des membres avec qui il est en relation. */
@RestController
public class MemberController {
    /**
     * Vue complète du compte connecté, réservée à son titulaire.
     *
     * @param id identifiant à utiliser dans PUT /api/users/{id}
     * @param videoAllowed vrai si l’adresse est confirmée et l’âge déclaré d’au moins 18 ans
     * @param profileId identifiant à utiliser dans PUT /api/profiles/{id}
     */
    public record Me(long id, String username, String email, boolean emailVerified, String firstName,
                     String lastName, String gender, String country, LocalDate dateOfBirth, Integer age,
                     String phoneNumber, int coins, String role, boolean videoAllowed, Long profileId,
                     String bio, String photoUrl, boolean selfiePassed, boolean photoMatched, String matchoCode, java.time.LocalDate joinedOn) {}

    private final CurrentUser current;
    private final UserRepository users;
    private final ProfileRepository profiles;
    private final Members members;

    MemberController(CurrentUser current, UserRepository users, ProfileRepository profiles, Members members) {
        this.current = current;
        this.users = users;
        this.profiles = profiles;
        this.members = members;
    }

    /**
     * Retourne le compte connecté avec son identifiant, à charger au démarrage de l’application.
     *
     * @param principal titulaire authentifié
     * @return compte du titulaire sans mot de passe
     */
    @GetMapping("/api/me")
    public Me me(Principal principal) {
        var user = users.findById(current.id(principal)).orElseThrow();
        var profile = profiles.findByUserId(user.getId()).orElse(null);
        boolean video;
        try {
            CurrentUser.requireEligible(user);
            video = true;
        } catch (ResponseStatusException denied) {
            video = false;
        }
        return new Me(user.getId(), user.getUsername(), user.getEmail(), user.isEmailVerified(), user.getFirstName(),
                user.getLastName(), user.getGender(), user.getCountry(), user.getDateOfBirth(),
                Members.age(user.getDateOfBirth()), user.getPhoneNumber(), user.getCoins(), user.getRole().getName(),
                video, profile == null ? null : profile.getId(), profile == null ? null : profile.getBio(),
                profile == null || profile.getPhoto() == null ? null : "/api/photo/" + user.getId(), user.selfiePassed(), user.photoMatched(), user.matchoCode(),
                user.getCreatedAt()==null ? null : user.getCreatedAt().toLocalDate());
    }

    /**
     * Fiche publique d’un membre en relation avec le titulaire, sinon 404.
     *
     * @param principal titulaire authentifié
     * @param id identifiant du membre
     * @return fiche publique
     */
    @GetMapping("/api/members/{id}")
    public Members.Card member(Principal principal, @PathVariable long id) {
        return members.visible(current.id(principal), id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    /**
     * Fiches de plusieurs membres en un appel, pour les listes d’amis, de conversations et de rencontres.
     * Les identifiants invisibles sont simplement omis. 50 identifiants au maximum.
     *
     * @param principal titulaire authentifié
     * @param ids identifiants séparés par des virgules
     * @return fiches visibles, dans l’ordre demandé
     */
    @GetMapping("/api/members")
    public List<Members.Card> members(Principal principal, @RequestParam List<Long> ids) {
        var unique = new LinkedHashSet<>(ids);
        if (unique.isEmpty() || unique.size() > 50) throw new ResponseStatusException(BAD_REQUEST);
        long viewer = current.id(principal);
        return unique.stream().map(id -> members.visible(viewer, id)).flatMap(java.util.Optional::stream).toList();
    }
}

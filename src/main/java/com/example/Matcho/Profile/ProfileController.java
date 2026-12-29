package com.example.Matcho.Profile;

import com.example.Matcho.Profile.model.Profile;
import com.example.Matcho.Profile.service.ProfileService;
import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.User.repository.UserRepository;
import java.security.Principal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/**
 * Gère le profil personnel. Les recherches collectives sont réservées aux administrateurs par la
 * configuration HTTP.
 */
@RestController
@RequestMapping("/api/profiles")
public class ProfileController {
    private final ProfileService service;
    private final CurrentUser current;
    private final UserRepository users;
    private final org.springframework.context.ApplicationEventPublisher events;

    ProfileController(ProfileService service, CurrentUser current, UserRepository users,
                      org.springframework.context.ApplicationEventPublisher events) {
        this.events = events;
        this.service = service;
        this.current = current;
        this.users = users;
    }

    /**
     * Retourne le profil du titulaire. Le même statut 404 masque la différence entre un profil absent et
     * celui d’un tiers.
     */
    private Profile owned(Principal principal, long id) {
        var profile = service.getProfileById(id);
        if (profile == null || profile.getUser().getId() != current.id(principal))
            throw new ResponseStatusException(NOT_FOUND);
        return profile;
    }

    /**
     * Copie uniquement les cinq champs de présentation après validation de leur longueur. Un champ
     * absent est remis à null lors du remplacement.
     */
    private void copy(Profile input, Profile target) {
        for (String value : new String[]{input.getPhoto(), input.getBio(), input.getLocation(),
                input.getWebsite(), input.getSocialLinks()})
            if (value != null && value.length() > 255) throw new ResponseStatusException(BAD_REQUEST);
        // Les photos sont gérées exclusivement par le service de médias authentifié.
        if (input.getPhoto()!=null && !java.util.Objects.equals(input.getPhoto(),target.getPhoto()))
            throw new ResponseStatusException(BAD_REQUEST);
        if (input.getBio() != null && !input.getBio().isBlank() && !input.getBio().equals(target.getBio())
                && target.getUser() != null)
            events.publishEvent(new com.example.Matcho.safety.SafetyEvents.TextAuthored(target.getUser().getId(), null,
                    input.getBio(), com.example.Matcho.safety.SafetyTicket.Source.BIO, null));
        target.setBio(input.getBio());
        target.setLocation(input.getLocation());
        target.setWebsite(input.getWebsite());
        target.setSocialLinks(input.getSocialLinks());
    }

    /**
     * Crée le profil personnel depuis les champs publics. Retourne le profil ou 409 si déjà créé.
     *
     * @param principal identité authentifiée par Spring Security
     * @param input champs de présentation du profil
     * @return nouveau profil associé au titulaire
     */
    @PostMapping
    @Transactional
    public Profile create(Principal principal, @RequestBody Profile input) {
        var user = users.findById(current.id(principal)).orElseThrow();
        if (user.getProfile() != null) throw new ResponseStatusException(CONFLICT);
        var profile = new Profile();
        profile.setUser(user);
        copy(input, profile);
        user.setProfile(profile);
        return service.saveProfile(profile);
    }

    /**
     * Remplace les champs publics de son profil par ID. Retourne le profil ou 404.
     *
     * @param principal identité authentifiée par Spring Security
     * @param id identifiant du profil
     * @param input champs de présentation du profil
     * @return profil enregistré après remplacement
     */
    @PutMapping("/{id}")
    @Transactional
    public Profile update(Principal principal, @PathVariable long id, @RequestBody Profile input) {
        var profile = owned(principal, id);
        copy(input, profile);
        return service.updateProfile(profile);
    }

    /**
     * Recherche son profil par ID de profil. Retourne le profil ou 404.
     *
     * @param principal identité authentifiée par Spring Security
     * @param id identifiant du profil
     * @return profil du titulaire
     */
    @GetMapping("/{id}")
    public Profile get(Principal principal, @PathVariable long id) { return owned(principal, id); }

    /**
     * Recherche son profil par ID du compte. Retourne le profil ou 404.
     *
     * @param principal identité authentifiée par Spring Security
     * @param userId identifiant du compte
     * @return profil correspondant au compte demandé
     */
    @GetMapping("/user/{userId}")
    public Profile byUser(Principal principal, @PathVariable long userId) {
        if (current.id(principal) != userId) throw new ResponseStatusException(NOT_FOUND);
        var profile = service.getProfileByUserId(userId);
        if (profile == null) throw new ResponseStatusException(NOT_FOUND);
        return profile;
    }

    /**
     * Administration uniquement. Retourne les profils de la localité fournie.
     *
     * @param location localité recherchée
     * @return profils de la localité
     */
    @GetMapping("/location/{location}")
    public List<Profile> location(@PathVariable String location) { return service.getProfilesByLocation(location); }

    /**
     * Administration uniquement. Retourne les profils créés après la date ISO fournie.
     *
     * @param date borne temporelle exclusive
     * @return profils postérieurs à la date
     */
    @GetMapping("/createdAfter/{date}")
    public List<Profile> since(@PathVariable LocalDateTime date) { return service.getProfilesCreatedAfter(date); }

    /**
     * Administration uniquement. Sans paramètre, retourne tous les profils.
     *
     * @return liste complète des profils
     */
    @GetMapping
    public List<Profile> all() { return service.getAllProfiles(); }

    /**
     * Supprime son profil par ID et détache le compte. Retourne 204 ou 404.
     *
     * @param principal identité authentifiée par Spring Security
     * @param id identifiant du profil
     */
    @DeleteMapping("/{id}")
    @ResponseStatus(NO_CONTENT)
    @Transactional
    public void delete(Principal principal, @PathVariable long id) {
        var profile = owned(principal, id);
        profile.getUser().setProfile(null);
        service.deleteProfile(id);
    }
}

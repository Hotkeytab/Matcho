package com.example.Matcho.User;

import com.example.Matcho.User.repository.UserRepository;
import java.security.Principal;
import org.springframework.stereotype.Component;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Résout l’identité authentifiée côté serveur pour éviter d’accepter un identifiant de titulaire fourni
 * dans le corps HTTP.
 */
@Component
public class CurrentUser {
    private final UserRepository users;

    public void requireSelfie(Principal principal) {
        var user = principal == null ? null : users.findByUsername(principal.getName());
        if (user == null || !user.selfiePassed()) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    public void resetSelfie(Principal principal) {
        var account = users.lockForSelfie(principal.getName()).orElseThrow();
        account.resetSelfie();
        account.publishCard(false);
    }

    /**
     * Résout le titulaire depuis le dépôt des comptes.
     * @param users accès aux comptes actifs
     */
    public CurrentUser(UserRepository users) {
        this.users = users;
    }

    /**
     * Exige une adresse confirmée et un âge déclaré de 18 ans au moins à la date UTC. Refuse avec 403 si
     * la date manque.
     *
     * @param principal identité authentifiée par Spring Security
     */
    public void requireVideoAccess(Principal principal) {
        requireEligible(users.findByUsername(principal.getName()));
    }

    /**
     * Vérifie les mêmes conditions pour chaque participant à un appel direct ou aléatoire.
     *
     * @param user compte dont les droits vidéo sont vérifiés
     */
    /** Majeur selon la date déclarée : 18 ans révolus en UTC, au plus 120 ans, date obligatoire. */
    public static boolean adult(java.time.LocalDate birth) {
        var today = java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        return birth != null && !birth.isAfter(today.minusYears(18)) && !birth.isBefore(today.minusYears(120));
    }

    /** Compte existant, actif ou non, dont la date déclarée est celle d'un adulte. */
    public boolean adult(long id) {
        return users.findById(id).map(u -> adult(u.getDateOfBirth())).orElse(false);
    }

    public static void requireEligible(com.example.Matcho.User.model.User user) {
        if (user == null || !"active".equalsIgnoreCase(user.getStatus()) || !user.selfiePassed() || !user.isEmailVerified() || user.getDateOfBirth() == null ||
                user.getDateOfBirth().plusYears(18).isAfter(java.time.LocalDate.now(java.time.ZoneOffset.UTC)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    /**
     * Retourne l’identifiant du compte actif lié au principal ou refuse avec 403 s’il est absent ou
     * désactivé.
     *
     * @param principal identité authentifiée par Spring Security
     * @return identifiant interne du titulaire
     */
    public long id(Principal principal) {
        var user = users.findByUsername(principal.getName());
        if (user == null || !"active".equalsIgnoreCase(user.getStatus()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return user.getId();
    }
}

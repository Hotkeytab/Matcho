package com.example.Matcho.matching;

import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.Matcho.Profile.repository.ProfileRepository;
import com.example.Matcho.User.model.User;
import com.example.Matcho.User.repository.UserRepository;
import com.example.Matcho.social.Contacts;
import com.example.Matcho.social.PreferenceStore;
import com.example.Matcho.social.Presence;

/**
 * Fiches publiques des membres, comme sur une application de rencontre vidéo : pseudo, âge, genre,
 * pays et bio. Le nom réel, l’adresse, le téléphone et la date de naissance ne sortent jamais.
 *
 * <p>Une fiche n’est visible que par les personnes déjà en relation : partenaire de l’appel en cours,
 * personne déjà rencontrée, ami, invitation envoyée ou reçue, conversation existante. Un blocage
 * la masque dans les deux sens. Une fiche invisible et un compte absent répondent tous deux 404.
 */
@Service
@Transactional(readOnly = true)
public class Members {
    /**
     * Fiche affichée au-dessus de la vidéo, dans la liste d’amis ou dans les conversations.
     *
     * @param id identifiant du membre
     * @param username pseudonyme affiché
     * @param age âge calculé en UTC, null si non déclaré
     * @param gender genre déclaré
     * @param country code pays sur deux lettres, null si non renseigné
     * @param bio présentation libre
     * @param photoUrl chemin GET de la photo si elle existe et si le lecteur y a droit, sinon null
     * @param friend vrai si l’amitié est réciproque
     * @param online présence en ligne, renseignée uniquement pour un ami qui l’affiche, sinon null
     */
    public record Card(long id, String username, Integer age, String gender, String country, String bio,
                       String photoUrl, boolean friend, Boolean online, boolean selfiePassed, boolean photoMatched, Integer pet) {}

    private final UserRepository users;
    private final ProfileRepository profiles;
    private final Encounters encounters;
    private final Contacts contacts;
    private final MatchingService matches;
    private final Presence presence;
    private final PreferenceStore preferences;
    private final JdbcTemplate sql;

    Members(UserRepository users, ProfileRepository profiles, Encounters encounters, Contacts contacts,
            MatchingService matches, Presence presence, PreferenceStore preferences, JdbcTemplate sql) {
        this.users = users;
        this.profiles = profiles;
        this.encounters = encounters;
        this.contacts = contacts;
        this.matches = matches;
        this.presence = presence;
        this.preferences = preferences;
        this.sql = sql;
    }

    /** Âge révolu en UTC, null sans date déclarée. */
    public static Integer age(LocalDate birth) {
        return birth == null ? null : Period.between(birth, LocalDate.now(ZoneOffset.UTC)).getYears();
    }

    /**
     * Retourne la fiche si le lecteur est en relation avec ce membre.
     *
     * @param viewer identifiant du lecteur
     * @param target identifiant du membre consulté
     * @return fiche visible ou vide
     */
    public Optional<Card> visible(long viewer, long target) {
        var user = users.findById(target).orElse(null);
        if (user == null || !"active".equalsIgnoreCase(user.getStatus())) return Optional.empty();
        if (viewer == target) return Optional.of(card(viewer, user, true, false));
        if (contacts.excluded(viewer, target)) return Optional.empty();
        boolean paired = matches.paired(viewer, target);
        var lists = contacts.lists(viewer);
        boolean friend = lists.friends().contains(target);
        boolean related = paired || friend || lists.incoming().contains(target) || lists.outgoing().contains(target)
                || encounters.existsByMemberIdAndPeerId(viewer, target) || conversation(viewer, target);
        return related ? Optional.of(card(viewer, user, paired, friend)) : Optional.empty();
    }

    /**
     * Fiche du partenaire au moment de la mise en relation. L’appel en cours suffit à la rendre visible.
     *
     * @param peer identifiant du partenaire
     * @return fiche du partenaire ou null si le compte n’est plus actif
     */
    Card forMatch(long peer) {
        var user = users.findById(peer).orElse(null);
        if (user == null || !"active".equalsIgnoreCase(user.getStatus())) return null;
        return card(-1, user, true, false);
    }

    private boolean conversation(long a, long b) {
        Integer n = sql.queryForObject("select count(*) from direct_messages where (expires_at is null or expires_at>current_timestamp) and withdrawn_at is null and "
                + "((sender=? and recipient=? and sender_hidden_at is null) or (sender=? and recipient=? and recipient_hidden_at is null))",
                Integer.class, a, b, b, a);
        return n != null && n > 0;
    }

    private Card card(long viewer, User user, boolean photoAllowed, boolean friend) {
        var profile = profiles.findByUserId(user.getId()).orElse(null);
        boolean hasPhoto = profile != null && profile.getPhoto() != null;
        // La photo suit la règle existante de GET /api/photo/{owner} : titulaire, ami ou partenaire actif.
        String photo = hasPhoto && (photoAllowed || friend || viewer == user.getId()) ? "/api/photo/" + user.getId() : null;
        Boolean online = friend && preferences.settings(user.getId()).showPresence() ? presence.online(user.getId()) : null;
        return new Card(user.getId(), user.getUsername(), age(user.getDateOfBirth()), user.getGender(), user.getCountry(),
                profile == null ? null : profile.getBio(), photo, friend, online, user.selfiePassed(), user.photoMatched(),
                friend ? sql.query("select friend_pet from astral_accounts where owner=?",
                        rs -> rs.next() ? rs.getObject(1,Integer.class) : null, user.getId()) : null);
    }
}

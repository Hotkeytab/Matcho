package com.example.Matcho.social;

import jakarta.persistence.*;
import java.util.Locale;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Les filtres absents acceptent toutes les valeurs. La traduction locale exige un consentement. */
@Entity
@Table(name="member_preferences")
public class Preferences {
    @Id private Long memberId;
    private String country;
    private String gender;
    private Integer minAge;
    private Integer maxAge;
    private String language;
    private boolean translation;
    private boolean notifications;
    private boolean showPresence;

    /** Les deux consentements et la visibilité sont indépendants des filtres vidéo. */
    public record Settings(String country, String gender, Integer minAge, Integer maxAge,
                           String language, boolean translation, boolean notifications, boolean showPresence) {}

    /** Constructeur de persistance. */
    protected Preferences() {}

    /**
     * Normalise les filtres et refuse les bornes incohérentes.
     * @param member identifiant du titulaire
     * @param s réglages reçus du titulaire
     */
    public Preferences(long member, Settings s) {
        memberId = member;
        if (s.country() != null && !s.country().matches("[A-Za-z]{2}") ||
            s.gender() != null && (s.gender().isBlank() || s.gender().length() > 40) ||
            s.language() != null && !s.language().matches("[a-z]{2,3}") ||
            s.translation() && s.language() == null ||
            s.minAge() != null && (s.minAge() < 18 || s.minAge() > 120) ||
            s.maxAge() != null && (s.maxAge() < 18 || s.maxAge() > 120) ||
            s.minAge() != null && s.maxAge() != null && s.minAge() > s.maxAge())
            throw new ResponseStatusException(BAD_REQUEST);
        country = s.country() == null ? null : s.country().toUpperCase(Locale.ROOT);
        gender = s.gender() == null ? null : s.gender().strip();
        minAge = s.minAge();
        maxAge = s.maxAge();
        language = s.language();
        translation = s.translation();
        notifications = s.notifications();
        showPresence = s.showPresence();
    }

    /**
     * Projette les champs enregistrés vers le format API.
     *
     * @return valeurs des préférences de recherche et de confidentialité
     */
    public Settings settings() {
        return new Settings(country, gender, minAge, maxAge, language, translation, notifications, showPresence);
    }

    /**
     * Active les alertes internes et la visibilité, sans traduction ni filtre.
     *
     * @return paramètres appliqués en l’absence de personnalisation
     */
    public static Settings defaults() {
        return new Settings(null, null, null, null, null, false, true, true);
    }
}

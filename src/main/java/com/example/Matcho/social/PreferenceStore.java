package com.example.Matcho.social;

import org.springframework.data.jpa.repository.JpaRepository;

/** Paramètres personnels, avec valeurs par défaut pour les comptes existants. */
public interface PreferenceStore extends JpaRepository<Preferences, Long> {
    /**
     * Charge la configuration du titulaire ou les paramètres initiaux.
     * @param id identifiant du compte
     * @return préférences applicables à la prochaine recherche
     */
    default Preferences.Settings settings(long id) {
        return findById(id).map(Preferences::settings).orElseGet(Preferences::defaults);
    }
}

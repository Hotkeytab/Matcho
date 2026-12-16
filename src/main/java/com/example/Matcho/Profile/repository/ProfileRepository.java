package com.example.Matcho.Profile.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import com.example.Matcho.Profile.model.Profile;

/** Recherches par titulaire, localisation ou date de création. Les listes ne sont pas paginées. */
@Repository
public interface ProfileRepository extends JpaRepository<Profile, Long> {
    /**
     * Recherche par identifiant du compte propriétaire. Le résultat est vide si le profil est absent.
     *
     * @param userId identifiant du compte
     * @return profil du compte, si présent
     */
    Optional<Profile> findByUserId(Long userId);

    /**
     * Retourne les profils de la localité fournie, sans filtrage géographique par distance.
     *
     * @param location localité recherchée
     * @return profils de la localité
     */
    List<Profile> findByLocation(String location);

    /**
     * Exclut les profils créés exactement à la date limite.
     *
     * @param date borne temporelle exclusive
     * @return profils postérieurs à la borne
     */
    List<Profile> findByCreatedAtAfter(LocalDateTime date);
}
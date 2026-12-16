package com.example.Matcho.Profile.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.example.Matcho.Profile.model.Profile;
import com.example.Matcho.Profile.repository.ProfileRepository;

import jakarta.transaction.Transactional;

/**
 * Persistance des profils. Le contrôleur vérifie le titulaire et sélectionne les champs autorisés avant
 * la sauvegarde.
 */
@Service
public class ProfileService {
private  ProfileRepository profileRepository;

    /**
     * Confie la persistance des profils au dépôt injecté.
     * @param profileRepository dépôt des profils
     */
    public ProfileService(ProfileRepository profileRepository) {
        this.profileRepository = profileRepository;
    }

    /**
     * Initialise les dates de création et de modification puis retourne le profil enregistré.
     *
     * @param profile profil à enregistrer
     * @return profil enregistré avec ses dates initiales
     */
    public Profile saveProfile(Profile profile) {
        profile.setCreatedAt(LocalDateTime.now());
        profile.setUpdatedAt(LocalDateTime.now());
        return profileRepository.save(profile);
    }

    /**
     * Actualise la date de modification puis enregistre le profil déjà contrôlé par l’appelant.
     *
     * @param profile profil à enregistrer
     * @return profil enregistré avec sa nouvelle date de modification
     */
    public Profile updateProfile(Profile profile) {
        profile.setUpdatedAt(LocalDateTime.now());
        return profileRepository.save(profile);
    }

    /**
     * Recherche par identifiant de profil et retourne null en l’absence de résultat.
     *
     * @param id identifiant du profil
     * @return profil trouvé ou null
     */
    public Profile getProfileById(Long id) {
        return profileRepository.findById(id).orElse(null);
    }

    /**
     * Recherche par identifiant du compte propriétaire et retourne null si son profil est absent.
     *
     * @param userId identifiant du compte
     * @return profil trouvé ou null
     */
    public Profile getProfileByUserId(Long userId) {
        return profileRepository.findByUserId(userId).orElse(null);
    }

    /**
     * Retourne les profils dont la localisation correspond à la valeur fournie.
     *
     * @param location localité recherchée
     * @return profils de la localité
     */
    public List<Profile> getProfilesByLocation(String location) {
        return profileRepository.findByLocation(location);
    }

    /**
     * Retourne les profils créés strictement après la date locale indiquée.
     *
     * @param date borne temporelle exclusive
     * @return profils postérieurs à la borne
     */
    public List<Profile> getProfilesCreatedAfter(LocalDateTime date) {
        return profileRepository.findByCreatedAtAfter(date);
    }

    /**
     * Retourne les profils sans pagination pour la consultation administrative.
     *
     * @return liste complète des profils
     */
    public List<Profile> getAllProfiles() {
        return profileRepository.findAll();
    }

    /**
     * Supprime le profil par identifiant. Le contrôleur détache d’abord la référence portée par le
     * compte.
     *
     * @param id identifiant du profil
     */
    public void deleteProfile(Long id) {
        profileRepository.deleteById(id);
    }
}
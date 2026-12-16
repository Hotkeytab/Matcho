package com.example.Matcho.User.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Matcho.User.model.User;

/**
 * Recherche les comptes par identifiants fonctionnels. Les recherches unitaires retournent null en
 * l’absence de résultat.
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    /**
     * Résout le pseudonyme de connexion en compte, ou retourne null.
     *
     * @param username pseudonyme du compte
     * @return compte trouvé ou valeur absente si aucun compte ne correspond
     */
    User findByUsername(String username);
    /**
     * Retourne le compte associé à cette adresse unique ou null.
     *
     * @param email adresse électronique recherchée
     * @return compte trouvé ou valeur absente si aucun compte ne correspond
     */
    User findByEmail(String email);
    /**
     * Retourne le compte associé à ce numéro ou null.
     *
     * @param phoneNumber numéro de téléphone recherché
     * @return compte trouvé ou valeur absente si aucun compte ne correspond
     */
    User findByPhoneNumber(String phoneNumber);
}
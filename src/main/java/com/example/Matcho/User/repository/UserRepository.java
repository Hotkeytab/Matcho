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
    User findByMatchoCode(String matchoCode);

    /** Anciens parcours gestuels réussis sans photo. Ne touche ni aux albums ni aux contacts. */
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true)
    @org.springframework.data.jpa.repository.Query("""
        update User u set u.selfiePassedAt=null, u.photoMatchedAt=null, u.cardPublished=false,
            u.selfieNonce=null, u.selfieMoves=null, u.selfieIssued=null, u.selfieExpiry=null
        where (u.selfiePassedAt is not null or u.photoMatchedAt is not null
            or u.cardPublished=true or u.selfieNonce is not null)
        and not exists (select m.assetKey from MediaAsset m where m.ownerId=u.id
            and m.assetKey=concat('avatar:',cast(u.id as string)))
        """)
    int invalidateMissingPhotos();

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from User u where u.username = ?1")
    java.util.Optional<User> lockForSelfie(String username);
    /**
     * Retourne le compte associé à cette adresse unique ou null.
     *
     * @param email adresse électronique recherchée
     * @return compte trouvé ou valeur absente si aucun compte ne correspond
     */
    User findByEmail(String email);
    /**
     * Retourne le compte dont l'adresse correspond sans tenir compte de la casse, ou null.
     *
     * @param email adresse électronique recherchée
     * @return compte trouvé ou null
     */
    User findFirstByEmailIgnoreCase(String email);
    /**
     * Retourne le compte lié à cet identifiant Google, ou null.
     *
     * @param googleSubject claim « sub » vérifié
     * @return compte trouvé ou null
     */
    User findByGoogleSubject(String googleSubject);
    /**
     * Retourne le compte associé à ce numéro ou null.
     *
     * @param phoneNumber numéro de téléphone recherché
     * @return compte trouvé ou valeur absente si aucun compte ne correspond
     */
    User findByPhoneNumber(String phoneNumber);
}
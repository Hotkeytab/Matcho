package com.example.Matcho.Auth;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.*;
import org.springframework.data.jpa.repository.*;

/** Accès aux sessions persistées. Les mutations s’exécutent dans la transaction du service de sessions. */
interface SessionRepository extends JpaRepository<LoginSession, String> {
    /**
     * Verrouille la session en écriture jusqu’à la fin de la transaction pour sérialiser renouvellement
     * et révocation.
     *
     * @param id identifiant de la session à révoquer
     * @return session verrouillée si elle existe
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from LoginSession s where s.id = ?1")
    Optional<LoginSession> lock(String id);

    /**
     * Liste les sessions du compte dont l’expiration est strictement postérieure à la date fournie.
     *
     * @param name pseudonyme du titulaire
     * @param now instant de référence
     * @return sessions encore valides à cet instant
     */
    List<LoginSession> findByUsernameAndExpiresAtAfter(String name, Instant now);

    /**
     * Supprime toutes les sessions du pseudonyme fourni. Le service avertit les transports après
     * validation.
     *
     * @param username pseudonyme du compte
     */
    @Modifying
    @Query("delete from LoginSession s where s.username = ?1")
    void revokeAll(String username);

    /**
     * Supprime les sessions arrivées à échéance à la date fournie, borne incluse.
     *
     * @param now instant de référence
     */
    @Modifying
    @Query("delete from LoginSession s where s.expiresAt <= ?1")
    void purge(Instant now);
}

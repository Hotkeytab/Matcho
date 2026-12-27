package com.example.Matcho.matching;

import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Accès aux signalements utilisés par la modération et le moteur de rencontres. */
public interface Incidents extends JpaRepository<Incident, Long> {
    /**
     * Renvoie les identifiants à éviter, que le membre soit auteur ou cible du signalement.
     *
     * @param user identifiant du compte en recherche
     * @return ensemble des comptes à exclure de la recherche
     */
    @Query("select case when i.reporter = ?1 then i.subject else i.reporter end " +
           "from Incident i where i.reporter = ?1 or i.subject = ?1")
    Set<Long> excluded(long user);

    /** Un seul signalement encore actif dans un sens ou dans l’autre suffit à masquer la carte. */
    @Query("select case when i.reporter = ?1 then i.subject else i.reporter end " +
           "from Incident i where (i.reporter = ?1 or i.subject = ?1) and i.cardExclusionLiftedAt is null")
    Set<Long> excludedFromCards(long user);
}

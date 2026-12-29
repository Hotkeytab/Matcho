package com.example.Matcho.safety;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Tickets de sécurité, lus par l'administration et par la règle de suspension. */
public interface SafetyTickets extends JpaRepository<SafetyTicket, Long> {

    List<SafetyTicket> findByStatusOrderByCreatedAtDesc(SafetyTicket.Status status, Pageable page);

    List<SafetyTicket> findAllByOrderByCreatedAtDesc(Pageable page);

    List<SafetyTicket> findBySubjectOrderByCreatedAtDesc(long subject);

    /** Ticket encore ouvert pour la même conversation, pour regrouper les indices au lieu de dupliquer. */
    Optional<SafetyTicket> findFirstBySubjectAndPeerAndSourceInAndStatusAndCreatedAtAfterOrderByCreatedAtDesc(
            long subject, Long peer, List<SafetyTicket.Source> sources, SafetyTicket.Status status, Instant after);

    /** Un même membre ne signale qu'une fois une personne mineure tant que le ticket est ouvert. */
    boolean existsBySubjectAndReporterAndStatus(long subject, long reporter, SafetyTicket.Status status);

    /** Tickets qui comptent pour la suspension : ouverts ou confirmés, récents. */
    @Query("select t from SafetyTicket t where t.subject = ?1 and t.createdAt > ?2 and t.status <> com.example.Matcho.safety.SafetyTicket.Status.DISMISSED")
    List<SafetyTicket> counting(long subject, Instant after);

    @Modifying
    @Query("update SafetyTicket t set t.excerpt = null where t.excerpt is not null and t.decidedAt < ?1")
    int purgeExcerpts(Instant decidedBefore);
}

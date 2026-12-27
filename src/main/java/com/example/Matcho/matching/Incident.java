package com.example.Matcho.matching;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Signalement persistant. La direction identifie l’auteur et la cible, tandis que l’exclusion de
 * rencontre est réciproque.
 */
@Entity
@Table(indexes = {@Index(columnList = "reporter"), @Index(columnList = "subject")})
class Incident {
    @Id @GeneratedValue
    private Long id;
    private Long reporter;
    private Long subject;
    private Instant createdAt;
    private String reason;

    // Levée explicite pour les cartes uniquement. Chaque nouveau signalement exclut par défaut.
    @Column(name = "card_exclusion_lifted_at")
    private Instant cardExclusionLiftedAt;

    /**
     * Construit la vue administrative du signalement sans charger les entités des comptes.
     *
     * @return projection administrative du signalement
     */
    ModerationController.Report view() {
        return new ModerationController.Report(id, reporter, subject, reason, createdAt);
    }

    /** Constructeur réservé au chargement par JPA. */
    protected Incident() {}

    Incident(long reporter, long subject, String reason) {
        this.reporter = reporter;
        this.subject = subject;
        this.reason = reason;
        this.createdAt = Instant.now();
    }
}

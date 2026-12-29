package com.example.Matcho.safety;

import jakarta.persistence.*;
import java.time.Instant;

/** Indice faible conservé 7 jours : plusieurs indices faibles du même membre finissent en ticket. */
@Entity
@Table(name = "safety_weak_signal", indexes = @Index(columnList = "subject,createdAt"))
class WeakSignal {
    @Id @GeneratedValue
    private Long id;
    private long subject;
    private Long peer;
    private int score;
    @Column(length = 200)
    private String terms;
    private Instant createdAt;

    protected WeakSignal() {}

    WeakSignal(long subject, Long peer, int score, String terms, Instant now) {
        this.subject = subject;
        this.peer = peer;
        this.score = score;
        this.terms = terms.length() > 200 ? terms.substring(0, 200) : terms;
        this.createdAt = now;
    }

    int score() { return score; }
    String terms() { return terms; }

}

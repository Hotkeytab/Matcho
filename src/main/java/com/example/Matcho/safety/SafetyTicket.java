package com.example.Matcho.safety;

import jakarta.persistence.*;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Ticket de modération destiné au site d'administration. Un ticket « Présumé mineur » regroupe les
 * indices relevés et un extrait texte de la conversation, sans image ni son.
 */
@Entity
@Table(name = "safety_ticket", indexes = {
        @Index(columnList = "subject,createdAt"), @Index(columnList = "status,createdAt")})
public class SafetyTicket {
    public enum Kind { PRESUMED_MINOR }
    public enum Source { MESSAGE, EDIT, BIO, VIDEO_TEXT, REPORT, ACCUMULATED }
    public enum Severity { NORMAL, HIGH }
    public enum Status { OPEN, CONFIRMED, DISMISSED }

    @Id @GeneratedValue
    private Long id;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR) @Column(nullable = false, length = 24)
    private Kind kind;
    @Column(nullable = false, length = 80)
    private String title;
    @Column(nullable = false)
    private Long subject;
    private Long peer;
    private Long reporter;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR) @Column(nullable = false, length = 16)
    private Source source;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR) @Column(nullable = false, length = 8)
    private Severity severity;
    private int score;
    private Integer statedAge;
    @Column(length = 500)
    private String terms;
    /** Extrait JSON : derniers messages des deux membres, médias remplacés par un libellé. */
    @Column(length = 100000)
    private String excerpt;
    @Enumerated(EnumType.STRING) @JdbcTypeCode(SqlTypes.VARCHAR) @Column(nullable = false, length = 12)
    private Status status;
    private boolean autoSuspended;
    @Column(nullable = false)
    private Instant createdAt;
    private Instant updatedAt;
    private Instant decidedAt;
    private Long decidedBy;
    @Column(length = 500)
    private String note;

    protected SafetyTicket() {}

    SafetyTicket(long subject, Long peer, Long reporter, Source source, Instant now) {
        this.kind = Kind.PRESUMED_MINOR;
        this.title = "Présumé mineur";
        this.subject = subject;
        this.peer = peer;
        this.reporter = reporter;
        this.source = source;
        this.severity = Severity.NORMAL;
        this.status = Status.OPEN;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Vue administrative sans l'extrait. */
    public record Summary(long id, Kind kind, String title, long subject, Long peer, Long reporter, Source source,
                          Severity severity, int score, Integer statedAge, String terms, Status status,
                          boolean autoSuspended, Instant createdAt, Instant updatedAt) {}

    /** Vue administrative complète. */
    public record Detail(Summary ticket, String excerpt, Instant decidedAt, Long decidedBy, String note) {}

    Summary summary() {
        return new Summary(id, kind, title, subject, peer, reporter, source, severity, score, statedAge, terms,
                status, autoSuspended, createdAt, updatedAt);
    }

    Detail detail() { return new Detail(summary(), excerpt, decidedAt, decidedBy, note); }

    /** Ajoute de nouveaux indices sans jamais baisser le score ni la priorité. */
    void merge(int score, Integer age, String terms, boolean high, String excerpt, Instant now) {
        this.score = Math.max(this.score, score);
        if (age != null) this.statedAge = age;
        this.terms = joinTerms(this.terms, terms);
        if (high) this.severity = Severity.HIGH;
        if (excerpt != null) this.excerpt = excerpt;
        this.updatedAt = now;
    }

    private static String joinTerms(String a, String b) {
        var set = new java.util.LinkedHashSet<String>();
        for (String s : new String[]{a, b})
            if (s != null) for (String t : s.split(", ")) if (!t.isBlank()) set.add(t);
        String out = String.join(", ", set);
        return out.length() > 500 ? out.substring(0, 500) : out;
    }

    void decide(Status status, long actor, String note, Instant now) {
        this.status = status;
        this.decidedBy = actor;
        this.note = note;
        this.decidedAt = now;
        this.updatedAt = now;
    }

    void markAutoSuspended() { this.autoSuspended = true; }
    void clearExcerpt() { this.excerpt = null; }

    public Long getId() { return id; }
    public long getSubject() { return subject; }
    public Long getPeer() { return peer; }
    public Long getReporter() { return reporter; }
    public Source getSource() { return source; }
    public Severity getSeverity() { return severity; }
    public Status getStatus() { return status; }
    public int getScore() { return score; }
    public Integer getStatedAge() { return statedAge; }
    public String getTerms() { return terms; }
    public String getExcerpt() { return excerpt; }
    public boolean isAutoSuspended() { return autoSuspended; }
    public Instant getCreatedAt() { return createdAt; }
}

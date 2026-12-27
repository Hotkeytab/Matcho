package com.example.Matcho.messages;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Set;

/**
 * Réaction d'un participant à un message privé. Une seule réaction par membre et par message :
 * en choisir une autre la remplace.
 */
@Entity
@Table(name = "message_reactions",
        uniqueConstraints = @UniqueConstraint(columnNames = {"messageId", "member"}),
        indexes = @Index(columnList = "messageId"))
public class MessageReaction {
    /** Codes autorisés (stockés en ASCII, l'emoji est choisi par le client). */
    public static final Set<String> ALLOWED = Set.of("love", "haha", "wow", "sad", "angry", "like");

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long messageId;
    private long member;
    @Column(nullable = false, length = 16)
    private String emoji;
    private Instant reactedAt;

    /** Constructeur réservé au chargement par JPA. */
    protected MessageReaction() {}

    MessageReaction(long messageId, long member, String emoji) {
        this.messageId = messageId;
        this.member = member;
        this.emoji = emoji;
        this.reactedAt = Instant.now();
    }

    /** Vue publique : qui a réagi et avec quel code. */
    public record View(long member, String emoji) {}

    View view() { return new View(member, emoji); }

    void change(String emoji) {
        this.emoji = emoji;
        this.reactedAt = Instant.now();
    }

    public long getMessageId() { return messageId; }
    public long getMember() { return member; }
    public String getEmoji() { return emoji; }
}

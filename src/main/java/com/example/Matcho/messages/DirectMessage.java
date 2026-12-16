package com.example.Matcho.messages;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Message privé conservé hors appel. La date de lecture reste absente tant que le destinataire ne l’a
 * pas marqué comme lu.
 */
@Entity
@Table(name = "direct_messages", indexes = {
    @Index(columnList = "sender,recipient,id"),
    @Index(columnList = "recipient,sender,id")
})
public class DirectMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long sender;
    private long recipient;
    @Column(nullable = false, length = 2000)
    private String body;
    private Instant sentAt;
    private Instant readAt;

    /** Constructeur réservé au chargement par JPA. */
    protected DirectMessage() {}

    DirectMessage(long sender, long recipient, String body) {
        this.sender = sender;
        this.recipient = recipient;
        this.body = body;
        sentAt = Instant.now();
    }

    /** @return identifiant technique attribué lors de la persistance */
    public Long getId() { return id; }
    /** @return identifiant du compte émetteur */
    public long getSender() { return sender; }
    /** @return identifiant du compte destinataire */
    public long getRecipient() { return recipient; }
    /** @return texte privé stocké sans les espaces de bord */
    public String getBody() { return body; }
    /** @return instant d’envoi enregistré par le serveur */
    public Instant getSentAt() { return sentAt; }
    /** @return instant de lecture, absent tant que le message reste non lu */
    public Instant getReadAt() { return readAt; }
}

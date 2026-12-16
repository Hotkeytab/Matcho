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
    private String kind;
    @Column(unique=true)
    private String giftReference;
    @Column(length=8000)
    private String translatedBody;
    private String targetLanguage;

    /** Projection de lecture qui réserve la traduction au destinataire. */
    public record View(Long id,long sender,long recipient,String body,Instant sentAt,Instant readAt,
                       String kind,String translation,String language) {}

    View view(long member) {
        return new View(id,sender,recipient,body,sentAt,readAt,getKind(),
                member==recipient?translatedBody:null,member==recipient?targetLanguage:null);
    }

    /**
     * Type de rendu, avec reprise des anciens messages texte.
     *
     * @return type du contenu ou TEXT pour un ancien message
     */
    public String getKind() { return kind==null ? "TEXT" : kind; }

    /** Constructeur réservé au chargement par JPA. */
    protected DirectMessage() {}

    DirectMessage(long sender, long recipient, String kind, String body, String reference) {
        this.kind=kind;
        this.giftReference=reference;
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

package com.example.Matcho.messages;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Message privé conservé hors appel. La date de lecture reste absente tant que le destinataire ne l’a
 * pas marqué comme lu.
 */
@Entity
@org.hibernate.annotations.DynamicUpdate
@org.hibernate.annotations.SQLRestriction("(expires_at is null or expires_at > current_timestamp)")
@Table(name = "direct_messages", indexes = {
    @Index(columnList = "expires_at"),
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
    private Instant expiresAt;
    private Integer moment;
    public Integer getMoment() { return withdrawn() ? null : moment; }
    void mark(int bits) { moment=bits==0 ? null : bits; }
    private Long replyTo;
    public Instant getExpiresAt() { return expiresAt; }
    public Long getReplyTo() { return replyTo; }
    void replyTo(Long id) { replyTo=id; }
    private Instant readAt;
    private String kind;
    @Column(unique=true)
    private String giftReference;
    @Column(length=8000)
    private String translatedBody;
    private String targetLanguage;
    private Instant editedAt;
    private Instant senderHiddenAt;
    private Instant recipientHiddenAt;
    private Instant withdrawnAt;
    /** Photo à vue unique : instant de la première ouverture par le destinataire. */
    private Instant openedAt;

    /** Durée de vie d'une photo à vue unique jamais ouverte. */
    public static final java.time.Duration ONCE_LIFETIME = java.time.Duration.ofDays(7);
    /** Reprise tolérée après l'ouverture (coupure réseau pendant le téléchargement). */
    public static final java.time.Duration ONCE_RETRY = java.time.Duration.ofSeconds(60);

    public boolean once() { return "ONCE".equals(kind); }
    public boolean visibleFor(long member) { return visibleTo(member); }
    public Instant getOpenedAt() { return openedAt; }

    /** Première ouverture : vaut aussi lecture. */
    public void open(Instant now) {
        if (openedAt == null) openedAt = now;
        if (readAt == null) readAt = now;
    }

    /** Le contenu a été effacé du serveur ; le message garde seulement son état. */
    public void purge() { body = ""; }

    /** READY, OPENED ou EXPIRED pour une photo à vue unique, null sinon. */
    String onceState(Instant now) {
        if (!once()) return null;
        if (openedAt != null) return "OPENED";
        if (body.isEmpty() || (sentAt != null && now.isAfter(sentAt.plus(ONCE_LIFETIME)))) return "EXPIRED";
        return "READY";
    }

    boolean visibleTo(long member) {
        return withdrawnAt == null && ((sender == member && senderHiddenAt == null)
                || (recipient == member && recipientHiddenAt == null));
    }

    boolean withdrawn() { return withdrawnAt != null; }
    public Instant getWithdrawnAt() { return withdrawnAt; }

    void hide(long member, Instant now) {
        if (member == sender && senderHiddenAt == null) senderHiddenAt = now;
        if (member == recipient && recipientHiddenAt == null) recipientHiddenAt = now;
    }

    void edit(String text, Instant now) {
        body = text;
        editedAt = now;
        translatedBody = null;
        targetLanguage = null;
    }

    void withdraw(Instant now) {
        withdrawnAt = now;
        kind = "WITHDRAWN";
        editedAt = now;
        body = "";
        translatedBody = null;
        targetLanguage = null;
    }

    public Instant getEditedAt() { return editedAt; }

    /** Projection de lecture qui réserve la traduction au destinataire. */
    public record View(Long id,long sender,long recipient,String body,Instant sentAt,Instant readAt,
                       String kind,String translation,String language,String clientId,Instant editedAt,
                       java.util.List<MessageReaction.View> reactions, boolean canReact, String once, Long replyTo, Instant expiresAt, Integer moment) {}

    View view(long member) { return view(member, java.util.List.of(), false); }

    /** Vue avec les réactions des deux participants (chargées par lot par l'appelant). */
    View view(long member, java.util.List<MessageReaction.View> reactions, boolean canReact) {
        if (withdrawn()) return new View(id, sender, recipient, "", sentAt, readAt,
                "WITHDRAWN", null, null, null, editedAt, java.util.List.of(), false, null, null, expiresAt, null);
        // Le lien d'une photo à vue unique n'est jamais exposé : elle ne s'obtient que par /open.
        return new View(id,sender,recipient,once() ? "" : body,sentAt,readAt,getKind(),
                member==recipient?translatedBody:null,member==recipient?targetLanguage:null,
                member==sender && giftReference!=null ? giftReference.substring(giftReference.lastIndexOf(':')+1) : null,
                editedAt,reactions,canReact,onceState(Instant.now()),replyTo,expiresAt,moment);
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
        if (java.util.Set.of("TEXT","PHOTO","GIF","VOICE","ONCE").contains(getKind()))
            expiresAt=sentAt.plusSeconds(86400);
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

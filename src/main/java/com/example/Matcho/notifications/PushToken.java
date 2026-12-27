package com.example.Matcho.notifications;

import jakarta.persistence.*;
import java.time.Instant;

/** Jeton FCM d'un appareil. Un jeton appartient à un seul compte : une nouvelle connexion le réattribue. */
@Entity
@Table(name="push_tokens", indexes=@Index(name="push_tokens_member", columnList="memberId,updatedAt"))
public class PushToken {
    @Id @Column(length=512) String token;
    long memberId;
    Instant updatedAt;

    protected PushToken() {}

    PushToken(String token, long memberId) {
        this.token = token;
        this.memberId = memberId;
        updatedAt = Instant.now();
    }
}

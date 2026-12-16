package com.example.Matcho.notifications;

import jakarta.persistence.*;
import java.time.Instant;

/** Alerte persistée sans contenu de conversation. L’application recharge la ressource avec son JWT. */
@Entity
@Table(name="member_notices",indexes=@Index(columnList="recipient,id"))
class Notice {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    Long id;
    long recipient;
    String kind;
    String resourceId;
    Instant createdAt;
    Instant readAt;

    protected Notice() {}
    Notice(long recipient,String kind,String resourceId) {
        this.recipient=recipient;
        this.kind=kind;
        this.resourceId=resourceId;
        createdAt=Instant.now();
    }

    NotificationController.Item view() {
        return new NotificationController.Item(id,kind,resourceId,createdAt,readAt);
    }
}

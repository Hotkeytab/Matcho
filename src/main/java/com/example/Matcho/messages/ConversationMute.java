package com.example.Matcho.messages;

import jakarta.persistence.*;

@Entity
@Table(name = "conversation_mutes", uniqueConstraints = @UniqueConstraint(columnNames = {"ownerId", "peer"}))
public class ConversationMute {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long ownerId;
    private long peer;

    protected ConversationMute() {}

    ConversationMute(long ownerId, long peer) {
        this.ownerId = ownerId;
        this.peer = peer;
    }
}

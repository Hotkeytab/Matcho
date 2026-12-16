package com.example.Matcho.Auth;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/**
 * Session persistée par appareil. La génération identifie le JWT courant et les deux empreintes
 * permettent de vérifier le renouvellement et les droits du compte.
 */
@Entity
@Table(name = "login_sessions", indexes = @Index(columnList = "username"))
class LoginSession {
    @Id String id = UUID.randomUUID().toString();
    String username;
    String credentialHash;
    String refreshHash;
    String generation;
    Instant expiresAt;
    String device;
    Instant createdAt;
}

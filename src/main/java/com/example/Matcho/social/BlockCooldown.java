package com.example.Matcho.social;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Seul le titulaire qui a débloqué ce profil doit attendre avant de le bloquer à nouveau. */
@Entity
@Table(name = "block_cooldowns")
class BlockCooldown {
    @Id String pairKey;
    Instant availableAt;

    protected BlockCooldown() {}

    BlockCooldown(String key, Instant now) {
        pairKey = key;
        availableAt = now.plusSeconds(86400);
    }
}

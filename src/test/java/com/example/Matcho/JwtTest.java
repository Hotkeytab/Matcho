package com.example.Matcho;

import com.example.Matcho.Utils.JwtUtil;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Vérifie les contraintes cryptographiques et le ciblage des connexions à fermer lors d’une révocation. */
class JwtTest {
    @Test void rejectsWeakKeysAndInvalidLifetime() {
        assertThrows(io.jsonwebtoken.security.WeakKeyException.class, () -> new JwtUtil("short", 900));
        assertThrows(IllegalArgumentException.class, () -> new JwtUtil("a".repeat(32), 0));
    }

    @Test void signatureAndLifetime() {
        var jwt = new JwtUtil("a".repeat(32), 900);
        String token = jwt.issue("alice", "device", "generation");
        var claims = jwt.claims(token);
        assertEquals(900000, claims.getExpiration().getTime() - claims.getIssuedAt().getTime());
        assertEquals("device", claims.get("sid"));
        assertThrows(JwtException.class, () -> new JwtUtil("b".repeat(32), 900).claims(token));
    }

    @Test void revocationTargetsOnlyTheRequestedDevice() {
        var registry = new com.example.Matcho.Auth.LiveConnections();
        var jwt = new JwtUtil("k".repeat(32), 900);
        var closed = new java.util.ArrayList<String>();
        for (String id : java.util.List.of("a", "b")) {
            registry.add(id, jwt.claims(jwt.issue("alice", id, "generation")), () -> closed.add(id));
        }
        registry.revoke(new com.example.Matcho.Auth.LiveConnections.Revoked("alice", "a", "generation"));
        assertEquals(java.util.List.of("a"), closed);
        registry.revoke(new com.example.Matcho.Auth.LiveConnections.Revoked("alice", null, null));
        assertEquals(java.util.List.of("a", "b"), closed);
    }
}

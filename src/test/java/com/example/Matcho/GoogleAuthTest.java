package com.example.Matcho;

import com.example.Matcho.Auth.GoogleIdTokens;
import com.example.Matcho.User.model.Role;
import com.example.Matcho.User.model.User;
import com.example.Matcho.User.repository.RoleRepository;
import com.example.Matcho.User.repository.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Connexion Google avec des jetons signés par une clé de test (aucun appel à Google). */
@SpringBootTest(properties = {"matcho.mail.from=test@example.org", "matcho.google.client-id=web-client.test",
        "matcho.limits=100,100,100,100,100,100,100,100,1000,1000"})
@AutoConfigureMockMvc
class GoogleAuthTest {
    @MockBean org.springframework.mail.javamail.JavaMailSender mail;
    @MockBean GoogleIdTokens.KeySource keys;
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    private static final KeyPair GOOGLE = pair(), OTHER = pair();

    private static KeyPair pair() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    @BeforeEach
    void googleKeys() {
        when(keys.key(anyString())).thenAnswer(call -> "k1".equals(call.getArgument(0)) ? GOOGLE.getPublic() : null);
    }

    private static String token(String sub, String email, Map<String, Object> overrides, KeyPair key) {
        var claims = new java.util.HashMap<String, Object>(Map.of("iss", "https://accounts.google.com", "aud", "web-client.test",
                "sub", sub, "email", email, "email_verified", true, "given_name", "Lina", "family_name", "Ben Ali"));
        long now = System.currentTimeMillis() / 1000;
        claims.put("iat", now);
        claims.put("exp", now + 3600);
        claims.putAll(overrides);
        return Jwts.builder().setHeaderParam("kid", "k1").setClaims(claims)
                .signWith(key.getPrivate(), SignatureAlgorithm.RS256).compact();
    }

    private ResultActions google(String token, String profile) throws Exception {
        String body = "{\"idToken\":\"" + token + "\"" + (profile == null ? "" : ",\"profile\":" + profile) + "}";
        return mvc.perform(post("/api/auth/google").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String profile(String username) {
        return "{\"username\":\"" + username + "\",\"gender\":\"female\",\"dateOfBirth\":\"1998-04-02\",\"country\":\"TN\","
                + "\"firstName\":\"Lina\",\"lastName\":\"Ben Ali\"}";
    }

    private Role role(String name) {
        var role = roles.findByName(name);
        if (role != null) return role;
        role = new Role();
        role.setName(name);
        role.setUpdatedAt(LocalDateTime.now());
        return roles.save(role);
    }

    private User account(String email, String roleName) {
        var u = new User();
        u.setUsername("pw" + UUID.randomUUID().toString().substring(0, 8));
        u.setEmail(email);
        u.setPassword("hash");
        u.setRole(role(roleName));
        u.setStatus("active");
        u.setFirstName("Test");
        u.setLastName("User");
        u.setGender("other");
        u.setUpdatedAt(LocalDateTime.now());
        return users.save(u);
    }

    @Test
    void newMemberCompletesProfileThenSignsInAgain() throws Exception {
        role("USER");
        String sub = "g" + UUID.randomUUID().toString().substring(0, 12);
        String email = sub + "@gmail.com";
        String name = "lina" + sub.substring(1, 7);
        google(token(sub, email, Map.of(), GOOGLE), null).andExpect(status().isAccepted())
                .andExpect(jsonPath("$.email").value(email)).andExpect(jsonPath("$.firstName").value("Lina"));
        assertNull(users.findByGoogleSubject(sub), "rien n'est créé sans profil");

        google(token(sub, email, Map.of(), GOOGLE), "{\"username\":\"x\"}").andExpect(status().isBadRequest());
        google(token(sub, email, Map.of(), GOOGLE), profile(name)).andExpect(status().isOk())
                .andExpect(jsonPath("$.jwt").isNotEmpty()).andExpect(jsonPath("$.refreshToken").isNotEmpty());
        var created = users.findByGoogleSubject(sub);
        assertEquals(name, created.getUsername());
        assertTrue(created.isEmailVerified());
        assertNull(created.getPhoneNumber());
        assertEquals(java.time.LocalDate.of(1998, 4, 2), created.getDateOfBirth());

        // Deuxième connexion : le profil est ignoré, même compte.
        google(token(sub, email, Map.of(), GOOGLE), null).andExpect(status().isOk()).andExpect(jsonPath("$.jwt").isNotEmpty());
        // Pseudo déjà pris par un autre compte Google.
        String other = "g" + UUID.randomUUID().toString().substring(0, 12);
        google(token(other, other + "@gmail.com", Map.of(), GOOGLE), profile(name)).andExpect(status().isConflict());
        assertNull(users.findByGoogleSubject(other));
    }

    @Test
    void sameEmailLinksExistingPasswordAccount() throws Exception {
        String email = "Mixte" + UUID.randomUUID().toString().substring(0, 6) + "@Example.org";
        var existing = account(email, "USER");
        String sub = "g" + UUID.randomUUID().toString().substring(0, 12);
        google(token(sub, email.toLowerCase(), Map.of(), GOOGLE), null).andExpect(status().isOk());
        var linked = users.findById(existing.getId()).orElseThrow();
        assertEquals(sub, linked.getGoogleSubject());
        assertTrue(linked.isEmailVerified());
        assertEquals("hash", linked.getPassword(), "le mot de passe reste valable");

        // Un autre compte Google avec la même adresse ne prend pas le compte.
        google(token("g-autre-" + sub, email, Map.of(), GOOGLE), null).andExpect(status().isConflict());
    }

    @Test
    void forgedExpiredOrForeignTokensAreRefused() throws Exception {
        String sub = "g" + UUID.randomUUID().toString().substring(0, 12);
        String email = sub + "@gmail.com";
        google(token(sub, email, Map.of(), OTHER), null).andExpect(status().isUnauthorized());
        google(token(sub, email, Map.of("aud", "autre-appli"), GOOGLE), null).andExpect(status().isUnauthorized());
        google(token(sub, email, Map.of("iss", "https://evil.example"), GOOGLE), null).andExpect(status().isUnauthorized());
        google(token(sub, email, Map.of("email_verified", false), GOOGLE), null).andExpect(status().isUnauthorized());
        google(token(sub, email, Map.of("exp", (System.currentTimeMillis() / 1000) - 600), GOOGLE), null).andExpect(status().isUnauthorized());
        google("pas-un-jeton", null).andExpect(status().isUnauthorized());
        assertNull(users.findByGoogleSubject(sub));
    }

    @Test
    void adminsAndSuspendedAccountsKeepPasswordLogin() throws Exception {
        String email = "admin" + UUID.randomUUID().toString().substring(0, 6) + "@example.org";
        var admin = account(email, "ADMIN");
        google(token("g-admin-" + admin.getId(), email, Map.of(), GOOGLE), null).andExpect(status().isForbidden());
        assertNull(users.findById(admin.getId()).orElseThrow().getGoogleSubject(), "liaison annulée");

        String suspendedEmail = "pause" + UUID.randomUUID().toString().substring(0, 6) + "@example.org";
        var suspended = account(suspendedEmail, "USER");
        suspended.setStatus("banned");
        users.save(suspended);
        google(token("g-pause-" + suspended.getId(), suspendedEmail, Map.of(), GOOGLE), null).andExpect(status().isForbidden());
    }
}

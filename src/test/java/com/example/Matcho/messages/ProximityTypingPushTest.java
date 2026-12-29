package com.example.Matcho.messages;

import com.example.Matcho.User.model.Role;
import com.example.Matcho.User.model.User;
import com.example.Matcho.User.repository.RoleRepository;
import com.example.Matcho.User.repository.UserRepository;
import com.example.Matcho.notifications.PushSender;
import com.example.Matcho.notifications.PushTokens;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Distance dans Matching, indicateur de frappe et réveil FCM (transport simulé, aucun appel à Google). */
@SpringBootTest(properties = "matcho.mail.from=test@example.org")
@AutoConfigureMockMvc
class ProximityTypingPushTest {
    @MockBean org.springframework.mail.javamail.JavaMailSender mail;
    @MockBean LocalTranslator translator;
    @MockBean PushSender.Transport fcm;
    @SpyBean InboxEvents inbox;
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired PushTokens tokens;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    private long account() {
        var role = roles.findByName("USER");
        if (role == null) {
            role = new Role();
            role.setName("USER");
            role.setUpdatedAt(LocalDateTime.now());
            role = roles.save(role);
        }
        var u = new User();
        String name = UUID.randomUUID().toString();
        u.setUsername(name);
        u.setEmail(name + "@example.org");
        u.setPassword("hash");
        u.setRole(role);
        u.setStatus("active");
        u.setDateOfBirth(java.time.LocalDate.of(1995, 2, 3));
        u.completeSelfie();
        u.setFirstName("Test");
        u.setLastName("User");
        u.setGender("other");
        u.setUpdatedAt(LocalDateTime.now());
        return users.save(u).getId();
    }

    private String name(long id) { return users.findById(id).orElseThrow().getUsername(); }

    private void publish(long id) throws Exception {
        var member = users.findById(id).orElseThrow();
        member.confirmEmail();
        member.setDateOfBirth(java.time.LocalDate.of(1995, 1, 1));
        users.save(member);
        var data = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16, 16, 1), "png", data);
        var image = new org.springframework.mock.web.MockMultipartFile("file", "image.png", "image/png", data.toByteArray());
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT, "/api/cards/photos/" + UUID.randomUUID())
            .file(image).with(user(name(id)))).andExpect(status().isOk());
        mvc.perform(put("/api/cards/visibility?enabled=true").with(user(name(id)))).andExpect(status().isOk());
    }

    private void at(long id, double lat, double lon) throws Exception {
        mvc.perform(put("/api/cards/place?lat=" + lat + "&lon=" + lon).with(user(name(id))))
            .andExpect(status().isOk()).andExpect(jsonPath("$.located").value(true));
    }

    private String card(long id) { return "$.items[?(@.id == " + id + ")]"; }

    @Test void radiusFiltersDiscoveryAndDistanceIsRounded() throws Exception {
        long me = account(), near = account(), far = account(), unknown = account();
        for (long id : new long[]{me, near, far, unknown}) publish(id);
        var mine = user(name(me));
        // Sans position : le filtre par pays seul, aucune distance publiée.
        mvc.perform(get("/api/cards/place").with(mine)).andExpect(jsonPath("$.located").value(false))
            .andExpect(jsonPath("$.radius").value(50));
        String before = mvc.perform(get("/api/cards?after=" + (me - 1)).with(mine)).andExpect(jsonPath(card(far)).isNotEmpty())
            .andReturn().getResponse().getContentAsString();
        for (var item : new com.fasterxml.jackson.databind.ObjectMapper().readTree(before).path("items"))
            assertTrue(item.path("distance").isNull() || item.path("distance").isMissingNode());
        at(me, 48.856613, 2.352222);      // Paris
        at(near, 48.80, 2.13);            // Versailles, environ 17 km
        at(far, 45.764043, 4.835659);     // Lyon, environ 390 km
        // Valeurs exactes jamais conservées : arrondi à 0,01°.
        assertEquals(48.86, jdbc.queryForObject("select lat from member_places where member_id=?", Double.class, me));
        mvc.perform(get("/api/cards?after=" + (me - 1)).with(mine))
            .andExpect(jsonPath(card(near)).isNotEmpty())
            .andExpect(jsonPath(card(near) + ".distance").value(17))
            .andExpect(jsonPath(card(far)).isEmpty())
            .andExpect(jsonPath(card(unknown)).isEmpty());
        mvc.perform(put("/api/cards/radius?km=200").with(mine)).andExpect(jsonPath("$.radius").value(200));
        mvc.perform(get("/api/cards?after=" + (me - 1)).with(mine)).andExpect(jsonPath(card(far)).isEmpty());
        mvc.perform(put("/api/cards/radius?km=3").with(mine)).andExpect(status().isBadRequest());
        mvc.perform(put("/api/cards/place?lat=91&lon=0").with(mine)).andExpect(status().isBadRequest());
        // Permission retirée : retour au pays, rayon conservé.
        mvc.perform(delete("/api/cards/place").with(mine)).andExpect(jsonPath("$.located").value(false))
            .andExpect(jsonPath("$.radius").value(200));
        mvc.perform(get("/api/cards?after=" + (me - 1)).with(mine)).andExpect(jsonPath(card(far)).isNotEmpty())
            .andExpect(jsonPath(card(unknown)).isNotEmpty());
    }

    @Test void typingFollowsPresenceAndFriendship() throws Exception {
        long a = account(), b = account(), stranger = account();
        jdbc.update("insert into friendships(user_id,friend_id) values (?,?)", a, b);
        jdbc.update("insert into friendships(user_id,friend_id) values (?,?)", b, a);
        mvc.perform(post("/api/messages/" + b + "/typing").with(user(name(a)))).andExpect(status().isNoContent());
        verify(inbox, times(1)).alert(eq(b), eq("typing"), eq(Long.toString(a)));
        // Trop rapproché : ignoré.
        mvc.perform(post("/api/messages/" + b + "/typing").with(user(name(a)))).andExpect(status().isNoContent());
        verify(inbox, times(1)).alert(eq(b), eq("typing"), anyString());
        mvc.perform(post("/api/messages/" + b + "/typing").with(user(name(stranger)))).andExpect(status().isForbidden());
        // Présence masquée : la frappe l'est aussi.
        mvc.perform(put("/api/preferences").with(user(name(b))).contentType("application/json")
            .content("{\"translation\":false,\"notifications\":true,\"showPresence\":false}")).andExpect(status().isOk());
        mvc.perform(post("/api/messages/" + a + "/typing").with(user(name(b)))).andExpect(status().isNoContent());
        verify(inbox, never()).alert(eq(a), eq("typing"), anyString());
        // La frappe ne réveille jamais l'appareil.
        verify(fcm, never()).send(anyString(), eq("typing"), anyInt());
    }

    @Test void pushWakesDevicesWithoutContentAndForgetsDeadTokens() throws Exception {
        long a = account(), b = account();
        jdbc.update("insert into friendships(user_id,friend_id) values (?,?)", a, b);
        jdbc.update("insert into friendships(user_id,friend_id) values (?,?)", b, a);
        String live = "tok-live-" + b, dead = "tok-dead-" + b;
        for (String t : new String[]{live, dead})
            mvc.perform(put("/api/push/token").with(user(name(b))).contentType("application/json")
                .content("{\"token\":\"" + t + "\"}")).andExpect(status().isNoContent());
        mvc.perform(put("/api/push/token").with(user(name(b))).contentType("application/json")
            .content("{\"token\":\"bad token!\"}")).andExpect(status().isBadRequest());
        when(fcm.send(eq(live), anyString(), anyInt())).thenReturn(new PushSender.Transport.Reply(200, "{}"));
        when(fcm.send(eq(dead), anyString(), anyInt())).thenReturn(new PushSender.Transport.Reply(404, "{\"error\":{\"status\":\"NOT_FOUND\"}}"));
        mvc.perform(post("/api/messages/" + b).with(user(name(a))).contentType("application/json")
            .content("{\"body\":\"Coucou secret\"}")).andExpect(status().isCreated());
        // Seul le type part chez Google : ni texte, ni nom, ni identifiant.
        verify(fcm, timeout(3000)).send(eq(live), eq("message"), eq(86400));
        verify(fcm, timeout(3000)).send(eq(dead), eq("message"), anyInt());
        long deadline = System.currentTimeMillis() + 3000;
        while (tokens.existsById(dead) && System.currentTimeMillis() < deadline) Thread.sleep(20);
        assertFalse(tokens.existsById(dead));
        assertTrue(tokens.existsById(live));
        // Alertes coupées par le membre : aucun réveil.
        clearInvocations(fcm);
        mvc.perform(put("/api/preferences").with(user(name(b))).contentType("application/json")
            .content("{\"translation\":false,\"notifications\":false,\"showPresence\":true}")).andExpect(status().isOk());
        mvc.perform(post("/api/messages/" + b).with(user(name(a))).contentType("application/json")
            .content("{\"body\":\"Encore\"}")).andExpect(status().isCreated());
        Thread.sleep(500);
        verify(fcm, never()).send(anyString(), anyString(), anyInt());
        // Déconnexion de l'appareil : jeton oublié, seulement par son titulaire.
        mvc.perform(delete("/api/push/token").with(user(name(a))).contentType("application/json")
            .content("{\"token\":\"" + live + "\"}")).andExpect(status().isNoContent());
        assertTrue(tokens.existsById(live));
        mvc.perform(delete("/api/push/token").with(user(name(b))).contentType("application/json")
            .content("{\"token\":\"" + live + "\"}")).andExpect(status().isNoContent());
        assertFalse(tokens.existsById(live));
    }
}

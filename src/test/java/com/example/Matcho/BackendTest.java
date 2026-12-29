package com.example.Matcho;

import com.example.Matcho.User.model.*;
import com.example.Matcho.User.repository.*;
import com.example.Matcho.matching.MatchingService;
import com.example.Matcho.wallet.WalletService;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Tests Spring sur H2 et transport de courriel simulé. Les contrôles HTTP complètent les tests directs
 * des services.
 */
@SpringBootTest(properties = "matcho.mail.from=test@example.org")
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
class BackendTest {
    @org.springframework.boot.test.mock.mockito.MockBean org.springframework.mail.javamail.JavaMailSender mail;
    @org.springframework.boot.test.mock.mockito.MockBean com.example.Matcho.messages.LocalTranslator translator;
    @Autowired MatchingService matches;
    @Autowired WalletService wallet;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;

    /**
     * Crée un compte actif distinct et initialise le rôle USER si nécessaire pour isoler les relations
     * entre scénarios.
     */
    private long account() {
        var role = roles.findByName("USER");
        if (role == null) {
            role = new Role();
            role.setName("USER");
            role.setUpdatedAt(LocalDateTime.now());
            role = roles.save(role);
        }
        var user = new User();
        String name = UUID.randomUUID().toString();
        user.setUsername(name);
        user.setEmail(name + "@example.org");
        user.setPassword("hash");
        user.setRole(role);
        user.setStatus("active");
        user.setDateOfBirth(java.time.LocalDate.of(1996, 5, 14));
        user.completeSelfie();
        user.setFirstName("Test");
        user.setLastName("User");
        user.setGender("other");
        user.setUpdatedAt(LocalDateTime.now());
        return users.save(user).getId();
    }

    @Test
    void privateSignalsAndRoomClosure() {
        // Comptes dédiés : des identifiants fixes dépendraient des blocages créés par d’autres tests.
        long a = account(), b = account(), c = account();
        assertTrue(matches.join(a).isEmpty());
        assertTrue(matches.join(a).isEmpty());
        var call = matches.join(b).orElseThrow();
        assertEquals(a, call.peer());
        assertEquals(call.room(), matches.join(a).orElseThrow().room());
        var signal = new MatchingService.Signal(MatchingService.Kind.OFFER, "sdp");
        matches.send(b, call.room(), signal);
        assertThrows(ResponseStatusException.class, () -> matches.receive(c, call.room()));
        assertEquals(signal, matches.receive(a, call.room()).get(0));
        var capture = new MatchingService.Signal(MatchingService.Kind.CAPTURE, "1");
        assertThrows(ResponseStatusException.class, () -> matches.send(c, call.room(), capture));
        assertThrows(ResponseStatusException.class, () -> matches.send(a, call.room(),
                new MatchingService.Signal(MatchingService.Kind.CAPTURE, "image")));
        matches.send(b, call.room(), capture);
        assertEquals(capture, matches.receive(a, call.room()).get(0));
        assertTrue(matches.receive(a, call.room()).isEmpty());
        matches.leave(a);
        assertThrows(ResponseStatusException.class, () -> matches.send(b, call.room(), signal));
        matches.leave(b);
    }

    @Test
    void reportingEndsCallAndExcludesBothDirections() {
        long first = account(), second = account();
        matches.join(first);
        var room = matches.join(second).orElseThrow().room();
        matches.report(first, room, "spam");
        assertTrue(matches.join(second).isEmpty());
        assertTrue(matches.join(first).isEmpty());
        matches.leave(first);
        matches.leave(second);
    }

    @Test
    void receiptAndGiftAreIdempotent() {
        long a = account(), b = account();
        UUID key = UUID.randomUUID();
        for (int i = 0; i < 2; i++) {
            wallet.creditVerifiedPurchase(a, "receipt", "pack", 100);
            wallet.gift(a, b, key, 40);
        }
        assertThrows(ResponseStatusException.class, () -> wallet.creditVerifiedPurchase(b, "receipt", "pack", 100));
        assertThrows(ResponseStatusException.class, () -> wallet.gift(a, b, key, 10));
        assertThrows(ResponseStatusException.class, () -> wallet.gift(a, a, key, 1));
        assertThrows(ResponseStatusException.class, () -> wallet.gift(a, b, key, -1));
        assertEquals(60, wallet.statement(a).balance());
        assertEquals(2, wallet.statement(a).history().size());
        assertEquals(40, wallet.statement(b).balance());
    }

    @Test
    void concurrentSpendingCannotOverdraw() throws Exception {
        long a = account(), b = account(), c = account();
        wallet.creditVerifiedPurchase(a, "concurrent", "pack", 100);
        var pool = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        try {
            var first = pool.submit(() -> tryGift(start, a, b));
            var second = pool.submit(() -> tryGift(start, a, c));
            assertNotEquals(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertEquals(20, wallet.statement(a).balance());
            assertEquals(80, wallet.statement(b).balance() + wallet.statement(c).balance());
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * Attend les deux transferts avant de les lancer. Seul un conflit de solde est accepté comme échec
     * métier.
     */
    private boolean tryGift(CyclicBarrier start, long a, long b) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        try {
            wallet.gift(a, b, UUID.randomUUID(), 80);
            return true;
        } catch (ResponseStatusException e) {
            assertEquals(409, e.getStatusCode().value());
            return false;
        }
    }

    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired com.fasterxml.jackson.databind.ObjectMapper mapper;
    @Autowired com.example.Matcho.Auth.Sessions sessions;

    private String name(long id) {
        return users.findById(id).orElseThrow().getUsername();
    }

    private void add(long from, long to) {
        jdbc.update("insert into friendships(user_id,friend_id) values (?,?)", from, to);
    }

    private org.springframework.test.web.servlet.ResultActions send(long from, long to, String body) throws Exception {
        return mvc.perform(post("/api/messages/{peer}", to).with(user(name(from)))
                .contentType("application/json").content(mapper.writeValueAsString(java.util.Map.of("body", body))));
    }

    @Test
    void retryAndNotificationAreScopedToTheParticipants() throws Exception {
        long a = account(), b = account(), outsider = account();
        add(a,b);
        add(b,a);
        String key = java.util.UUID.randomUUID().toString();
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/messages/" + b).with(user(name(a))).header("Idempotency-Key", key)
                    .contentType("application/json").content("{\"body\":\"Bonjour\"}"))
                    .andExpect(status().isCreated());
        }
        var result = mvc.perform(get("/api/messages/" + b).with(user(name(a))))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].clientId").value(key)).andReturn();
        long id = mapper.readTree(result.getResponse().getContentAsString()).get(0).get("id").asLong();
        String path = "/api/messages/incoming/" + id;
        mvc.perform(get(path).with(user(name(b)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.sender").value((int)a)).andExpect(jsonPath("$.clientId").doesNotExist());
        mvc.perform(get(path).with(user(name(outsider)))).andExpect(status().isNotFound());
        mvc.perform(get(path).with(user(name(a)))).andExpect(status().isNotFound());
        mvc.perform(post("/api/messages/" + b).with(user(name(a))).header("Idempotency-Key",key)
                .contentType("application/json").content("{\"body\":\"Différent\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void petSignalsReachOnlyTheOtherStreamAfterCommit() throws Exception {
        long a=account(), b=account();
        add(a,b); add(b,a);
        for (long id : new long[]{a,b}) {
            mvc.perform(post("/api/astral").with(user(name(id))).contentType("application/json")
                .content("{\"op\":\"visit\"}")).andExpect(status().isOk());
        }
        var first=petStream(a);
        var second=petStream(b);
        try {
            mvc.perform(post("/api/astral/gestures/"+b+"/rose").with(user(name(a))))
                .andExpect(status().isNoContent());
            mvc.perform(post("/api/astral/gestures/"+a+"/hug").with(user(name(b))))
                .andExpect(status().isNoContent());
            String left=first.getResponse().getContentAsString();
            String right=second.getResponse().getContentAsString();
            assertTrue(left.contains("event:pet-hug") && left.contains("data:"+b));
            assertTrue(right.contains("event:pet-rose") && right.contains("data:"+a));
            assertFalse(left.contains("pet-rose") || right.contains("pet-hug"));
            jdbc.update("update astral_accounts set last_gesture=null where owner=?",a);
            mvc.perform(post("/api/astral/gestures/"+b+"/play-rope-42").with(user(name(a))))
                .andExpect(status().isNoContent());
            assertTrue(second.getResponse().getContentAsString().contains("event:pet-play-rope-42"));
            assertFalse(first.getResponse().getContentAsString().contains("play-rope"));
            mvc.perform(post("/api/astral/gestures/"+b+"/tickle").with(user(name(a))))
                .andExpect(status().isTooManyRequests());
            assertFalse(second.getResponse().getContentAsString().contains("pet-tickle"));
        } finally {
            first.getRequest().getAsyncContext().complete();
            second.getRequest().getAsyncContext().complete();
        }
    }

    @Test
    void rpsMovesStaySecretUntilBothPlayed() throws Exception {
        long a=account(), b=account();
        add(a,b); add(b,a);
        for (long id : new long[]{a,b}) {
            mvc.perform(post("/api/astral").with(user(name(id))).contentType("application/json")
                .content("{\"op\":\"visit\"}")).andExpect(status().isOk());
        }
        var first=petStream(a);
        var second=petStream(b);
        try {
            mvc.perform(post("/api/astral/gestures/"+b+"/move-rps-2").with(user(name(a))))
                .andExpect(status().isNoContent());
            String invite=second.getResponse().getContentAsString();
            assertTrue(invite.contains("event:pet-round-rps") && invite.contains("data:"+a));
            assertFalse(invite.contains("done-rps") || invite.contains("move-rps"));
            mvc.perform(post("/api/astral/gestures/"+b+"/move-rps-0").with(user(name(a))))
                .andExpect(status().isConflict());
            // Répondre n'est pas limité par les 15 s, même juste après un geste.
            mvc.perform(post("/api/astral/gestures/"+a+"/hug").with(user(name(b))))
                .andExpect(status().isNoContent());
            mvc.perform(post("/api/astral/gestures/"+a+"/move-rps-1").with(user(name(b))))
                .andExpect(status().isNoContent());
            assertTrue(first.getResponse().getContentAsString().contains("event:pet-done-rps-2-1-1"));
            assertTrue(second.getResponse().getContentAsString().contains("event:pet-done-rps-1-2-0"));
            assertEquals(0, jdbc.queryForObject("select count(*) from astral_accounts where owner in (?,?) and round_move is not null",
                Integer.class, a, b));
            jdbc.update("update astral_accounts set last_gesture=null where owner=?",a);
            mvc.perform(post("/api/astral/gestures/"+b+"/move-rps-0").with(user(name(a))))
                .andExpect(status().isNoContent());
            jdbc.update("update astral_accounts set round_at=? where owner=?",
                java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(31)),a);
            mvc.perform(post("/api/astral/gestures/"+a+"/move-rps-0").with(user(name(b))))
                .andExpect(status().isTooManyRequests());
        } finally {
            first.getRequest().getAsyncContext().complete();
            second.getRequest().getAsyncContext().complete();
        }
    }

    @Test
    void duelsRevealBothMovesWithRoles() throws Exception {
        long a=account(), b=account();
        add(a,b); add(b,a);
        for (long id : new long[]{a,b}) {
            mvc.perform(post("/api/astral").with(user(name(id))).contentType("application/json")
                .content("{\"op\":\"visit\"}")).andExpect(status().isOk());
        }
        var first=petStream(a);
        var second=petStream(b);
        try {
            String[][] rounds={{"penalty","2","0"},{"candy","1","1"},{"hide","0","2"},{"snow","1","1"},{"arm","37","41"}};
            for (var r : rounds) {
                jdbc.update("update astral_accounts set last_gesture=null where owner in (?,?)",a,b);
                mvc.perform(post("/api/astral/gestures/"+b+"/move-"+r[0]+"-"+r[1]).with(user(name(a))))
                    .andExpect(status().isNoContent());
                assertTrue(second.getResponse().getContentAsString().contains("event:pet-round-"+r[0]+"\n"));
                mvc.perform(post("/api/astral/gestures/"+a+"/move-"+r[0]+"-"+r[2]).with(user(name(b))))
                    .andExpect(status().isNoContent());
                assertTrue(first.getResponse().getContentAsString().contains("event:pet-done-"+r[0]+"-"+r[1]+"-"+r[2]+"-1"));
                assertTrue(second.getResponse().getContentAsString().contains("event:pet-done-"+r[0]+"-"+r[2]+"-"+r[1]+"-0"));
            }
            // M\u00eame longueur d'onde : l'invitation porte la question, la r\u00e9ponse doit porter la m\u00eame.
            jdbc.update("update astral_accounts set last_gesture=null where owner in (?,?)",a,b);
            mvc.perform(post("/api/astral/gestures/"+b+"/move-wave-15").with(user(name(a))))
                .andExpect(status().isNoContent());
            assertTrue(second.getResponse().getContentAsString().contains("event:pet-round-wave-7"));
            mvc.perform(post("/api/astral/gestures/"+a+"/move-wave-16").with(user(name(b))))
                .andExpect(status().isBadRequest());
            mvc.perform(post("/api/astral/gestures/"+a+"/move-wave-14").with(user(name(b))))
                .andExpect(status().isNoContent());
            assertTrue(first.getResponse().getContentAsString().contains("event:pet-done-wave-15-14-1"));
        } finally {
            first.getRequest().getAsyncContext().complete();
            second.getRequest().getAsyncContext().complete();
        }
    }

    private org.springframework.test.web.servlet.MvcResult petStream(long id) throws Exception {
        var recipient = org.springframework.security.core.userdetails.User.withUsername(name(id))
                .password("hash").roles("USER").build();
        return mvc.perform(get("/api/messages/events")
                .header("Authorization", "Bearer " + sessions.open(recipient, "test").jwt()))
                .andExpect(request().asyncStarted()).andReturn();
    }

    @Test
    void gesturesRequireMutualConsentAndThrottle() throws Exception {
        long a=account(), b=account();
        var url="/api/astral/gestures/"+b+"/";
        var alice=user(name(a));
        jdbc.update("update users set companion_default=null where id=?", b);
        for (long id : new long[]{a,b}) {
            mvc.perform(post("/api/astral").with(user(name(id))).contentType("application/json")
                .content("{\"op\":\"visit\"}"))
                .andExpect(jsonPath("$.state.shareWithFriends").value(id==a))
                .andExpect(jsonPath("$.state.explainSharing").value(id==a));
        }
        mvc.perform(post(url+"hug").with(alice)).andExpect(status().isForbidden());
        add(a,b); add(b,a);
        mvc.perform(post(url+"hug").with(alice)).andExpect(status().isForbidden());
        mvc.perform(post("/api/astral").with(user(name(b))).contentType("application/json")
            .content("{\"op\":\"shareWithFriends\",\"value\":\"1\",\"revision\":1}"))
            .andExpect(status().isOk());
        mvc.perform(post(url+"bad").with(alice)).andExpect(status().isBadRequest());
        for (var code : new String[]{"play-chess-1","play-ball-1000","play-ball-01","play-ball-","play-ball-12-3","play-rps-1","move-rps-3","move-chess-0","move-rps-","move-candy-2","move-arm-100","move-wave-60","move-penalty-01"})
            mvc.perform(post(url+code).with(alice)).andExpect(status().isBadRequest());
        for (var code : new String[]{"hug","rose","coffee","tease","miss","tickle","play-ball-0","play-cake-417","play-mirror-999"}) {
            jdbc.update("update astral_accounts set last_gesture=null where owner=?",a);
            mvc.perform(post(url+code).with(alice)).andExpect(status().isNoContent());
            mvc.perform(post(url+code).with(alice)).andExpect(status().isTooManyRequests());
        }
        mvc.perform(post("/api/astral").with(user(name(b))).contentType("application/json")
            .content("{\"op\":\"petGestures\",\"value\":\"0\",\"revision\":2}"))
            .andExpect(status().isOk());
        mvc.perform(post(url+"hug").with(alice)).andExpect(status().isForbidden());
        mvc.perform(get("/api/messages/"+b).with(alice)).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void petVisibilityAndBothMessageViews() throws Exception {
        long a=account(), b=account();
        add(a,b);
        add(b,a);
        jdbc.update("insert into astral_accounts(owner,snapshot,friend_pet,public_pet) values (?,?,?,?)",b,"{}",4,7);
        mvc.perform(get("/api/members/"+b).with(user(name(a))))
                .andExpect(jsonPath("$.pet").value(4)).andExpect(jsonPath("$.joinedOn").doesNotExist());
        jdbc.update("update astral_accounts set friend_pet=null where owner=?",b);
        mvc.perform(get("/api/members/"+b).with(user(name(a)))).andExpect(jsonPath("$.pet").doesNotExist());
        send(a,b,"Salut").andExpect(jsonPath("$.moment").value(1));
        mvc.perform(get("/api/messages/"+a).with(user(name(b)))).andExpect(jsonPath("$[0].moment").value(1));
    }

    @Autowired com.example.Matcho.messages.Outbox momentOutbox;

    @Test
    void firstVoiceIsShared() {
        long a=account(), b=account();
        add(a,b);
        add(b,a);
        assertEquals(5,momentOutbox.publish(a,b,"VOICE","test",null,null).getMoment());
        assertNull(momentOutbox.publish(b,a,"VOICE","test",null,null).getMoment());
    }

    @Test
    void sharedMilestonesSurviveHistoryExpiry() throws Exception {
        long a=account(), b=account();
        add(a,b);
        add(b,a);
        send(a,b,"Bonjour").andExpect(status().isCreated()).andExpect(jsonPath("$.moment").value(1));
        jdbc.update("update compliment_progress set exchanges=99 where pair_key=?",Math.min(a,b)+":"+Math.max(a,b));
        send(b,a,"Cent").andExpect(jsonPath("$.moment").value(2));
        send(a,b,"Suite").andExpect(jsonPath("$.moment").doesNotExist());
    }

    @Test
    void privateHistoryAndReadCursor() throws Exception {
        long a = account(), b = account(), stranger = account();
        add(a, b);
        add(b, a);
        var response = send(a, b, "Bonjour").andExpect(status().isCreated()).andReturn().getResponse();
        long first = mapper.readTree(response.getContentAsString()).get("id").asLong();
        send(a, b, "Encore là ?").andExpect(status().isCreated());
        mvc.perform(get("/api/messages/" + a).with(user(name(stranger))))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mvc.perform(put("/api/messages/" + a + "/read?through=" + first).with(user(name(stranger))))
                .andExpect(content().string("0"));
        mvc.perform(put("/api/messages/" + a + "/read?through=" + first).with(user(name(b))))
                .andExpect(content().string("1"));
        mvc.perform(get("/api/messages").with(user(name(b))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].unread").value(1));
        mvc.perform(get("/api/messages/" + b + "?before=" + (first + 1)).with(user(name(a))))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].body").value("Bonjour"));
    }

    @Test
    void mutualConsentAndReports() throws Exception {
        long a = account(), b = account();
        add(a, b);
        send(a, b, "test").andExpect(status().isForbidden());
        add(b, a);
        send(a, b, "  ").andExpect(status().isBadRequest());
        send(a, b, "a".repeat(2001)).andExpect(status().isBadRequest());
        send(a, a, "test").andExpect(status().isBadRequest());
        // Des amis ne se rencontrent plus au hasard : le signalement passe par la modération.
        assertTrue(matches.join(a).isEmpty());
        assertTrue(matches.join(b).isEmpty());
        matches.leave(a);
        matches.leave(b);
        mvc.perform(post("/api/moderation/" + b + "/reports").with(user(name(a)))
                .contentType("application/json").content("{\"reason\":\"spam\"}")).andExpect(status().isNoContent());
        var alice = user(name(a));
        var bob = user(name(b));
        assertEquals(1, jdbc.queryForObject("select count(*) from incident where reporter=? and subject=?", Integer.class, a, b));
        mvc.perform(get("/api/blocks/profiles").with(alice)).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/friends").with(alice)).andExpect(jsonPath("$.friends[0]").value(b));
        mvc.perform(get("/api/friends").with(bob)).andExpect(jsonPath("$.friends[0]").value(a));
        mvc.perform(get("/api/members/" + b).with(alice)).andExpect(jsonPath("$.username").value(name(b)));
        mvc.perform(get("/api/members/" + a).with(bob)).andExpect(jsonPath("$.username").value(name(a)));
        send(b, a, "test").andExpect(status().isCreated());
        long id = messageId(a, b, "bonjour");
        String reaction = "/api/messages/" + a + "/" + id + "/reaction?emoji=love";
        mvc.perform(put(reaction).with(bob)).andExpect(status().isOk());

        mvc.perform(put("/api/blocks/" + b).with(alice)).andExpect(status().isNoContent());
        send(b, a, "test").andExpect(status().isForbidden());
        send(a, b, "test").andExpect(status().isForbidden());
        mvc.perform(put(reaction).with(bob)).andExpect(status().isForbidden());
        mvc.perform(get("/api/members/" + b).with(alice)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/blocks/" + b).with(alice)).andExpect(status().isNoContent());
        send(a, b, "test").andExpect(status().isForbidden());
        add(a, b);
        add(b, a);
        send(a, b, "test").andExpect(status().isCreated());
    }

    @Test
    void notificationAfterCommitWithoutVideo() throws Exception {
        long a = account(), b = account();
        add(a, b);
        add(b, a);
        var recipient = org.springframework.security.core.userdetails.User.withUsername(name(b))
                .password("hash").roles("USER").build();
        var stream = mvc.perform(get("/api/messages/events")
                .header("Authorization", "Bearer " + sessions.open(recipient, "test").jwt()))
                .andExpect(request().asyncStarted()).andReturn();
        send(a, b, "privé").andExpect(status().isCreated());
        String events = stream.getResponse().getContentAsString();
        assertTrue(events.contains("event:message"));
        assertFalse(events.contains("privé"));
        stream.getRequest().getAsyncContext().complete();
    }

    @Autowired org.springframework.security.crypto.password.PasswordEncoder encoder;

    /**
     * Prépare un secret de test encodé puis appelle la vraie route de connexion pour obtenir la paire de
     * jetons.
     */
    private com.fasterxml.jackson.databind.JsonNode login(long id) throws Exception {
        var account = users.findById(id).orElseThrow();
        account.setPassword(encoder.encode("example password"));
        users.save(account);
        var login = mvc.perform(post("/api/authenticate").contentType("application/json")
                .content(mapper.writeValueAsString(java.util.Map.of("username", name(id), "password", "example password"))))
                .andExpect(status().isOk()).andReturn();
        return mapper.readTree(login.getResponse().getContentAsString());
    }

    @Test void refreshAndLogout() throws Exception {
        var initial = login(account());
        String auth = "Bearer " + initial.get("jwt").asText();
        mvc.perform(get("/api/auth/sessions").header("Authorization", auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].refreshHash").doesNotExist());
        String body = mapper.writeValueAsString(java.util.Map.of("refreshToken", initial.get("refreshToken").asText()));
        var rotated = mvc.perform(post("/api/auth/refresh").contentType("application/json").content(body))
                .andExpect(status().isOk()).andReturn();
        mvc.perform(post("/api/auth/refresh").contentType("application/json").content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/sessions").header("Authorization", auth)).andExpect(status().isUnauthorized());
        String fresh = "Bearer " + mapper.readTree(rotated.getResponse().getContentAsString()).get("jwt").asText();
        mvc.perform(post("/api/auth/logout").header("Authorization", fresh)).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/sessions").header("Authorization", fresh)).andExpect(status().isUnauthorized());
    }

    @Test void onlyOwnerMayRevokeDevices() throws Exception {
        var a = login(account());
        var b = login(account());
        String auth = "Bearer " + a.get("jwt").asText();
        String other = "Bearer " + b.get("jwt").asText();
        String path = "/api/auth/sessions/" + b.get("sessionId").asText();
        mvc.perform(delete(path).header("Authorization", auth)).andExpect(status().isNotFound());
        mvc.perform(delete(path).header("Authorization", other)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/auth/sessions").header("Authorization", auth)).andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/sessions").header("Authorization", auth)).andExpect(status().isUnauthorized());
    }

    @Test void passwordChangeAndPrivateProfile() throws Exception {
        long id = account();
        String auth = "Bearer " + login(id).get("jwt").asText();
        String path = "/api/profiles";
        var created = mvc.perform(post(path).header("Authorization", auth).contentType("application/json")
                .content("{\"bio\":\"test\"}")).andExpect(status().isOk()).andReturn();
        String profile = path + "/" + mapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        String other = name(account());
        mvc.perform(get(profile).with(user(other))).andExpect(status().isNotFound());
        mvc.perform(put(profile).with(user(other)).contentType("application/json").content("{}")).andExpect(status().isNotFound());
        mvc.perform(delete(profile).with(user(other))).andExpect(status().isNotFound());
        mvc.perform(get(profile).header("Authorization", auth)).andExpect(jsonPath("$.bio").value("test"));
        mvc.perform(get(path + "/user/" + id).header("Authorization", auth)).andExpect(status().isOk());
        mvc.perform(put(profile).header("Authorization", auth).contentType("application/json").content("{\"bio\":\"new\"}"))
                .andExpect(jsonPath("$.bio").value("new"));
        mvc.perform(delete(profile).header("Authorization", auth)).andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/password").header("Authorization", auth).contentType("application/json")
                .content("{\"currentPassword\":\"example password\",\"newPassword\":\"new password 12\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/sessions").header("Authorization", auth)).andExpect(status().isUnauthorized());
    }

    /** Un compte avec profil et contacts dans les deux sens doit pouvoir être supprimé sans violer de clé étrangère. */
    @Test void accountWithProfileAndContactsCanBeDeleted() throws Exception {
        long id = account();
        long peer = account();
        String auth = "Bearer " + login(id).get("jwt").asText();
        mvc.perform(post("/api/profiles").header("Authorization", auth).contentType("application/json")
                .content("{\"bio\":\"bye\"}")).andExpect(status().isOk());
        add(id, peer);
        add(peer, id);
        mvc.perform(delete("/api/users/" + id).header("Authorization", auth)).andExpect(status().isNoContent());
        org.junit.jupiter.api.Assertions.assertTrue(users.findById(id).isEmpty());
        org.junit.jupiter.api.Assertions.assertEquals(0, jdbc.queryForObject(
                "select count(*) from profiles where user_id=?", Integer.class, id));
        org.junit.jupiter.api.Assertions.assertEquals(0, jdbc.queryForObject(
                "select count(*) from friendships where user_id=? or friend_id=?", Integer.class, id, id));
        org.junit.jupiter.api.Assertions.assertTrue(users.findById(peer).isPresent());
    }

    @Test void adminListsAndRoomsArePrivate() throws Exception {
        var member = user(name(account()));
        for (String path : java.util.List.of("/api/users", "/api/users/email/x", "/api/users/phone/1",
                "/api/users/username/x", "/api/profiles", "/api/profiles/location/x",
                "/api/profiles/createdAfter/2025-01-01T10:00:00", "/api/video-chat/rooms", "/api/video-chat/rooms/x"))
            mvc.perform(get(path).with(member)).andExpect(status().isForbidden());
        for (String path : java.util.List.of("/api/video-chat/rooms", "/api/video-chat/rooms/x/join",
                "/api/video-chat/rooms/x/leave"))
            mvc.perform(post(path).with(member)).andExpect(status().isForbidden());
    }

    /** Extrait le code du courriel capturé par le transport simulé sans envoi externe. */
    private String code() {
        var sent = org.mockito.ArgumentCaptor.forClass(org.springframework.mail.SimpleMailMessage.class);
        org.mockito.Mockito.verify(mail).send(sent.capture());
        return sent.getValue().getText().split("\n")[1];
    }

    @Test void selfieGateAndSingleUseSteps() throws Exception {
        long a = account(), b = account();
        add(a,b);
        add(b,a);
        var account = users.findById(a).orElseThrow();
        account.resetSelfie();
        account.confirmEmail();
        account.setDateOfBirth(java.time.LocalDate.of(1990,1,1));
        users.save(account);
        var alice = user(name(a));
        send(a,b,"Salut").andExpect(status().isForbidden());
        mvc.perform(post("/api/matches").with(alice)).andExpect(status().isForbidden());
        mvc.perform(get("/api/messages/"+b).with(alice)).andExpect(status().isOk());
        String path = "/api/selfie/step";
        mvc.perform(post("/api/selfie").with(alice)).andExpect(status().isPreconditionFailed());
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16,16,1),"png",bytes);
        var photo = new org.springframework.mock.web.MockMultipartFile("file","image.png","image/png",bytes.toByteArray());
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT,"/api/photo").file(photo).with(alice))
            .andExpect(status().isOk());
        String expired = mvc.perform(post("/api/selfie").with(alice)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        account = users.findById(a).orElseThrow();
        account.beginStep(account.selfieNonce(), account.selfieMoves(), 1L, 0L);
        users.save(account);
        mvc.perform(post(path).with(alice).contentType("application/json").content(expired))
            .andExpect(status().isGone());
        String step = mvc.perform(post("/api/selfie").with(alice)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        mvc.perform(post(path).with(user(name(b))).contentType("application/json").content(step))
            .andExpect(status().isConflict());
        var moves = new java.util.HashSet<String>();
        for (int i = 1; i <= 4; i++) {
            var json = mapper.readTree(step);
            assertEquals(i, json.get("index").asInt());
            assertTrue(moves.add(json.get("gesture").asText()));
            account = users.findById(a).orElseThrow();
            account.beginStep(account.selfieNonce(), account.selfieMoves(), account.selfieExpiry(), 0L);
            users.save(account);
            String used = step;
            step = mvc.perform(post(path).with(alice).contentType("application/json").content(step))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            mvc.perform(post(path).with(alice).contentType("application/json").content(used))
                .andExpect(status().isConflict());
        }
        assertTrue(mapper.readTree(step).get("done").asBoolean());
        mvc.perform(get("/api/me").with(alice)).andExpect(jsonPath("$.selfiePassed").value(true));
        send(a,b,"Salut").andExpect(status().isCreated());
    }

    @Test @org.springframework.transaction.annotation.Transactional
    void oldSelfieWithoutPhotoCannotBeKept() {
        long id = account();
        users.flush();
        assertTrue(users.findById(id).orElseThrow().selfiePassed());
        users.invalidateMissingPhotos();
        assertFalse(users.findById(id).orElseThrow().selfiePassed());
    }

    @Test void exactCodeLookupAndConsent() throws Exception {
        long a=account(), b=account();
        var alice=user(name(a)); var bob=user(name(b));
        String code=users.findById(b).orElseThrow().matchoCode();
        assertTrue(code.matches("[A-HJ-NP-Z2-9]{12}"));
        String path="/api/contact-code";
        for (String invalid : java.util.List.of(name(b), ""+b, code.substring(0,8), users.findById(a).orElseThrow().matchoCode()))
            mvc.perform(post(path).with(alice).contentType("application/json")
                .content(mapper.writeValueAsString(java.util.Map.of("code",invalid)))).andExpect(status().isNotFound());
        String body=mapper.writeValueAsString(java.util.Map.of("code",code));
        mvc.perform(post(path).with(alice).contentType("application/json").content(body))
            .andExpect(jsonPath("$.username").value(name(b))).andExpect(jsonPath("$.id").doesNotExist())
            .andExpect(jsonPath("$.email").doesNotExist()).andExpect(jsonPath("$.relation").value("NONE"));
        mvc.perform(post(path+"/invite").with(alice).contentType("application/json").content(body))
            .andExpect(status().isNoContent());
        send(a,b,"test").andExpect(status().isForbidden());
        mvc.perform(put("/api/blocks/"+a).with(bob)).andExpect(status().isNoContent());
        mvc.perform(post(path).with(alice).contentType("application/json").content(body)).andExpect(status().isNotFound());
    }

    private String publishCard(long id) throws Exception {
        var member=users.findById(id).orElseThrow();
        member.confirmEmail();
        member.setDateOfBirth(java.time.LocalDate.of(1995,1,1));
        users.save(member);
        var data=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16,16,1),"png",data);
        String photo=UUID.randomUUID().toString();
        var image=new org.springframework.mock.web.MockMultipartFile("file","image.png","image/png",data.toByteArray());
        for (int i=0;i<2;i++)
            mvc.perform(multipart(org.springframework.http.HttpMethod.PUT,"/api/cards/photos/"+photo).file(image).with(user(name(id))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.photos.length()").value(1));
        mvc.perform(put("/api/cards/visibility?enabled=true").with(user(name(id)))).andExpect(status().isOk());
        return photo;
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void cardsRespectIndividualReportDecisions() throws Exception {
        long a = account(), b = account();
        String photoA = publishCard(a), photoB = publishCard(b);
        var alice = user(name(a));
        var bob = user(name(b));
        String photos = "/api/cards/photos/";
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/moderation/" + b + "/reports").with(alice)
                .contentType("application/json").content("{\"reason\":\"test\"}")).andExpect(status().isNoContent());
        }
        jdbc.update("update incident set card_exclusion_lifted_at=current_timestamp where id=" +
            "(select min(id) from incident where reporter=? and subject=?)", a, b);
        mvc.perform(get("/api/cards").with(alice)).andExpect(jsonPath("$.items[?(@.id == " + b + ")]").isEmpty());
        mvc.perform(get(photos + photoA).with(bob)).andExpect(status().isNotFound());
        jdbc.update("update incident set card_exclusion_lifted_at=current_timestamp where reporter=? and subject=?", a, b);
        mvc.perform(get("/api/cards").with(alice)).andExpect(jsonPath("$.items[?(@.id == " + b + ")]").isNotEmpty());
        mvc.perform(get("/api/cards").with(bob)).andExpect(jsonPath("$.items[?(@.id == " + a + ")]").isNotEmpty());
        mvc.perform(get(photos + photoB).with(alice)).andExpect(status().isOk());
        mvc.perform(put("/api/cards/" + b + "/choice?enabled=true&action=SAVE").with(alice))
            .andExpect(status().isOk());
        assertTrue(reports.excluded(a).contains(b));
        assertTrue(reports.excluded(b).contains(a));
        mvc.perform(post("/api/moderation/" + a + "/reports").with(bob)
            .contentType("application/json").content("{\"reason\":\"test\"}")).andExpect(status().isNoContent());
        mvc.perform(get(photos + photoB).with(alice)).andExpect(status().isNotFound());
        mvc.perform(get("/api/cards?saved=true").with(alice)).andExpect(jsonPath("$.items").isEmpty());
        assertTrue(reports.excludedFromCards(b).contains(a));
    }

    @Autowired com.example.Matcho.matching.Incidents reports;

    @Test void cardsArePrivateAndMutual() throws Exception {
        long a=account(),b=account(),c=account();
        String path="/api/cards/", choice=path+b+"/choice?enabled=true&action=";
        var alice=user(name(a)); var bob=user(name(b));
        mvc.perform(put(path+"visibility?enabled=true").with(alice)).andExpect(status().isForbidden());
        publishCard(a);
        String photo=publishCard(b);
        mvc.perform(get(path+"photos/"+photo).with(user(name(c)))).andExpect(status().isNotFound());
        mvc.perform(get("/api/cards").with(alice)).andExpect(jsonPath("$.items[0].id").value(b));
        mvc.perform(get(path+"photos/"+photo).with(alice)).andExpect(status().isOk());
        for (int i=0;i<2;i++) {
            mvc.perform(put(choice+"PHOTO&photo="+photo).with(alice)).andExpect(jsonPath("$.card.photos[0].likes").value(1));
            mvc.perform(put(choice+"SAVE").with(alice)).andExpect(jsonPath("$.card.favorites").value(0));
            mvc.perform(get(path+"me").with(bob)).andExpect(jsonPath("$.favorites").value(1));
        }
        mvc.perform(put(choice+"PASS").with(alice)).andExpect(status().isOk());
        mvc.perform(get("/api/cards").with(alice)).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get("/api/cards?saved=true").with(alice)).andExpect(jsonPath("$.items[0].id").value(b));
        mvc.perform(put(choice+"LIKE").with(alice)).andExpect(jsonPath("$.matched").value(false))
            .andExpect(jsonPath("$.card.likes").value(0));
        mvc.perform(get(path+"me").with(bob)).andExpect(jsonPath("$.likes").value(1));
        send(a,b,"Salut").andExpect(status().isForbidden());
        mvc.perform(put(path+a+"/choice?enabled=true&action=LIKE").with(bob)).andExpect(jsonPath("$.matched").value(true));
        send(a,b,"Salut").andExpect(status().isCreated());
        mvc.perform(put("/api/blocks/"+b).with(alice)).andExpect(status().isNoContent());
        mvc.perform(get(path+"photos/"+photo).with(alice)).andExpect(status().isNotFound());
        mvc.perform(put(choice+"LIKE").with(alice)).andExpect(status().isNotFound());
        mvc.perform(delete(path+"photos/"+photo).with(bob)).andExpect(jsonPath("$.published").value(false));
    }

    @Test void astralComplimentsRequireMutualConversation() throws Exception {
        long a=account(), b=account();
        add(a,b); add(b,a);
        var url="/api/astral/compliments/"+b+"?kind=";
        mvc.perform(put(url+"sun").with(user(name(a)))).andExpect(status().isPreconditionFailed());
        for (int i=0;i<20;i++) send(a,b,"Salut "+i).andExpect(status().isCreated());
        for (int i=0;i<19;i++) send(b,a,"Bonjour "+i).andExpect(status().isCreated());
        mvc.perform(put(url+"sun").with(user(name(a)))).andExpect(status().isPreconditionFailed());
        send(b,a,"Vingt").andExpect(status().isCreated());
        mvc.perform(put(url+"kind").with(user(name(a)))).andExpect(status().isNoContent());
        mvc.perform(put(url+"sun").with(user(name(a)))).andExpect(status().isTooManyRequests())
            .andExpect(header().exists("Retry-After"));
        mvc.perform(put(url+"remove").with(user(name(a)))).andExpect(status().isNoContent());
        mvc.perform(put(url+"sun").with(user(name(a)))).andExpect(status().isTooManyRequests());
        mvc.perform(put("/api/astral/compliments/"+a+"?kind=fun").with(user(name(b))))
            .andExpect(status().isNoContent());
        jdbc.update("update compliment_progress set last_sent=? where sender=? and recipient=?",
            java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(3601)),a,b);
        mvc.perform(put(url+"sun").with(user(name(a)))).andExpect(status().isPreconditionFailed());
        for (int i=0;i<20;i++) {
            send(a,b,"A "+i).andExpect(status().isCreated());
            if (i<19) send(b,a,"B "+i).andExpect(status().isCreated());
        }
        mvc.perform(put(url+"sun").with(user(name(a)))).andExpect(status().isPreconditionFailed());
        send(b,a,"Dernier").andExpect(status().isCreated());
        mvc.perform(put(url+"sun").with(user(name(a)))).andExpect(status().isNoContent());
        mvc.perform(put("/api/astral/compliments/"+a+"?kind=culture").with(user(name(b))))
            .andExpect(status().isTooManyRequests());
        assertEquals(2,jdbc.queryForObject("select count(*) from direct_messages where sender=? and recipient=? and kind='COMPLIMENT'",Integer.class,a,b));
        assertEquals(1,jdbc.queryForObject("select count(*) from astral_compliments where recipient=?",Integer.class,b));
        mvc.perform(delete("/api/friends/"+b).with(user(name(a)))).andExpect(status().isNoContent());
        assertEquals(0,jdbc.queryForObject("select count(*) from astral_compliments where recipient=?",Integer.class,b));
    }

    @Test void astralFramesRequireSeniorityAndConsent() throws Exception {
        long a=account(), b=account();
        publishCard(a);
        publishCard(b);
        var owner=user(name(a));
        mvc.perform(post("/api/astral").with(owner).contentType("application/json")
            .content("{\"op\":\"visit\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/astral").with(owner).contentType("application/json")
            .content("{\"op\":\"frame\",\"value\":\"7\",\"revision\":1}")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/cards/me").with(owner)).andExpect(jsonPath("$.frame").doesNotExist());
        mvc.perform(post("/api/astral").with(owner).contentType("application/json")
            .content("{\"op\":\"frame\",\"value\":\"0\",\"revision\":1}")).andExpect(status().isOk());
        mvc.perform(get("/api/cards/me").with(owner)).andExpect(jsonPath("$.frame").value(0));
        for(long id : new long[]{a,b}) {
            var member = users.findById(id).orElseThrow();
            member.publishCard(false);
            users.save(member);
        }
    }

    @Test void astralAccountIsPrivateAndIdempotent() throws Exception {
        long a=account(), b=account();
        var owner=user(name(a));
        String endpoint="/api/astral";
        String visit="{\"op\":\"visit\"}";
        for(int i=0;i<2;i++) mvc.perform(post(endpoint).with(owner).contentType("application/json").content(visit))
            .andExpect(status().isOk()).andExpect(jsonPath("$.state.xp").value(1))
            .andExpect(jsonPath("$.state.revision").value(1));
        String hatch="{\"op\":\"hatch\",\"revision\":1}";
        mvc.perform(post(endpoint).with(owner).contentType("application/json").content(hatch))
            .andExpect(status().isOk()).andExpect(jsonPath("$.state.hatched").value(true));
        mvc.perform(post(endpoint).with(owner).contentType("application/json").content(hatch))
            .andExpect(status().isConflict());
        mvc.perform(post(endpoint).with(user(name(b))).contentType("application/json").content(visit))
            .andExpect(jsonPath("$.state.hatched").value(false));
        mvc.perform(post(endpoint).with(owner).contentType("application/json")
            .content("{\"op\":\"buy\",\"value\":\"legend\",\"revision\":2}")).andExpect(status().isBadRequest());
        mvc.perform(post(endpoint).with(owner).contentType("application/json")
            .content("{\"op\":\"exchange\",\"revision\":2}")).andExpect(status().isPreconditionFailed());
    }

    @Test void registrationIsForAdultsOnly() throws Exception {
        var today = java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        for (String birth : new String[]{null, today.minusYears(18).plusDays(1).toString(), today.minusYears(15).toString(),
                today.plusDays(3).toString(), today.minusYears(121).toString()}) {
            String name = "minor" + UUID.randomUUID().toString().substring(0, 8);
            String body = """
                {"username":"%s","password":"registration example","email":"%s@example.org",
                 "firstName":"A","lastName":"B","phoneNumber":"%s","gender":"other"%s}
                """.formatted(name, name, "5" + (100000000L + new java.util.Random().nextInt(899999999)),
                    birth == null ? "" : ",\"dateOfBirth\":\"" + birth + "\"");
            mvc.perform(post("/api/users/register").with(fromIp()).contentType("application/json").content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0]").value("Adults only"));
        }
        // 18 ans aujourd'hui : accepté.
        String name = "adult" + UUID.randomUUID().toString().substring(0, 8);
        mvc.perform(post("/api/users/register").with(fromIp()).contentType("application/json").content("""
            {"username":"%s","password":"registration example","email":"%s@example.org",
             "firstName":"A","lastName":"B","phoneNumber":"5%d","gender":"other","dateOfBirth":"%s"}
            """.formatted(name, name, 100000000L + new java.util.Random().nextInt(899999999), today.minusYears(18))))
            .andExpect(status().isOk());
    }

    /** Adresse distincte pour ne pas consommer le quota d'inscriptions partagé par les autres tests. */
    private static org.springframework.test.web.servlet.request.RequestPostProcessor fromIp() {
        String ip = "10.77." + new java.util.Random().nextInt(250) + "." + (1 + new java.util.Random().nextInt(250));
        return request -> { request.setRemoteAddr(ip); return request; };
    }

    @Test void socialFeaturesAreForAdultsOnly() throws Exception {
        long adult = account(), minor = account(), unknown = account();
        add(adult, minor); add(minor, adult); add(adult, unknown); add(unknown, adult);
        jdbc.update("update users set date_of_birth=? where id=?",
            java.sql.Date.valueOf(java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusYears(16)), minor);
        jdbc.update("update users set date_of_birth=null where id=?", unknown);
        for (long id : new long[]{minor, unknown}) {
            var me = user(name(id));
            mvc.perform(post("/api/messages/" + adult).with(me).contentType("application/json").content("{\"body\":\"Salut\"}"))
                .andExpect(status().isForbidden()).andExpect(header().string("X-Matcho-Restriction", "adult"));
            mvc.perform(get("/api/messages").with(me)).andExpect(status().isForbidden());
            mvc.perform(get("/api/friends").with(me)).andExpect(status().isForbidden());
            mvc.perform(post("/api/astral/gestures/" + adult + "/hug").with(me)).andExpect(status().isForbidden());
            mvc.perform(post("/api/contact-code").with(me)).andExpect(status().isForbidden());
            // Restent ouverts : blocage, signalement et compte.
            mvc.perform(get("/api/blocks").with(me)).andExpect(status().isOk());
            // Un adulte ne peut pas non plus écrire à ce compte.
            mvc.perform(post("/api/messages/" + id).with(user(name(adult))).contentType("application/json")
                .content("{\"body\":\"Salut\"}")).andExpect(status().isForbidden());
            mvc.perform(post("/api/friends/" + id).with(user(name(adult)))).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/friends").with(user(name(adult)))).andExpect(status().isOk());
    }

    @Test void emailAndAgeGate() throws Exception {
        long id = account();
        jdbc.update("update users set date_of_birth=null where id=?", id);
        String auth = "Bearer " + login(id).get("jwt").asText();
        mvc.perform(post("/api/matches").header("Authorization", auth)).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/email/send").header("Authorization", auth)).andExpect(status().isAccepted());
        String body = mapper.writeValueAsString(java.util.Map.of("code", code()));
        mvc.perform(post("/api/auth/email/confirm").header("Authorization", auth).contentType("application/json").content(body))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/email/confirm").header("Authorization", auth).contentType("application/json").content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/matches").header("Authorization", auth)).andExpect(status().isForbidden());
        mvc.perform(put("/api/users/" + id).header("Authorization", auth).contentType("application/json")
                .content("{\"dateOfBirth\":\"1990-01-01\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/matches").header("Authorization", auth)).andExpect(status().isAccepted());
        mvc.perform(delete("/api/matches").header("Authorization", auth)).andExpect(status().isOk());
    }

    @Test void adminMustProveEmailAndCanSuspend() throws Exception {
        long id = account(), peer = account();
        var admin = users.findById(id).orElseThrow();
        var role = new Role();
        role.setName("ADMIN");
        role.setUpdatedAt(LocalDateTime.now());
        admin.setRole(roles.save(role));
        admin.setPassword(encoder.encode("admin password"));
        users.save(admin);
        var input = new java.util.HashMap<String, String>();
        input.put("username", name(id));
        input.put("password", "admin password");
        mvc.perform(post("/api/authenticate").contentType("application/json").content(mapper.writeValueAsString(input)))
                .andExpect(status().isAccepted()).andExpect(content().string(""));
        input.put("code", code());
        var result = mvc.perform(post("/api/authenticate").contentType("application/json").content(mapper.writeValueAsString(input)))
                .andExpect(status().isOk()).andReturn();
        String auth = "Bearer " + mapper.readTree(result.getResponse().getContentAsString()).get("jwt").asText();
        var member = "Bearer " + login(peer).get("jwt").asText();
        mvc.perform(get("/api/admin/reports").header("Authorization", member)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/reports").header("Authorization", auth)).andExpect(status().isOk());
        mvc.perform(put("/api/admin/users/" + peer + "/suspension").header("Authorization", auth)
                .contentType("application/json").content("{\"suspended\":true,\"reason\":\"spam\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/auth/sessions").header("Authorization", member)).andExpect(status().isUnauthorized());
    }

    @Test void reportOutsideCallAndWalletOwnership() throws Exception {
        long a = account(), b = account();
        String auth = "Bearer " + login(a).get("jwt").asText();
        add(a, b);
        add(b, a);
        mvc.perform(post("/api/moderation/" + b + "/reports").header("Authorization", auth)
                .contentType("application/json").content("{\"reason\":\"abuse\"}")).andExpect(status().isNoContent());
        send(b, a, "ok").andExpect(status().isCreated());
        mvc.perform(get("/api/wallet").header("Authorization", auth)).andExpect(jsonPath("$.balance").value(0));
        mvc.perform(post("/api/wallet/gifts/" + b + "?amount=1").header("Authorization", auth)
                .header("Idempotency-Key", UUID.randomUUID().toString())).andExpect(status().isConflict());
        mvc.perform(put("/api/users/" + b + "/addFriend/" + a).header("Authorization", auth)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/users/" + b + "/removeFriend/" + a).header("Authorization", auth)).andExpect(status().isForbidden());
    }

    @Test void strangerDeniedOnAllRoomCommands() throws Exception {
        long a = account(), b = account(), c = account();
        matches.join(a);
        var room = matches.join(b).orElseThrow().room();
        try {
            for (String action : java.util.List.of("poll", "reports", "signals", "next")) {
                mvc.perform(post("/api/matches/" + room + "/" + action).with(user(name(c)))
                        .contentType("application/json").content("{\"kind\":\"ICE\",\"data\":\"test\"}"))
                        .andExpect(status().is(action.equals("next") ? 403 : 409));
            }
        } finally {
            matches.leave(a);
        }
    }

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping routes;

    /**
     * Découvre les routes HTTP enregistrées et vérifie leur comportement anonyme. Ce contrôle complète
     * les scénarios fonctionnels authentifiés.
     */
    @TestFactory
    java.util.List<DynamicTest> accessPolicyForEveryRoute() {
        var tests = new java.util.ArrayList<DynamicTest>();
        var publicPaths = java.util.Set.of("/api/authenticate", "/api/auth/refresh", "/api/users/register",
                "/api/auth/password/forgot", "/api/auth/password/reset", "/api/auth/google");
        routes.getHandlerMethods().forEach((mapping, handler) -> {
            for (String pattern : mapping.getPatternValues()) {
                if (!pattern.startsWith("/api/")) continue;
                for (var method : mapping.getMethodsCondition().getMethods()) {
                    String path = pattern.replaceAll("\\{[^}]+}", "1");
                    tests.add(DynamicTest.dynamicTest(method + " " + pattern, () -> {
                        var call = request(method.asHttpMethod(), path).contentType("application/json").content("{}");
                        var response = mvc.perform(call).andReturn().getResponse();
                        if (publicPaths.contains(path)) {
                            // Connexion Google publique mais désactivée sans client Web configuré : 503.
                            assertEquals(path.endsWith("refresh") ? 401 : path.endsWith("google") ? 503 : 400, response.getStatus());
                        } else {
                            assertEquals(401, response.getStatus(), pattern);
                        }
                    }));
                }
            }
        });
        assertTrue(tests.size() >= 40);
        return tests;
    }

    @Test void registrationCannotSetPrivilegesOrBalance() throws Exception {
        account();
        String name = "test" + UUID.randomUUID();
        String body = """
            {"username":"%s","password":"registration example","email":"%s@example.org",
             "firstName":"A","lastName":"B","phoneNumber":"555123456","gender":"other",
             "dateOfBirth":"1993-07-21","status":"admin","emailVerified":true,"coins":100,"role":{"id":999}}
            """.formatted(name, name);
        mvc.perform(post("/api/users/register").contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.coins").value(0)).andExpect(jsonPath("$.role.name").value("USER"))
                .andExpect(jsonPath("$.emailVerified").value(false));
    }

    @Test void loginThrottledAfterFiveFailures() throws Exception {
        String body = mapper.writeValueAsString(java.util.Map.of("username", name(account()), "password", "wrong"));
        for (int attempt = 1; attempt <= 6; attempt++) {
            mvc.perform(post("/api/authenticate").contentType("application/json").content(body))
                    .andExpect(status().is(attempt == 6 ? 429 : 401));
        }
    }

    @Test void passwordRecoveryIsSingleUse() throws Exception {
        long id = account();
        String bearer = "Bearer " + login(id).get("jwt").asText();
        var body = new java.util.HashMap<String,String>();
        body.put("email", name(id) + "@example.org");
        mvc.perform(post("/api/auth/password/forgot").contentType("application/json").content(mapper.writeValueAsBytes(body)))
                .andExpect(status().isAccepted());
        body.put("code",code());
        body.put("newPassword","replacement phrase");
        for (int result : new int[]{204,401})
            mvc.perform(post("/api/auth/password/reset").contentType("application/json").content(mapper.writeValueAsBytes(body)))
                    .andExpect(status().is(result));
        mvc.perform(get("/api/auth/sessions").header("Authorization",bearer)).andExpect(status().isUnauthorized());
        assertTrue(encoder.matches("replacement phrase",users.findById(id).orElseThrow().getPassword()));
    }

    @Test void reblockUsesServerTimeAndIsDirectional() throws Exception {
        long a=account(), b=account(), c=account();
        var alice=user(name(a));
        var bob=user(name(b));
        String key=a+":"+b, path="/api/blocks/"+b;
        mvc.perform(put(path).with(alice)).andExpect(status().isNoContent());
        mvc.perform(get("/api/blocks/profiles").with(alice)).andExpect(jsonPath("$[0].id").value(b))
                .andExpect(jsonPath("$[0].username").value(name(b))).andExpect(jsonPath("$[0].photoUrl").doesNotExist());
        mvc.perform(get("/api/blocks/profiles").with(bob)).andExpect(jsonPath("$").isEmpty());
        mvc.perform(delete(path).with(alice)).andExpect(status().isNoContent());
        mvc.perform(put(path).with(alice).header("X-Matcho-Time","9999999999999"))
                .andExpect(status().isConflict()).andExpect(header().exists("Retry-After"));
        mvc.perform(get("/api/blocks/profiles").with(alice)).andExpect(jsonPath("$").isEmpty());
        mvc.perform(put("/api/blocks/"+a).with(bob)).andExpect(status().isNoContent());
        mvc.perform(put("/api/blocks/"+c).with(alice)).andExpect(status().isNoContent());
        jdbc.update("update block_cooldowns set available_at=? where pair_key=?",
                java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(1)), key);
        mvc.perform(delete(path).with(alice)).andExpect(status().isNoContent());
        mvc.perform(put(path).with(alice)).andExpect(status().isNoContent());
        mvc.perform(delete(path).with(alice)).andExpect(status().isNoContent());
        mvc.perform(put(path).with(alice)).andExpect(status().isConflict());
        mvc.perform(post("/api/moderation/"+b+"/reports").with(alice).contentType("application/json")
                .content(mapper.writeValueAsString(java.util.Map.of("reason","Incitation à la violence"))))
                .andExpect(status().isNoContent());
    }

    @Test void reactionRightsFollowTheConversation() throws Exception {
        long a=account(), b=account();
        add(a,b);
        add(b,a);
        var alice=user(name(a));
        long id=messageId(b,a,"initial");
        String path="/api/messages/"+b;
        mvc.perform(get(path).with(alice)).andExpect(header().exists("X-Matcho-Time"))
                .andExpect(jsonPath("$[0].canReact").value(true));
        mvc.perform(put(path+"/"+id+"/reaction?emoji=love").with(alice)).andExpect(status().isOk());
        mvc.perform(put("/api/blocks/"+b).with(alice)).andExpect(status().isNoContent());
        mvc.perform(get(path).with(alice)).andExpect(jsonPath("$[0].canReact").value(false));
        mvc.perform(put(path+"/"+id+"/reaction?emoji=like").with(alice)).andExpect(status().isForbidden());
        mvc.perform(delete(path+"/"+id+"/reaction").with(alice)).andExpect(status().isNoContent());
        mvc.perform(delete(path+"/"+id+"?everyone=true").with(alice)).andExpect(status().isForbidden());
        mvc.perform(delete(path+"/"+id).with(alice)).andExpect(status().isNoContent());
        mvc.perform(get("/api/messages/"+a).with(user(name(b)))).andExpect(jsonPath("$[0].body").value("initial"));
    }

    @Test void invitationPrivacyAndBlocking() throws Exception {
        long a=account(), b=account();
        var alice=user(name(a));
        var bob=user(name(b));
        String request="/api/friends/"+a;
        mvc.perform(post("/api/friends/"+b).with(alice)).andExpect(status().isNoContent());
        mvc.perform(put(request+"?accept=false").with(bob)).andExpect(status().isNoContent());
        mvc.perform(put(request+"?accept=true").with(bob)).andExpect(status().isNotFound());
        mvc.perform(post("/api/friends/"+b).with(alice)).andExpect(status().isNoContent());
        mvc.perform(put(request+"?accept=true").with(bob)).andExpect(status().isNoContent());
        mvc.perform(get("/api/friends").with(alice)).andExpect(jsonPath("$.friends[0]").value((int)b));
        mvc.perform(put("/api/presence").with(bob)).andExpect(status().isNoContent());
        mvc.perform(get("/api/presence/"+b).with(alice)).andExpect(content().string("true"));
        mvc.perform(put("/api/preferences").with(bob).contentType("application/json").content("{\"showPresence\":false}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/presence/"+b).with(alice)).andExpect(content().string("false"));
        mvc.perform(put("/api/blocks/"+b).with(alice)).andExpect(status().isNoContent());
        send(b,a,"test").andExpect(status().isForbidden());
        mvc.perform(post(request).with(bob)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/blocks/"+b).with(alice)).andExpect(status().isNoContent());
        send(b,a,"test").andExpect(status().isForbidden());
        mvc.perform(post(request).with(bob)).andExpect(status().isNoContent());
    }

    @Test void filtersHistoryAndFavorites() throws Exception {
        long a=account(), b=account(), c=account();
        var member=users.findById(b).orElseThrow();
        member.setCountry("FR");
        member.setGender("female");
        member.setDateOfBirth(java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusYears(25));
        users.save(member);
        mvc.perform(put("/api/preferences").with(user(name(a))).contentType("application/json")
                .content("{\"country\":\"fr\",\"gender\":\"female\",\"minAge\":23,\"maxAge\":26}")).andExpect(status().isOk());
        try {
            assertTrue(matches.join(a).isEmpty());
            assertTrue(matches.join(c).isEmpty());
            matches.leave(c);
            var pair=matches.join(b).orElseThrow();
            assertEquals(a,pair.peer());
            String path="/api/encounters/"+pair.room();
            mvc.perform(patch(path).with(user(name(c))).contentType("application/json").content("{\"favorite\":true}"))
                    .andExpect(status().isNotFound());
            mvc.perform(patch(path).with(user(name(a))).contentType("application/json").content("{\"favorite\":true,\"liked\":true}"))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/encounters?favorites=true").with(user(name(a))))
                    .andExpect(jsonPath("$[0].liked").value(true)).andExpect(jsonPath("$[0].peer").value((int)b));
            mvc.perform(get("/api/encounters?favorites=true").with(user(name(b)))).andExpect(jsonPath("$").isEmpty());
        } finally {
            matches.leave(a);
            matches.leave(b);
            matches.leave(c);
        }
    }

    @Test void loginAndMeExposeOwnIdentity() throws Exception {
        long id = account();
        var tokens = login(id);
        assertEquals(id, tokens.get("userId").asLong());
        mvc.perform(get("/api/me").header("Authorization", "Bearer " + tokens.get("jwt").asText()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value((int) id))
                .andExpect(jsonPath("$.username").value(name(id))).andExpect(jsonPath("$.videoAllowed").value(false))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test void memberCardsFollowRelationships() throws Exception {
        long a=account(), b=account(), stranger=account();
        var member=users.findById(b).orElseThrow();
        member.setCountry("FR");
        member.setDateOfBirth(java.time.LocalDate.now(java.time.ZoneOffset.UTC).minusYears(25).minusDays(1));
        users.save(member);
        mvc.perform(get("/api/members/" + b).with(user(name(a)))).andExpect(status().isNotFound());
        try {
            assertTrue(matches.join(a).isEmpty());
            assertEquals(a, matches.join(b).orElseThrow().peer());
        } finally {
            matches.leave(a);
            matches.leave(b);
        }
        // Déjà rencontré : la fiche reste consultable après l’appel, sans nom réel ni date de naissance.
        mvc.perform(get("/api/members/" + b).with(user(name(a)))).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(name(b))).andExpect(jsonPath("$.age").value(25))
                .andExpect(jsonPath("$.country").value("FR")).andExpect(jsonPath("$.friend").value(false))
                .andExpect(jsonPath("$.firstName").doesNotExist()).andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.dateOfBirth").doesNotExist());
        mvc.perform(get("/api/members/" + b).with(user(name(stranger)))).andExpect(status().isNotFound());
        mvc.perform(get("/api/members?ids=" + b + "," + stranger).with(user(name(a))))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value((int) b));
        mvc.perform(put("/api/blocks/" + a).with(user(name(b)))).andExpect(status().is2xxSuccessful());
        mvc.perform(get("/api/members/" + b).with(user(name(a)))).andExpect(status().isNotFound());
    }

    @Test void skippedEncounterKeepsHistoryWithoutUnlockingMessages() throws Exception {
        long a=account(), b=account();
        matches.join(a);
        var room=matches.join(b).orElseThrow().room();
        String path="/api/encounters/"+room;
        mvc.perform(patch(path).with(user(name(a))).contentType("application/json").content("{\"liked\":true}"))
                .andExpect(jsonPath("$.matched").value(false));
        matches.leave(a);
        matches.leave(b);
        mvc.perform(patch(path).with(user(name(b))).contentType("application/json").content("{\"liked\":true}"))
                .andExpect(status().isConflict());
        mvc.perform(get("/api/encounters").with(user(name(b)))).andExpect(jsonPath("$[0].matched").value(false));
        send(a,b,"test").andExpect(status().isForbidden());
    }

    @Test void mutualLikeCreatesMatch() throws Exception {
        long a=account(), b=account();
        java.util.UUID room;
        try {
            assertTrue(matches.join(a).isEmpty());
            var pair=matches.join(b).orElseThrow();
            assertEquals(a, pair.peer());
            room=pair.room();
            String path="/api/encounters/"+room;
            mvc.perform(patch(path).with(user(name(a))).contentType("application/json").content("{\"liked\":true}"))
                    .andExpect(jsonPath("$.friend").value(false));
            // Le like reste privé : aucune alerte tant qu’il n’est pas réciproque.
            assertEquals(0, jdbc.queryForObject("select count(*) from member_notices where recipient=? and kind='MATCH'", Integer.class, b));
            mvc.perform(patch(path).with(user(name(b))).contentType("application/json").content("{\"liked\":true}"))
                    .andExpect(jsonPath("$.friend").value(true));
        } finally {
            matches.leave(a);
            matches.leave(b);
        }
        mvc.perform(get("/api/friends").with(user(name(a)))).andExpect(jsonPath("$.friends[0]").value((int) b));
        for (long id : new long[]{a, b})
            assertEquals(1, jdbc.queryForObject("select count(*) from member_notices where recipient=? and kind='MATCH'", Integer.class, id));
        mvc.perform(get("/api/encounters").with(user(name(a)))).andExpect(jsonPath("$[0].friend").value(true))
                .andExpect(jsonPath("$[0].matched").value(true));
        send(a, b, "Salut !").andExpect(status().isCreated());
    }

    private long videoAccount() {
        var member=users.findById(account()).orElseThrow();
        member.confirmEmail();
        member.setDateOfBirth(java.time.LocalDate.of(1990,1,1));
        return users.save(member).getId();
    }

    @Test void friendsMustAcceptVideoCall() throws Exception {
        long a=videoAccount(), b=videoAccount();
        var alice=user(name(a));
        var bob=user(name(b));
        mvc.perform(post("/api/calls/"+b).with(alice)).andExpect(status().isForbidden());
        add(a,b);
        add(b,a);
        var init=mvc.perform(post("/api/calls/"+b).with(alice)).andExpect(status().isOk()).andReturn();
        var id=mapper.readTree(init.getResponse().getContentAsString()).get("id").asText();
        var path="/api/calls/"+id+"/accept";
        mvc.perform(post(path).with(alice)).andExpect(status().isForbidden());
        mvc.perform(get("/api/calls").with(bob)).andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.ringing").value(false));
        String ack="/api/calls/"+id+"/ringing";
        mvc.perform(put(ack).with(alice)).andExpect(status().isForbidden());
        mvc.perform(put(ack).with(bob)).andExpect(jsonPath("$.ringing").value(true));
        mvc.perform(get("/api/calls").with(alice)).andExpect(jsonPath("$.ringing").value(true));
        try {
            var accepted=mvc.perform(post(path).with(bob)).andExpect(status().isOk()).andReturn();
            String room=mapper.readTree(accepted.getResponse().getContentAsString()).get("room").asText();
            mvc.perform(get("/api/calls/active").with(alice)).andExpect(jsonPath("$.room").value(room))
                    .andExpect(jsonPath("$.initiator").value(true));
            mvc.perform(post(path).with(bob)).andExpect(status().isNotFound());
        } finally {
            matches.leave(a);
        }
    }

    @Test void voiceCallKeepsItsTypeFromInvitationToRoom() throws Exception {
        long a=videoAccount(), b=videoAccount();
        var alice=user(name(a));
        var bob=user(name(b));
        add(a,b);
        add(b,a);
        var init=mvc.perform(post("/api/calls/"+b+"?voice=true").with(alice)).andExpect(status().isOk())
                .andExpect(jsonPath("$.voice").value(true)).andReturn();
        var id=mapper.readTree(init.getResponse().getContentAsString()).get("id").asText();
        mvc.perform(get("/api/calls").with(bob)).andExpect(jsonPath("$.voice").value(true));
        mvc.perform(put("/api/calls/"+id+"/ringing").with(bob)).andExpect(jsonPath("$.voice").value(true));
        try {
            mvc.perform(post("/api/calls/"+id+"/accept").with(bob)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.voice").value(true));
            mvc.perform(get("/api/calls/active").with(alice)).andExpect(jsonPath("$.voice").value(true));
        } finally {
            matches.leave(a);
        }
        // Sans paramètre : appel vidéo, comme avant.
        var video=mvc.perform(post("/api/calls/"+b).with(alice)).andExpect(jsonPath("$.voice").value(false)).andReturn();
        mvc.perform(delete("/api/calls/"+mapper.readTree(video.getResponse().getContentAsString()).get("id").asText()).with(alice));
    }

    @Test void photoChallengeRequiresCurrentPhotoAndCanBeRevoked() throws Exception {
        long a = account();
        var alice = user(name(a));
        String start = "/api/selfie?compare=true";
        mvc.perform(post(start).with(alice)).andExpect(status().isPreconditionFailed());
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16,16,1),"png",bytes);
        var photo = new org.springframework.mock.web.MockMultipartFile("file","image.png","image/png",bytes.toByteArray());
        var putPhoto = org.springframework.http.HttpMethod.PUT;
        mvc.perform(multipart(putPhoto,"/api/photo").file(photo).with(alice)).andExpect(status().isOk());
        String old = mvc.perform(post(start).with(alice)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        mvc.perform(multipart(putPhoto,"/api/photo").file(photo).with(alice)).andExpect(status().isOk());
        String path = "/api/selfie/step";
        mvc.perform(post(path).with(alice).contentType("application/json").content(old))
            .andExpect(status().isConflict());
        String step = mvc.perform(post(start).with(alice)).andExpect(jsonPath("$.compare").value(true))
            .andReturn().getResponse().getContentAsString();
        for (int i = 1; i <= 4; i++) {
            var account = users.findById(a).orElseThrow();
            account.beginStep(account.selfieNonce(), account.selfieMoves(), account.selfieExpiry(), 0L);
            users.save(account);
            var body = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(step);
            body.put("matched", i != 4);
            mvc.perform(post(path).with(alice).contentType("application/json").content(body.toString()))
                .andExpect(status().isConflict());
            body.put("matched", i == 4);
            step = mvc.perform(post(path).with(alice).contentType("application/json").content(body.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        }
        mvc.perform(get("/api/me").with(alice)).andExpect(jsonPath("$.photoMatched").value(true));
        mvc.perform(delete("/api/selfie/photo").with(alice)).andExpect(status().isNoContent());
        mvc.perform(get("/api/me").with(alice)).andExpect(jsonPath("$.photoMatched").value(false))
            .andExpect(jsonPath("$.selfiePassed").value(true));
        var verified = users.findById(a).orElseThrow();
        verified.completePhotoMatch();
        users.save(verified);
        mvc.perform(delete("/api/photo").with(alice)).andExpect(status().isNoContent());
        assertFalse(users.findById(a).orElseThrow().photoMatched());
        mvc.perform(post("/api/selfie").with(alice)).andExpect(status().isPreconditionFailed());
        mvc.perform(post(start).with(alice)).andExpect(status().isPreconditionFailed());
    }

    @Test void picturesAndVoiceArePrivate() throws Exception {
        long a=account(), b=account(), stranger=account();
        add(a,b);
        add(b,a);
        var bytes=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16,16,1),"png",bytes);
        var photo=new org.springframework.mock.web.MockMultipartFile("file","image.png","image/png",bytes.toByteArray());
        var alice=user(name(a));
        var bob=user(name(b));
        mvc.perform(multipart(org.springframework.http.HttpMethod.PUT,"/api/photo").file(photo).with(alice))
                .andExpect(status().isOk());
        mvc.perform(get("/api/photo/"+a).with(bob)).andExpect(content().contentType("image/jpeg"));
        mvc.perform(get("/api/photo/"+a).with(user(name(stranger)))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/photo").with(alice)).andExpect(status().isNoContent());
        mvc.perform(get("/api/photo/"+a).with(alice)).andExpect(status().isNotFound());
        var changed = users.findById(a).orElseThrow();
        assertFalse(changed.selfiePassed());
        changed.completeSelfie();
        users.save(changed);
        String path="/api/messages/"+b+"/media";
        mvc.perform(multipart(path).file(photo).param("kind","VOICE").with(alice)).andExpect(status().isUnsupportedMediaType());
        var audio=new java.io.ByteArrayOutputStream();
        var fmt=new javax.sound.sampled.AudioFormat(16000,16,1,true,false);
        try(var stream=new javax.sound.sampled.AudioInputStream(new java.io.ByteArrayInputStream(new byte[3200]),fmt,1600)) {
            javax.sound.sampled.AudioSystem.write(stream,javax.sound.sampled.AudioFileFormat.Type.WAVE,audio);
        }
        var voice=new org.springframework.mock.web.MockMultipartFile("file","sound.wav","audio/wav",audio.toByteArray());
        for (String kind:java.util.List.of("PHOTO","VOICE")) {
            var result=mvc.perform(multipart(path).file(kind.equals("VOICE")?voice:photo).param("kind",kind).with(alice))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.kind").value(kind)).andReturn();
            String url=mapper.readTree(result.getResponse().getContentAsString()).get("body").asText();
            mvc.perform(get(url).with(bob)).andExpect(content().contentType(kind.equals("VOICE")?"audio/wav":"image/jpeg"));
            mvc.perform(get(url).with(user(name(stranger)))).andExpect(status().isNotFound());
        }
        // GIF : octets d'origine conservés, un PNG déguisé est refusé.
        var gifBytes=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16,16,java.awt.image.BufferedImage.TYPE_INT_RGB),"gif",gifBytes);
        var gif=new org.springframework.mock.web.MockMultipartFile("file","anim.gif","image/gif",gifBytes.toByteArray());
        var sent=mvc.perform(multipart(path).file(gif).param("kind","GIF").with(alice))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.kind").value("GIF")).andReturn();
        String gifUrl=mapper.readTree(sent.getResponse().getContentAsString()).get("body").asText();
        mvc.perform(get(gifUrl).with(bob)).andExpect(content().contentType("image/gif"))
                .andExpect(content().bytes(gifBytes.toByteArray()));
        long gifId=mapper.readTree(sent.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(delete("/api/messages/"+a+"/"+gifId).with(bob)).andExpect(status().isNoContent());
        mvc.perform(get(gifUrl).with(bob)).andExpect(status().isNotFound());
        mvc.perform(get(gifUrl).with(alice)).andExpect(status().isOk());
        mvc.perform(delete("/api/messages/"+b+"/"+gifId+"?everyone=true").with(alice)).andExpect(status().isNoContent());
        mvc.perform(get(gifUrl).with(alice)).andExpect(status().isNotFound());
        mvc.perform(multipart(path).file(photo).param("kind","GIF").with(alice)).andExpect(status().isUnsupportedMediaType());
    }

    @Test void animatedGiftIsChargedOnce() throws Exception {
        long a=account(), b=account();
        add(a,b);
        add(b,a);
        var alice=user(name(a));
        String key=UUID.randomUUID().toString();
        wallet.creditVerifiedPurchase(a,key,"test",100);
        for (int attempt=0;attempt<2;attempt++) {
            mvc.perform(post("/api/messages/"+b+"/gifts?gift=star").with(alice).header("Idempotency-Key",key))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.kind").value("GIFT"));
        }
        assertEquals(90,wallet.statement(a).balance());
        assertEquals(10,wallet.statement(b).balance());
        mvc.perform(post("/api/messages/"+b+"/gifts?gift=heart").with(alice).header("Idempotency-Key",key))
                .andExpect(status().isConflict());
        for (String gift : java.util.List.of("rose","star","kiss","fire","heart","diamond","crown","rocket"))
            mvc.perform(get("/api/gifts/"+gift+".svg").with(alice)).andExpect(status().isOk())
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("animateTransform")));
    }

    private long messageId(long from, long to, String text) throws Exception {
        var result = send(from, to, text).andExpect(status().isCreated()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    @Test void editAndWithdrawRequireAuthorAndOriginalHour() throws Exception {
        long a = account(), b = account(), c = account();
        add(a,b);
        add(b,a);
        var alice = user(name(a));
        var bob = user(name(b));
        long id = messageId(a,b,"avant");
        String own = "/api/messages/"+b+"/"+id;
        String other = "/api/messages/"+a+"/"+id;
        String json = mapper.writeValueAsString(java.util.Map.of("body", "apres"));
        mvc.perform(put(other).with(bob).contentType("application/json").content(json)).andExpect(status().isForbidden());
        mvc.perform(delete(other+"?everyone=true").with(bob)).andExpect(status().isForbidden());
        mvc.perform(delete(own).with(user(name(c)))).andExpect(status().isNotFound());
        jdbc.update("update direct_messages set translated_body='ancien',target_language='fr' where id=?", id);
        mvc.perform(put(own).with(alice).contentType("application/json").content(json))
                .andExpect(status().isOk()).andExpect(jsonPath("$.editedAt").exists());
        mvc.perform(get("/api/messages/"+a+"/visible?ids="+id).with(bob))
                .andExpect(jsonPath("$[0].body").value("apres")).andExpect(jsonPath("$[0].translation").doesNotExist());
        mvc.perform(get("/api/messages/"+a+"/visible?ids="+id).with(user(name(c)))).andExpect(jsonPath("$").isEmpty());
        jdbc.update("update direct_messages set sent_at=? where id=?", java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(3600)), id);
        mvc.perform(put(own).with(alice).contentType("application/json").content(json)).andExpect(status().isGone());
        mvc.perform(delete(own+"?everyone=true").with(alice)).andExpect(status().isGone());
        mvc.perform(delete(other).with(bob)).andExpect(status().isNoContent());
        mvc.perform(get("/api/messages/incoming/"+id).with(bob)).andExpect(status().isNotFound());
        mvc.perform(get("/api/messages").with(bob)).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/messages/"+b).with(alice)).andExpect(jsonPath("$[0].body").value("apres"));
        long fresh = messageId(a,b,"nouveau");
        mvc.perform(put("/api/messages/"+a+"/"+fresh+"/reaction?emoji=love").with(bob)).andExpect(status().isOk());
        for (int retry=0; retry<2; retry++)
            mvc.perform(delete("/api/messages/"+b+"/"+fresh+"?everyone=true").with(alice)).andExpect(status().isNoContent());
        mvc.perform(get("/api/messages/"+a).with(bob)).andExpect(jsonPath("$[0].kind").value("WITHDRAWN"))
                .andExpect(jsonPath("$[0].body").value("")).andExpect(jsonPath("$[0].canReact").value(false))
                .andExpect(jsonPath("$[0].reactions").isEmpty());
        mvc.perform(get("/api/messages/"+b).with(alice)).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].kind").value("WITHDRAWN"));
        mvc.perform(get("/api/messages/"+a+"/visible?ids="+fresh).with(bob))
                .andExpect(jsonPath("$[0].kind").value("WITHDRAWN"));
        mvc.perform(get("/api/messages").with(bob)).andExpect(jsonPath("$[0].unread").value(0));
        mvc.perform(get("/api/notifications").with(alice)).andExpect(jsonPath("$.items[?(@.kind=='REACTION')]").isEmpty());
        mvc.perform(get("/api/notifications").with(bob)).andExpect(jsonPath("$.items[?(@.kind=='MESSAGE')]").isEmpty());
        mvc.perform(put("/api/messages/"+a+"/"+fresh+"/reaction?emoji=love").with(bob)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/messages/"+a+"/"+fresh).with(bob)).andExpect(status().isNoContent());
        mvc.perform(get("/api/messages/"+a).with(bob)).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/messages/"+b).with(alice)).andExpect(jsonPath("$[0].kind").value("WITHDRAWN"));
    }

    @Test void chatTextRulesApplyToSendsAndEdits() throws Exception {
        long a=account(), b=account();
        add(a,b);
        add(b,a);
        send(a,b,"https://www.Instagram.com/test").andExpect(status().is(422));
        send(a,b,"WhatsApp : +33 6 12 34 56 78").andExpect(status().is(422));
        long id=messageId(a,b,"MERDE ! salut");
        String path="/api/messages/"+b+"/"+id;
        mvc.perform(put(path).with(user(name(a))).contentType("application/json")
                .content(mapper.writeValueAsString(java.util.Map.of("body","t.me/contact"))))
                .andExpect(status().is(422));
        mvc.perform(get("/api/messages/"+a).with(user(name(b)))).andExpect(jsonPath("$[0].body").value("**** ! salut"));
        mvc.perform(put(path).with(user(name(a))).contentType("application/json")
                .content(mapper.writeValueAsString(java.util.Map.of("body","connard !"))))
                .andExpect(jsonPath("$.body").value("**** !"));
        send(a,b,"06 12 34 56 78").andExpect(status().isCreated());
    }

    @Test void clearOnlyOwnHistoryAndMuteOnlyOwnNotifications() throws Exception {
        long a = account(), b = account();
        add(a,b);
        add(b,a);
        var alice = user(name(a));
        var bob = user(name(b));
        messageId(a,b,"un");
        long through = messageId(b,a,"deux");
        String path = "/api/messages/"+b;
        mvc.perform(put(path+"/mute?muted=true").with(alice)).andExpect(status().isNoContent());
        messageId(b,a,"trois");
        mvc.perform(get("/api/messages").with(alice)).andExpect(jsonPath("$[0].muted").value(true));
        for (int i=0; i<2; i++)
            mvc.perform(delete(path+"?through="+through).with(alice)).andExpect(status().isNoContent());
        mvc.perform(get(path).with(alice)).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].body").value("trois"));
        mvc.perform(get("/api/messages").with(alice)).andExpect(jsonPath("$[0].unread").value(1));
        mvc.perform(get("/api/messages/"+a).with(bob)).andExpect(jsonPath("$.length()").value(3));
        mvc.perform(get("/api/notifications").with(alice)).andExpect(jsonPath("$.items[?(@.kind=='MESSAGE')]").isEmpty());
        mvc.perform(get("/api/notifications").with(bob)).andExpect(jsonPath("$.items[0].kind").value("MESSAGE"));
        mvc.perform(put(path+"/mute?muted=false").with(alice)).andExpect(status().isNoContent());
        messageId(b,a,"quatre");
        mvc.perform(get("/api/notifications").with(alice)).andExpect(jsonPath("$.items[0].kind").value("MESSAGE"));
    }

    @Test void multilingualModeration() {
        var filtered = com.example.Matcho.messages.TextPolicy.mask(
            "sale chien, go fuck yourself, شَرْمُوطَة، 9a7ba !");
        assertEquals("****, ****, ****، **** !", filtered);
        assertEquals(filtered, com.example.Matcho.messages.TextPolicy.mask(filtered));
        String normal = "Je suis en retard. Mon chien adore les promenades. My class is in Essex. أحب كلبي";
        assertEquals(normal, com.example.Matcho.messages.TextPolicy.mask(normal));
    }

    @Test void masksFrenchSpellingVariants() {
        assertEquals("**** **** **** **** ****", com.example.Matcho.messages.TextPolicy.mask(
            "putain enculer conard CONNARDS ENCULÉ"));
    }

    @Test void captureIsPrivateAndRespectsMute() throws Exception {
        long a = account(), b = account();
        String path = "/api/messages/" + b + "/capture";
        var alice = user(name(a));
        var bob = user(name(b));
        mvc.perform(post(path).with(alice)).andExpect(status().isForbidden());
        add(a,b);
        add(b,a);
        mvc.perform(post(path).with(alice)).andExpect(status().isNoContent());
        mvc.perform(get("/api/notifications").with(bob))
            .andExpect(jsonPath("$.items[0].kind").value("CAPTURE"))
            .andExpect(jsonPath("$.items[0].resourceId").value(String.valueOf(a)));
        mvc.perform(get("/api/notifications").with(alice))
            .andExpect(jsonPath("$.items[?(@.kind=='CAPTURE')]").isEmpty());
        mvc.perform(put("/api/messages/"+a+"/mute?muted=true").with(bob)).andExpect(status().isNotFound());
        send(a,b,"Salut").andExpect(status().isCreated());
        mvc.perform(put("/api/messages/"+a+"/mute?muted=true").with(bob)).andExpect(status().isNoContent());
        mvc.perform(post(path).with(alice)).andExpect(status().isNoContent());
        mvc.perform(get("/api/notifications").with(bob))
            .andExpect(jsonPath("$.items[?(@.kind=='CAPTURE')]").value(org.hamcrest.Matchers.hasSize(1)));
    }

    @Test void reactionsAreScopedIdempotentAndReplaced() throws Exception {
        long a=account(), b=account(), c=account();
        add(a,b);
        add(b,a);
        var alice=user(name(a));
        var bob=user(name(b));
        var sent=send(a,b,"coucou").andExpect(status().isCreated()).andReturn();
        long id=mapper.readTree(sent.getResponse().getContentAsString()).get("id").asLong();
        String path="/api/messages/"+a+"/"+id+"/reaction";
        // Rejouée par la file hors ligne : toujours une seule réaction.
        for (int attempt=0;attempt<2;attempt++)
            mvc.perform(put(path+"?emoji=love").with(bob)).andExpect(status().isOk()).andExpect(jsonPath("$.emoji").value("love"));
        mvc.perform(get("/api/messages/"+b).with(alice))
                .andExpect(jsonPath("$[0].reactions.length()").value(1))
                .andExpect(jsonPath("$[0].reactions[0].member").value(b))
                .andExpect(jsonPath("$[0].reactions[0].emoji").value("love"));
        // Une autre réaction remplace la précédente.
        mvc.perform(put(path+"?emoji=haha").with(bob)).andExpect(status().isOk());
        mvc.perform(get("/api/messages/"+a).with(bob))
                .andExpect(jsonPath("$[0].reactions.length()").value(1)).andExpect(jsonPath("$[0].reactions[0].emoji").value("haha"));
        mvc.perform(put(path+"?emoji=poop").with(bob)).andExpect(status().isBadRequest());
        // Hors de la conversation : 404 sans révéler le message.
        mvc.perform(put("/api/messages/"+a+"/"+id+"/reaction?emoji=love").with(user(name(c)))).andExpect(status().isNotFound());
        mvc.perform(put("/api/messages/"+c+"/"+id+"/reaction?emoji=love").with(bob)).andExpect(status().isNotFound());
        // L'auteur est prévenu par une alerte privée ; réagir à son propre message ne prévient personne.
        mvc.perform(get("/api/notifications").with(alice))
                .andExpect(jsonPath("$.items[0].kind").value("REACTION"))
                .andExpect(jsonPath("$.items[0].resourceId").value(b+":"+id+":haha"));
        mvc.perform(put("/api/messages/"+b+"/"+id+"/reaction?emoji=like").with(alice)).andExpect(status().isOk());
        mvc.perform(get("/api/notifications").with(bob))
                .andExpect(jsonPath("$.items[?(@.kind=='REACTION')]").isEmpty());
        mvc.perform(get("/api/messages/"+b).with(alice)).andExpect(jsonPath("$[0].reactions.length()").value(2));
        // Retrait idempotent.
        for (int attempt=0;attempt<2;attempt++)
            mvc.perform(delete(path).with(bob)).andExpect(status().isNoContent());
        mvc.perform(get("/api/messages/"+b).with(alice))
                .andExpect(jsonPath("$[0].reactions.length()").value(1)).andExpect(jsonPath("$[0].reactions[0].member").value(a));
    }

    @Test void reconnectReadsPrivateNotificationCursor() throws Exception {
        long a=account(), b=account(), c=account();
        add(a,b);
        add(b,a);
        send(a,b,"first").andExpect(status().isCreated());
        var first=mvc.perform(get("/api/notifications").with(user(name(b)))).andExpect(jsonPath("$.unread").value(1))
                .andExpect(jsonPath("$.items[0].kind").value("MESSAGE")).andReturn();
        long cursor=mapper.readTree(first.getResponse().getContentAsString()).get("items").get(0).get("id").asLong();
        send(a,b,"second").andExpect(status().isCreated());
        mvc.perform(put("/api/notifications/read?through="+cursor).with(user(name(c)))).andExpect(content().string("0"));
        mvc.perform(put("/api/notifications/read?through="+cursor).with(user(name(b)))).andExpect(content().string("1"));
        mvc.perform(get("/api/notifications").with(user(name(b)))).andExpect(jsonPath("$.unread").value(1));
        mvc.perform(put("/api/preferences").with(user(name(b))).contentType("application/json")
                .content("{\"notifications\":false}")).andExpect(status().isOk());
        send(a,b,"silent").andExpect(status().isCreated());
        mvc.perform(get("/api/notifications").with(user(name(b)))).andExpect(jsonPath("$.unread").value(1));
    }

    @Test void translationNeedsBothConsentsAndPreservesOriginal() throws Exception {
        long a=account(), b=account();
        add(a,b);
        add(b,a);
        String optIn="{\"language\":\"fr\",\"translation\":true}";
        mvc.perform(put("/api/preferences").with(user(name(b))).contentType("application/json").content(optIn))
                .andExpect(status().isOk());
        send(a,b,"private").andExpect(status().isCreated());
        org.mockito.Mockito.verifyNoInteractions(translator);
        mvc.perform(put("/api/preferences").with(user(name(a))).contentType("application/json").content(optIn))
                .andExpect(status().isOk());
        org.mockito.Mockito.when(translator.translate("hello","fr")).thenReturn("bonjour");
        send(a,b,"hello").andExpect(status().isCreated());
        org.awaitility.Awaitility.await().atMost(5,TimeUnit.SECONDS).untilAsserted(() ->
            mvc.perform(get("/api/messages/"+a).with(user(name(b))))
                .andExpect(jsonPath("$[0].translation").value("bonjour")).andExpect(jsonPath("$[0].body").value("hello")));
        mvc.perform(get("/api/messages/"+b).with(user(name(a)))).andExpect(jsonPath("$[0].translation").doesNotExist());
        org.mockito.Mockito.verify(translator).translate("hello","fr");
        org.mockito.Mockito.verifyNoMoreInteractions(translator);
    }

    @Test void blockedPairCannotMeetUntilBothHaveUnblocked() throws Exception {
        long a=account(), b=account();
        var alice=user(name(a));
        var bob=user(name(b));
        mvc.perform(put("/api/blocks/"+b).with(alice)).andExpect(status().isNoContent());
        mvc.perform(put("/api/blocks/"+a).with(bob)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/blocks/"+b).with(alice)).andExpect(status().isNoContent());
        try {
            matches.join(a);
            assertTrue(matches.join(b).isEmpty());
            matches.leave(a);
            matches.leave(b);
            mvc.perform(delete("/api/blocks/"+a).with(bob)).andExpect(status().isNoContent());
            matches.join(a);
            assertEquals(a,matches.join(b).orElseThrow().peer());
        } finally {
            matches.leave(a);
            matches.leave(b);
        }
    }

    @Test void invalidPreferenceRangesAndMissingLanguageAreRejected() throws Exception {
        var member=user(name(account()));
        for (String invalid : java.util.List.of("{\"minAge\":17}", "{\"minAge\":31,\"maxAge\":30}", "{\"translation\":true}")) {
            mvc.perform(put("/api/preferences").with(member).contentType("application/json").content(invalid))
                    .andExpect(status().isBadRequest());
        }
    }

    @Autowired com.example.Matcho.media.MediaController mediaController;

    private String onceState(long viewer, long peer, long id) throws Exception {
        var body = mvc.perform(get("/api/messages/" + peer).with(user(name(viewer)))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        for (var m : mapper.readTree(body)) if (m.path("id").asLong() == id) {
            assertEquals("", m.path("body").asText(), "le lien d'une photo à vue unique n'est jamais exposé");
            return m.path("once").asText(null);
        }
        return null;
    }

    private long sendOnce(long from, long to) throws Exception {
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16, 16, 1), "png", bytes);
        var photo = new org.springframework.mock.web.MockMultipartFile("file", "image.png", "image/png", bytes.toByteArray());
        var sent = mvc.perform(multipart("/api/messages/{peer}/media", to).file(photo).param("kind", "ONCE")
                .header("Idempotency-Key", UUID.randomUUID().toString()).with(user(name(from))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(sent).path("id").asLong();
    }

    @Test
    void viewOncePhotoOpensOnceThenDisappears() throws Exception {
        long a = account(), b = account();
        add(a, b);
        add(b, a);
        long id = sendOnce(a, b);
        assertEquals("READY", onceState(b, a, id));
        assertEquals("READY", onceState(a, b, id));
        String path = jdbc.queryForObject("select body from direct_messages where id=?", String.class, id);
        // Jamais par le lien média classique, ni pour le destinataire ni pour l'expéditeur.
        mvc.perform(get(path).with(user(name(b)))).andExpect(status().isNotFound());
        mvc.perform(get(path).with(user(name(a)))).andExpect(status().isNotFound());
        // Seul le destinataire peut l'ouvrir ; un inconnu ne la voit pas.
        String open = "/api/messages/{peer}/{id}/open";
        mvc.perform(post(open, b, id).with(user(name(a)))).andExpect(status().isNotFound());
        long stranger = account();
        mvc.perform(post(open, a, id).with(user(name(stranger)))).andExpect(status().isForbidden());
        mvc.perform(post(open, a, id).with(user(name(b)))).andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        // Coupure réseau : reprise possible juste après, sans nouvelle « ouverture ».
        mvc.perform(post(open, a, id).with(user(name(b)))).andExpect(status().isOk());
        assertEquals("OPENED", onceState(a, b, id));
        // Passé le délai de reprise : 410 et contenu effacé du serveur.
        jdbc.update("update direct_messages set opened_at=? where id=?",
                java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(120)), id);
        mvc.perform(post(open, a, id).with(user(name(b)))).andExpect(status().isGone());
        assertEquals("", jdbc.queryForObject("select body from direct_messages where id=?", String.class, id));
        assertEquals(0, jdbc.queryForObject("select count(*) from private_media where asset_key=?", Integer.class,
                path.substring("/api/media/".length())));
        assertEquals("OPENED", onceState(b, a, id));

        // Jamais ouverte : expire au bout de sept jours, effacée par le nettoyage périodique.
        long late = sendOnce(a, b);
        String latePath = jdbc.queryForObject("select body from direct_messages where id=?", String.class, late);
        jdbc.update("update direct_messages set sent_at=? where id=?",
                java.sql.Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofDays(8))), late);
        mediaController.purgeOnce();
        assertEquals(0, jdbc.queryForObject("select count(*) from private_media where asset_key=?", Integer.class,
                latePath.substring("/api/media/".length())));
        assertEquals("EXPIRED", onceState(b, a, late));
        mvc.perform(post(open, a, late).with(user(name(b)))).andExpect(status().isGone());

        // Retirée pour tous par l'expéditeur avant ouverture : le contenu disparaît aussi.
        long withdrawn = sendOnce(a, b);
        String withdrawnPath = jdbc.queryForObject("select body from direct_messages where id=?", String.class, withdrawn);
        mvc.perform(delete("/api/messages/{peer}/{id}?everyone=true", b, withdrawn).with(user(name(a))))
                .andExpect(status().isNoContent());
        assertEquals(0, jdbc.queryForObject("select count(*) from private_media where asset_key=?", Integer.class,
                withdrawnPath.substring("/api/media/".length())));
        mvc.perform(post(open, a, withdrawn).with(user(name(b)))).andExpect(status().isNotFound());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void galleryReportsAndReview() throws Exception {
        long owner=account(), viewer=account();
        String id=publishCard(owner), path="/api/cards/photos/"+id;
        publishCard(viewer);
        var member=user(name(viewer));
        var admin=user("moderator").roles("ADMIN");
        String queue="/api/admin/gallery";
        mvc.perform(get(queue).with(member)).andExpect(status().isForbidden());
        mvc.perform(get(path).with(member)).andExpect(status().isOk());
        for (int i=0;i<3;i++) {
            long reporter=account();
            publishCard(reporter);
            for (int j=0;j<2;j++)
                mvc.perform(post(path+"/reports").with(user(name(reporter))).contentType("application/json")
                    .content("{\"reason\":\"VIOLENCE\"}")).andExpect(status().isNoContent());
            mvc.perform(get(path).with(user(name(reporter)))).andExpect(status().isNotFound());
            mvc.perform(get(path).with(member)).andExpect(i<2 ? status().isOk() : status().isNotFound());
        }
        mvc.perform(get(queue).with(admin)).andExpect(jsonPath("$.length()").value(3));
        mvc.perform(get(queue+"/"+id).with(admin)).andExpect(status().isOk());
        mvc.perform(put(queue+"/"+id+"?approve=true").with(admin)).andExpect(status().isNoContent());
        mvc.perform(get(path).with(member)).andExpect(status().isOk());
    }

    @Autowired com.example.Matcho.matching.GalleryModeration gallery;
    @Autowired jakarta.persistence.EntityManager entityManager;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void galleryRetryAfterUnreadableLegacyImage() throws Exception {
        long owner=account(), viewer=account();
        publishCard(viewer);
        String id=publishCard(owner), path="/api/cards/photos/"+id;
        entityManager.flush();
        entityManager.clear();
        byte[] original=jdbc.queryForObject("select jpeg from gallery_photos where id=?",byte[].class,id);
        jdbc.update("update gallery_photos set status=null,jpeg=? where id=?",new byte[]{0},id);
        gallery.retry();
        entityManager.flush();
        entityManager.clear();
        mvc.perform(get(path).with(user(name(viewer)))).andExpect(status().isNotFound());
        mvc.perform(get("/api/cards/me").with(user(name(owner)))).andExpect(jsonPath("$.photos[0].status").value("PENDING"));
        entityManager.clear();
        jdbc.update("update gallery_photos set jpeg=? where id=?",original,id);
        gallery.retry();
        mvc.perform(get(path).with(user(name(viewer)))).andExpect(status().isOk());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void publicPageKeepsPerViewerPrivacyAndPagination() throws Exception {
        long viewer=account();
        publishCard(viewer);
        var session=user(name(viewer));
        long first=account();
        String photo=publishCard(first);
        jdbc.update("insert into astral_accounts(owner,snapshot,private_likes,show_badge,chosen_frame) values (?, ?,true,true,2)",first,"{}");
        for (int i=1;i<=10;i++) {
            jdbc.update("insert into card_actions(id,actor,peer,kind) values (?,?,?,'LIKE')",UUID.randomUUID().toString(),-i,first);
            if(i<=3) jdbc.update("insert into astral_compliments(pair_key,sender,recipient,kind) values (?,?,?,'sun')",
                UUID.randomUUID().toString(),-i,first);
        }
        String choice="/api/cards/"+first+"/choice?enabled=true&action=";
        mvc.perform(put(choice+"PHOTO&photo="+photo).with(session)).andExpect(status().isOk());
        mvc.perform(put(choice+"SAVE").with(session)).andExpect(status().isOk());
        long last=first;
        for(int i=0;i<10;i++) { last=account(); publishCard(last); }
        String page="/api/cards?after="+viewer;
        var response=mvc.perform(get(page).with(session)).andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(10))
            .andExpect(jsonPath("$.items[0].id").value(first))
            .andExpect(jsonPath("$.items[0].likes").value(0))
            .andExpect(jsonPath("$.items[0].saved").value(true))
            .andExpect(jsonPath("$.items[0].badge").value("sun"))
            .andExpect(jsonPath("$.items[0].frame").value(2))
            .andExpect(jsonPath("$.items[0].photos[0].liked").value(true))
            .andExpect(jsonPath("$.items[0].photos[0].likes").value(1))
            .andExpect(jsonPath("$.items[1].photos[0].liked").value(false))
            .andReturn();
        long cursor=mapper.readTree(response.getResponse().getContentAsString()).path("next").asLong();
        mvc.perform(get("/api/cards?after="+cursor).with(session)).andExpect(jsonPath("$.items[0].id").value(last));
        add(viewer,first);
        add(first,viewer);
        mvc.perform(get(page).with(session)).andExpect(jsonPath("$.items[?(@.id == "+first+")]").isEmpty());
        mvc.perform(get(page+"&saved=true").with(session)).andExpect(jsonPath("$.items[0].friend").value(true));
        mvc.perform(post("/api/cards/photos/"+photo+"/reports").with(session).contentType("application/json")
            .content("{\"reason\":\"OTHER\"}")).andExpect(status().isNoContent());
        mvc.perform(get(page+"&saved=true").with(session)).andExpect(jsonPath("$.items").isEmpty());
    }

    @Autowired com.example.Matcho.messages.Expiry expiry;

    @Test void expiresOnlyNewContentAndProtectsReplies() throws Exception {
        long a=account(), b=account(), c=account();
        add(a,b); add(b,a); add(a,c); add(c,a);
        long legacy=mapper.readTree(send(a,b,"ancien").andReturn().getResponse().getContentAsString()).path("id").asLong();
        jdbc.update("update direct_messages set expires_at=null where id=?",legacy);
        long id=sendOnce(a,b);
        String url=jdbc.queryForObject("select body from direct_messages where id=?",String.class,id);
        mvc.perform(post("/api/messages/"+c).with(user(name(a))).header("Reply-To",id)
            .contentType("application/json").content("{\"body\":\"test\"}")).andExpect(status().isNotFound());
        mvc.perform(post("/api/messages/"+a).with(user(name(b))).header("Reply-To",id)
            .contentType("application/json").content("{\"body\":\"test\"}")).andExpect(status().isCreated())
            .andExpect(jsonPath("$.replyTo").value(id)).andExpect(jsonPath("$.expiresAt").isNotEmpty());
        jdbc.update("update direct_messages set expires_at=? where id=?",java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(1)),id);
        mvc.perform(get("/api/messages/"+a).with(user(name(b)))).andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].replyTo").value(id));
        mvc.perform(post("/api/messages/"+a+"/"+id+"/open").with(user(name(b)))).andExpect(status().isNotFound());
        expiry.purge();
        assertEquals(0,jdbc.queryForObject("select count(*) from private_media where asset_key=?",Integer.class,url.substring(11)));
        assertEquals(1,jdbc.queryForObject("select count(*) from direct_messages where id=?",Integer.class,legacy));
    }

    @Test void photoLimitSurvivesRetriesAndDeletes() throws Exception {
        long a=account(), b=account();
        add(a,b); add(b,a);
        var bytes=new java.io.ByteArrayOutputStream();
        var img=new java.awt.image.BufferedImage(1200,1200,1);
        var random=new java.util.Random(1);
        for(int y=0;y<1200;y++) for(int x=0;x<1200;x++) img.setRGB(x,y,random.nextInt());
        javax.imageio.ImageIO.write(img,"png",bytes);
        var photo=new org.springframework.mock.web.MockMultipartFile("file","image.png","image/png",bytes.toByteArray());
        var key=UUID.randomUUID();
        for(int i=0;i<2;i++) {
            var sent=mvc.perform(multipart("/api/messages/{peer}/media",b).file(photo).param("kind","PHOTO")
                .header("Idempotency-Key",key).with(user(name(a)))).andExpect(status().isCreated()).andReturn();
            String url=mapper.readTree(sent.getResponse().getContentAsString()).path("body").asText();
            assertTrue(mvc.perform(get(url).with(user(name(b)))).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsByteArray().length<=300000);
        }
        sendOnce(a,b); sendOnce(a,b);
        mvc.perform(multipart("/api/messages/{peer}/media",b).file(photo).param("kind","PHOTO")
            .with(user(name(a)))).andExpect(status().isUnprocessableEntity());
        assertEquals(3,jdbc.queryForObject("select count(*) from media_usage where account=?",Integer.class,a));
    }

    @Test void simultaneousImagesRespectLastSlot() throws Exception {
        long a=account(), b=account();
        add(a,b); add(b,a);
        sendOnce(a,b); sendOnce(a,b);
        var bytes=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16,16,1),"png",bytes);
        var gate=new CountDownLatch(1);
        Callable<Integer> upload=() -> {
            gate.await(3,TimeUnit.SECONDS);
            return mvc.perform(multipart("/api/messages/{peer}/media",b)
                .file("file",bytes.toByteArray()).param("kind","PHOTO").with(user(name(a))))
                .andReturn().getResponse().getStatus();
        };
        var pool=Executors.newFixedThreadPool(2);
        try {
            var first=pool.submit(upload);
            var second=pool.submit(upload);
            gate.countDown();
            assertEquals(java.util.Set.of(201,422),java.util.Set.of(first.get(8,TimeUnit.SECONDS),second.get(8,TimeUnit.SECONDS)));
        } finally { pool.shutdownNow(); }
    }

    @Test @org.springframework.transaction.annotation.Transactional
    void fullMediaCapacityStillAllowsText() throws Exception {
        long a=account(), b=account();
        add(a,b); add(b,a);
        jdbc.update("update media_capacity set reserved_bytes=5000000000,measured=current_timestamp where id=1");
        var bytes=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16,16,1),"png",bytes);
        mvc.perform(multipart("/api/messages/{peer}/media",b).file("file",bytes.toByteArray())
            .param("kind","PHOTO").with(user(name(a)))).andExpect(status().is(507));
        send(a,b,"ok").andExpect(status().isCreated());
    }

    @Test void dailyVoiceAndByteLimitsRecoverAfterWindow() throws Exception {
        long a=account(), b=account();
        add(a,b); add(b,a);
        var audio=new java.io.ByteArrayOutputStream();
        try(var stream=new javax.sound.sampled.AudioInputStream(new java.io.ByteArrayInputStream(new byte[3200]),
                new javax.sound.sampled.AudioFormat(16000,16,1,true,false),1600)) {
            javax.sound.sampled.AudioSystem.write(stream,javax.sound.sampled.AudioFileFormat.Type.WAVE,audio);
        }
        for (int i=0;i<20;i++) jdbc.update("insert into media_usage(account,category,amount,uploaded) values (?,'VOICE',3200,current_timestamp)",a);
        String url="/api/messages/"+b+"/media";
        mvc.perform(multipart(url).file("file",audio.toByteArray()).param("kind","VOICE").with(user(name(a))))
            .andExpect(status().is(422));
        jdbc.update("update media_usage set category='PHOTO',amount=500000 where account=?",a);
        mvc.perform(multipart(url).file("file",audio.toByteArray()).param("kind","VOICE").with(user(name(a))))
            .andExpect(status().is(422));
        jdbc.update("update media_usage set uploaded=? where account=?",java.sql.Timestamp.from(java.time.Instant.now().minusSeconds(86401)),a);
        mvc.perform(multipart(url).file("file",audio.toByteArray()).param("kind","VOICE").with(user(name(a))))
            .andExpect(status().isCreated());
    }
}

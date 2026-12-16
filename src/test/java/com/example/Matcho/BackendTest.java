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
        matches.join(a);
        var room = matches.join(b).orElseThrow().room();
        matches.report(a, room, "spam");
        send(b, a, "test").andExpect(status().isForbidden());
        send(a, b, "test").andExpect(status().isForbidden());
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

    @Test void emailAndAgeGate() throws Exception {
        long id = account();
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
        send(b, a, "no").andExpect(status().isForbidden());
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
                "/api/auth/password/forgot", "/api/auth/password/reset");
        routes.getHandlerMethods().forEach((mapping, handler) -> {
            for (String pattern : mapping.getPatternValues()) {
                if (!pattern.startsWith("/api/")) continue;
                for (var method : mapping.getMethodsCondition().getMethods()) {
                    String path = pattern.replaceAll("\\{[^}]+}", "1");
                    tests.add(DynamicTest.dynamicTest(method + " " + pattern, () -> {
                        var call = request(method.asHttpMethod(), path).contentType("application/json").content("{}");
                        var response = mvc.perform(call).andReturn().getResponse();
                        if (publicPaths.contains(path)) {
                            assertEquals(path.endsWith("refresh") ? 401 : 400, response.getStatus());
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
             "status":"admin","emailVerified":true,"coins":100,"role":{"id":999}}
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

    @Test void mutualLikeCreatesMatch() throws Exception {
        long a=account(), b=account();
        java.util.UUID room;
        try {
            assertTrue(matches.join(a).isEmpty());
            var pair=matches.join(b).orElseThrow();
            assertEquals(a, pair.peer());
            room=pair.room();
        } finally {
            matches.leave(a);
            matches.leave(b);
        }
        String path="/api/encounters/"+room;
        mvc.perform(patch(path).with(user(name(a))).contentType("application/json").content("{\"liked\":true}"))
                .andExpect(jsonPath("$.friend").value(false));
        // Le like reste privé : aucune alerte tant qu’il n’est pas réciproque.
        assertEquals(0, jdbc.queryForObject("select count(*) from member_notices where recipient=? and kind='MATCH'", Integer.class, b));
        mvc.perform(patch(path).with(user(name(b))).contentType("application/json").content("{\"liked\":true}"))
                .andExpect(jsonPath("$.friend").value(true));
        mvc.perform(get("/api/friends").with(user(name(a)))).andExpect(jsonPath("$.friends[0]").value((int) b));
        for (long id : new long[]{a, b})
            assertEquals(1, jdbc.queryForObject("select count(*) from member_notices where recipient=? and kind='MATCH'", Integer.class, id));
        mvc.perform(get("/api/encounters").with(user(name(a)))).andExpect(jsonPath("$[0].friend").value(true));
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
        mvc.perform(get("/api/calls").with(bob)).andExpect(jsonPath("$.id").value(id));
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
        for (String gift : java.util.List.of("heart","star"))
            mvc.perform(get("/api/gifts/"+gift+".svg").with(alice)).andExpect(status().isOk())
                    .andExpect(content().string(org.hamcrest.Matchers.containsString("animateTransform")));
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
}

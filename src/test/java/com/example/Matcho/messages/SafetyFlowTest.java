package com.example.Matcho.messages;

import com.example.Matcho.User.model.Role;
import com.example.Matcho.User.model.User;
import com.example.Matcho.User.repository.RoleRepository;
import com.example.Matcho.User.repository.UserRepository;
import com.example.Matcho.safety.SafetyEvents;
import com.example.Matcho.safety.SafetyTicket;
import com.example.Matcho.safety.SafetyTickets;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Parcours « Présumé mineur » : tickets, extrait sans média, suspension, connexion refusée, administration. */
@SpringBootTest(properties = {"matcho.mail.from=test@example.org", "matcho.safety.async=false"})
@AutoConfigureMockMvc
class SafetyFlowTest {
    @MockBean org.springframework.mail.javamail.JavaMailSender mail;
    @MockBean LocalTranslator translator;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired MessageRepository messages;
    @Autowired SafetyTickets tickets;
    @Autowired ApplicationEventPublisher events;
    @Autowired PasswordEncoder encoder;
    @Autowired MockMvc mvc;

    private Role role(String name) {
        var role = roles.findByName(name);
        if (role != null) return role;
        role = new Role();
        role.setName(name);
        role.setUpdatedAt(LocalDateTime.now());
        return roles.save(role);
    }

    private User account(String role) {
        var user = new User();
        String name = UUID.randomUUID().toString().substring(0, 18);
        user.setUsername(name);
        user.setEmail(name + "@example.org");
        user.setPassword(encoder.encode("example password"));
        user.setRole(role(role));
        user.setStatus("active");
        user.setDateOfBirth(java.time.LocalDate.of(1996, 5, 14));
        user.completeSelfie();
        user.setFirstName("Test");
        user.setLastName("User");
        user.setGender("other");
        user.setUpdatedAt(LocalDateTime.now());
        return users.save(user);
    }

    private DirectMessage message(long from, long to, String kind, String body) {
        var saved = messages.save(new DirectMessage(from, to, kind, body, null));
        if ("TEXT".equals(kind))
            events.publishEvent(new SafetyEvents.TextAuthored(from, to, body, SafetyTicket.Source.MESSAGE, saved.getId()));
        return saved;
    }

    private String accountStatus(long id) { return users.findById(id).orElseThrow().getStatus(); }

    @Test
    void sexualWordsAloneCreateNothing() {
        long a = account("USER").getId(), b = account("USER").getId();
        message(a, b, "TEXT", "t'es trop sexy, envoie des nudes");
        message(b, a, "TEXT", "on couche ensemble ce soir ?");
        assertTrue(tickets.findBySubjectOrderByCreatedAtDesc(a).isEmpty());
        assertTrue(tickets.findBySubjectOrderByCreatedAtDesc(b).isEmpty());
    }

    @Test
    void strongSignalOpensTicketWithTextOnlyExcerptAndMerges() {
        long minor = account("USER").getId(), peer = account("USER").getId();
        message(peer, minor, "TEXT", "salut");
        message(minor, peer, "PHOTO", "/api/media/abc");
        message(peer, minor, "TEXT", "t'as quel âge ?");
        message(minor, peer, "TEXT", "15");
        var list = tickets.findBySubjectOrderByCreatedAtDesc(minor);
        assertEquals(1, list.size());
        var t = list.get(0);
        assertEquals(SafetyTicket.Status.OPEN, t.getStatus());
        assertEquals(SafetyTicket.Severity.NORMAL, t.getSeverity());
        assertEquals(15, t.getStatedAge());
        assertEquals(peer, t.getPeer());
        assertTrue(t.getExcerpt().contains("[photo]"));
        assertFalse(t.getExcerpt().contains("/api/media/"));
        // Nouvel indice dans la même conversation : même ticket, priorité haute avec un contexte sexuel.
        message(peer, minor, "TEXT", "envoie une photo nue");
        message(minor, peer, "TEXT", "je suis en 4ème");
        list = tickets.findBySubjectOrderByCreatedAtDesc(minor);
        assertEquals(1, list.size());
        assertEquals(SafetyTicket.Severity.HIGH, list.get(0).getSeverity());
        assertTrue(list.get(0).getTerms().contains("collège"));
        assertEquals("active", accountStatus(minor));
    }

    @Test
    void threeConversationsSuspendThenLoginExplainsAndAdminDecides() throws Exception {
        var member = account("USER");
        long minor = member.getId();
        for (int i = 0; i < 3; i++) {
            long peer = account("USER").getId();
            message(minor, peer, "TEXT", "coucou, j'ai 14 ans");
            assertEquals(i < 2 ? "active" : "suspended", accountStatus(minor), "après le ticket " + (i + 1));
        }
        var list = tickets.findBySubjectOrderByCreatedAtDesc(minor);
        assertEquals(3, list.size());
        assertTrue(list.get(0).isAutoSuspended());

        String login = "{\"username\":\"" + member.getUsername() + "\",\"password\":\"%s\"}";
        mvc.perform(post("/api/authenticate").contentType("application/json").content(login.formatted("example password")))
                .andExpect(status().isForbidden()).andExpect(header().string("X-Matcho-Restriction", "suspended"));
        mvc.perform(post("/api/authenticate").contentType("application/json").content(login.formatted("wrong password")))
                .andExpect(status().isUnauthorized()).andExpect(header().doesNotExist("X-Matcho-Restriction"));

        var admin = account("ADMIN");
        var asAdmin = user(admin.getUsername()).roles("ADMIN");
        mvc.perform(get("/api/admin/safety/tickets").with(user(account("USER").getUsername())))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/safety/tickets").with(asAdmin))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Présumé mineur"))
                .andExpect(jsonPath("$[0].excerpt").doesNotExist());
        mvc.perform(get("/api/admin/safety/users/" + minor + "/tickets").with(asAdmin))
                .andExpect(jsonPath("$.length()").value(3));
        long first = list.get(0).getId();
        mvc.perform(get("/api/admin/safety/tickets/" + first).with(asAdmin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.excerpt").exists());
        mvc.perform(put("/api/admin/safety/tickets/" + first).with(asAdmin).contentType("application/json")
                .content("{\"decision\":\"OPEN\"}")).andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/safety/tickets/" + first).with(asAdmin).contentType("application/json")
                .content("{\"decision\":\"DISMISSED\",\"note\":\"parle de sa sœur\",\"reactivate\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DISMISSED"));
        assertEquals("active", accountStatus(minor));
    }

    @Test
    void highPriorityTicketsSuspendAfterTwo() {
        long minor = account("USER").getId();
        for (int i = 0; i < 2; i++) {
            long peer = account("USER").getId();
            message(peer, minor, "TEXT", "t'es sexy");
            message(minor, peer, "TEXT", "je suis mineure");
        }
        assertEquals("suspended", accountStatus(minor));
    }

    @Test
    void weakSignalsAccumulateAcrossFamilies() {
        long member = account("USER").getId(), peer = account("USER").getId();
        message(member, peer, "TEXT", "je suis au lycée");
        message(member, peer, "TEXT", "mes parents veulent pas que je sorte");
        assertTrue(tickets.findBySubjectOrderByCreatedAtDesc(member).isEmpty());
        message(member, peer, "TEXT", "ma mère m'a confisqué mon téléphone");
        var list = tickets.findBySubjectOrderByCreatedAtDesc(member);
        assertEquals(1, list.size());
        assertEquals(SafetyTicket.Source.ACCUMULATED, list.get(0).getSource());
    }

    @Test
    void minorReportsCountOncePerReporterAndBioIsScanned() throws Exception {
        long subject = account("USER").getId();
        var reporter = account("USER");
        for (int i = 0; i < 2; i++)
            events.publishEvent(new SafetyEvents.Reported(reporter.getId(), subject, "Personne mineure"));
        events.publishEvent(new SafetyEvents.Reported(account("USER").getId(), subject, "spam"));
        var list = tickets.findBySubjectOrderByCreatedAtDesc(subject);
        assertEquals(1, list.size());
        assertEquals(SafetyTicket.Source.REPORT, list.get(0).getSource());

        long bio = account("USER").getId();
        events.publishEvent(new SafetyEvents.TextAuthored(bio, null, "16 ans, en 2nde au lycée", SafetyTicket.Source.BIO, null));
        list = tickets.findBySubjectOrderByCreatedAtDesc(bio);
        assertEquals(1, list.size());
        assertNull(list.get(0).getPeer());
    }
}

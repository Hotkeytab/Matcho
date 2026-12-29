package com.example.Matcho.safety;

import com.example.Matcho.Auth.Sessions;
import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.User.repository.UserRepository;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/**
 * Administration des tickets de sécurité, pour le futur site de modération. Réservé au rôle ADMIN par
 * la configuration HTTP de {@code /api/admin/**}.
 */
@RestController
@RequestMapping("/api/admin/safety")
public class SafetyAdminController {
    private static final Logger audit = LoggerFactory.getLogger("matcho.audit");

    /**
     * Décision de modération.
     *
     * @param decision CONFIRMED (mineur confirmé, le compte reste suspendu) ou DISMISSED (fausse alerte)
     * @param note commentaire interne facultatif, 500 caractères au plus
     * @param reactivate avec DISMISSED, réactive le compte s'il était suspendu
     */
    public record Decision(SafetyTicket.Status decision, String note, Boolean reactivate) {}

    private final SafetyTickets tickets;
    private final UserRepository users;
    private final CurrentUser current;
    private final Sessions sessions;
    private final ApplicationEventPublisher events;

    SafetyAdminController(SafetyTickets tickets, UserRepository users, CurrentUser current, Sessions sessions,
                          ApplicationEventPublisher events) {
        this.tickets = tickets;
        this.users = users;
        this.current = current;
        this.sessions = sessions;
        this.events = events;
    }

    /**
     * Tickets les plus récents en premier, 50 par page.
     *
     * @param status OPEN, CONFIRMED, DISMISSED ou ALL
     * @param page numéro de page à partir de zéro
     * @return résumés sans extrait
     */
    @GetMapping("/tickets")
    public List<SafetyTicket.Summary> list(@RequestParam(defaultValue = "OPEN") String status,
                                           @RequestParam(defaultValue = "0") int page) {
        if (page < 0 || page > Integer.MAX_VALUE / 50) throw new ResponseStatusException(BAD_REQUEST);
        var request = PageRequest.of(page, 50);
        if ("ALL".equalsIgnoreCase(status))
            return tickets.findAllByOrderByCreatedAtDesc(request).stream().map(SafetyTicket::summary).toList();
        SafetyTicket.Status parsed;
        try {
            parsed = SafetyTicket.Status.valueOf(status.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(BAD_REQUEST);
        }
        return tickets.findByStatusOrderByCreatedAtDesc(parsed, request).stream().map(SafetyTicket::summary).toList();
    }

    /** @return ticket avec son extrait de conversation, ou 404 */
    @GetMapping("/tickets/{id}")
    public SafetyTicket.Detail detail(Principal principal, @PathVariable long id) {
        var ticket = tickets.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        audit.info("safety view actor={} ticket={}", current.id(principal), id);
        return ticket.detail();
    }

    /** @return tickets d'un membre, du plus récent au plus ancien */
    @GetMapping("/users/{id}/tickets")
    public List<SafetyTicket.Summary> byUser(@PathVariable long id) {
        return tickets.findBySubjectOrderByCreatedAtDesc(id).stream().map(SafetyTicket::summary).toList();
    }

    /**
     * Tranche un ticket. CONFIRMED suspend le compte s'il ne l'était pas ; DISMISSED avec reactivate le
     * réactive. Retourne le ticket mis à jour.
     */
    @PutMapping("/tickets/{id}")
    @Transactional
    public SafetyTicket.Summary decide(Principal principal, @PathVariable long id, @RequestBody Decision body) {
        if (body.decision() == null || body.decision() == SafetyTicket.Status.OPEN
                || (body.note() != null && body.note().length() > 500))
            throw new ResponseStatusException(BAD_REQUEST);
        long actor = current.id(principal);
        var ticket = tickets.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        var subject = users.findById(ticket.getSubject()).orElse(null);
        ticket.decide(body.decision(), actor, body.note(), Instant.now());
        if (subject != null && subject.getRole() != null && "USER".equals(subject.getRole().getName())) {
            if (body.decision() == SafetyTicket.Status.CONFIRMED && "active".equalsIgnoreCase(subject.getStatus())) {
                subject.setStatus("suspended");
                sessions.revokeAll(subject.getUsername());
                events.publishEvent(new SafetyEvents.Suspended(subject.getId()));
            } else if (body.decision() == SafetyTicket.Status.DISMISSED && Boolean.TRUE.equals(body.reactivate())
                    && "suspended".equalsIgnoreCase(subject.getStatus())) {
                subject.setStatus("active");
            }
        }
        audit.info("safety decision actor={} ticket={} decision={} reactivate={}", actor, id, body.decision(),
                Boolean.TRUE.equals(body.reactivate()));
        return ticket.summary();
    }
}

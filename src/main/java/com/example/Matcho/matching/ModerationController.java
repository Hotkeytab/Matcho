package com.example.Matcho.matching;

import com.example.Matcho.Auth.Sessions;
import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.User.repository.UserRepository;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Traite les signalements hors appel et les décisions de suspension réservées aux administrateurs. */
@RestController
@RequestMapping("/api")
public class ModerationController {
    /** Motif de signalement hors appel, limité à 255 caractères. */
    public record Reason(String reason) {}
    /** Vue administrative du signalement avec les deux identifiants de compte. */
    public record Report(Long id, Long reporter, Long subject, String reason, Instant createdAt) {}
    /** État de suspension demandé et justification obligatoire. */
    public record Decision(Boolean suspended, String reason) {}
    private final Incidents incidents;
    private final CurrentUser current;
    private final UserRepository users;
    private final MatchingService matches;
    private final Sessions sessions;
    private final org.springframework.context.ApplicationEventPublisher events;
    private static final org.slf4j.Logger audit = org.slf4j.LoggerFactory.getLogger("matcho.audit");

    ModerationController(Incidents incidents, CurrentUser current, UserRepository users,
                         MatchingService matches, Sessions sessions,
                         org.springframework.context.ApplicationEventPublisher events) {
        this.events = events;
        this.incidents = incidents;
        this.current = current;
        this.users = users;
        this.matches = matches;
        this.sessions = sessions;
    }

    /** Refuse un motif vide ou dépassant la capacité de stockage de 255 caractères. */
    private void validate(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 255) throw new ResponseStatusException(BAD_REQUEST);
    }

    /**
     * Enregistre le signalement sans modifier les contacts ni les blocages. Retourne 204.
     *
     * @param principal identité authentifiée par Spring Security
     * @param peer identifiant de l’autre compte
     * @param body motif du signalement
     */
    @PostMapping("/moderation/{peer}/reports")
    @ResponseStatus(NO_CONTENT)
    public void report(Principal principal, @PathVariable long peer, @RequestBody Reason body) {
        long id = current.id(principal);
        validate(body.reason());
        if (id == peer || !users.existsById(peer)) throw new ResponseStatusException(BAD_REQUEST);
        incidents.save(new Incident(id, peer, body.reason()));
        matches.exclude(id, peer);
        events.publishEvent(new com.example.Matcho.safety.SafetyEvents.Reported(id, peer, body.reason()));
        audit.info("report account={} subject={}", id, peer);
    }

    /**
     * Administrateur. Retourne 50 signalements par page, les plus récents en premier.
     *
     * @param page numéro de page à partir de zéro
     * @return page des signalements les plus récents
     */
    @GetMapping("/admin/reports")
    public List<Report> reports(@RequestParam(defaultValue = "0") int page) {
        if (page < 0 || page > Integer.MAX_VALUE / 50) throw new ResponseStatusException(BAD_REQUEST);
        return incidents.findAll(PageRequest.of(page, 50, Sort.by("createdAt").descending()))
                .map(Incident::view).getContent();
    }

    /**
     * Administrateur. ID, état suspended et motif obligatoires. Suspend ou réactive un membre, retourne 204.
     *
     * @param principal identité authentifiée par Spring Security
     * @param id identifiant du compte concerné
     * @param body décision de suspension ou de réactivation et motif
     */
    @PutMapping("/admin/users/{id}/suspension")
    @ResponseStatus(NO_CONTENT)
    @Transactional
    public void decide(Principal principal, @PathVariable long id, @RequestBody Decision body) {
        validate(body.reason());
        if (body.suspended() == null) throw new ResponseStatusException(BAD_REQUEST);
        long actor = current.id(principal);
        var subject = users.findById(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        if (actor == id || !"USER".equals(subject.getRole().getName())) throw new ResponseStatusException(FORBIDDEN);
        subject.setStatus(body.suspended() ? "suspended" : "active");
        sessions.revokeAll(subject.getUsername());
        matches.leave(id);
        audit.info("moderation actor={} subject={} suspended={}", actor, id, body.suspended());
    }

    /** Suspension automatique par la détection « Présumé mineur » : la rencontre en cours est quittée. */
    @org.springframework.context.event.EventListener
    void on(com.example.Matcho.safety.SafetyEvents.Suspended event) {
        matches.leave(event.account());
    }
}

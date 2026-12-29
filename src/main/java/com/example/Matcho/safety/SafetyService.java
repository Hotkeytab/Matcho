package com.example.Matcho.safety;

import com.example.Matcho.Auth.Sessions;
import com.example.Matcho.User.repository.UserRepository;
import com.example.Matcho.messages.DirectMessage;
import com.example.Matcho.messages.MessageRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Détection « Présumé mineur ». Analyse les textes après leur enregistrement, sans retarder l'envoi
 * ni prévenir l'auteur. Un indice fort ouvre un ticket ; des indices faibles répétés aussi. Les mots
 * sexuels seuls ne créent rien : à côté d'un indice de minorité, ils passent le ticket en priorité haute.
 * Le compte est suspendu après {@code matcho.safety.suspend-after} tickets non rejetés en 30 jours, ou
 * {@code matcho.safety.suspend-after-high} si l'un est en priorité haute.
 */
@Service
public class SafetyService {
    private static final Logger audit = LoggerFactory.getLogger("matcho.audit");
    private static final Logger log = LoggerFactory.getLogger(SafetyService.class);
    private static final int EXCERPT = 10;
    private static final Duration WINDOW = Duration.ofDays(30);
    private static final Duration WEAK_WINDOW = Duration.ofDays(7);
    private static final Duration MERGE_WINDOW = Duration.ofHours(24);

    private final SafetyTickets tickets;
    private final WeakSignals weak;
    private final MessageRepository messages;
    private final UserRepository users;
    private final Sessions sessions;
    private final ApplicationEventPublisher events;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final ThreadPoolExecutor worker;
    private final int suspendAfter, suspendAfterHigh, weakThreshold;

    SafetyService(SafetyTickets tickets, WeakSignals weak, MessageRepository messages, UserRepository users,
                  Sessions sessions, ApplicationEventPublisher events, ObjectMapper json,
                  PlatformTransactionManager transactions,
                  @Value("${matcho.safety.async:true}") boolean async,
                  @Value("${matcho.safety.suspend-after:3}") int suspendAfter,
                  @Value("${matcho.safety.suspend-after-high:2}") int suspendAfterHigh,
                  @Value("${matcho.safety.weak-threshold:8}") int weakThreshold) {
        this.tickets = tickets;
        this.weak = weak;
        this.messages = messages;
        this.users = users;
        this.sessions = sessions;
        this.events = events;
        this.json = json;
        this.tx = new TransactionTemplate(transactions);
        this.clock = Clock.systemUTC();
        this.suspendAfter = suspendAfter;
        this.suspendAfterHigh = suspendAfterHigh;
        this.weakThreshold = weakThreshold;
        // File bornée : une rafale d'analyses ne doit jamais bloquer la messagerie.
        this.worker = async ? new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(2000),
                r -> { Thread t = new Thread(r, "matcho-safety"); t.setDaemon(true); return t; },
                (r, ex) -> log.warn("analyse de sécurité ignorée : file pleine")) : null;
    }

    // --- Entrées ---------------------------------------------------------------------------------

    @TransactionalEventListener(fallbackExecution = true)
    void on(SafetyEvents.TextAuthored event) {
        run(() -> scan(event));
    }

    @TransactionalEventListener(fallbackExecution = true)
    void on(SafetyEvents.Reported event) {
        if (SafetyEvents.minorReason(event.reason())) run(() -> report(event.reporter(), event.subject(), event.reason()));
    }

    private void run(Runnable job) {
        Runnable safe = () -> {
            try {
                tx.executeWithoutResult(status -> job.run());
            } catch (RuntimeException e) {
                // Une panne de l'analyse ne doit pas faire échouer l'envoi ni le signalement.
                log.warn("analyse de sécurité en échec : {}", e.getClass().getSimpleName());
            }
        };
        if (worker == null) safe.run(); else worker.execute(safe);
    }

    // --- Analyse ---------------------------------------------------------------------------------

    void scan(SafetyEvents.TextAuthored e) {
        String text = e.text();
        if (text == null || text.isBlank()) return;
        boolean conversation = e.peer() != null && (e.source() == SafetyTicket.Source.MESSAGE
                || e.source() == SafetyTicket.Source.EDIT);
        MinorSignals.Finding f = e.source() == SafetyTicket.Source.BIO
                ? MinorSignals.analyzeProfile(text) : MinorSignals.analyze(text);
        List<DirectMessage> recent = null;
        if (f.score() == 0 && conversation && text.strip().length() <= 30) {
            // Réponse courte possible à « tu as quel âge ? » : on relit le dernier message de l'autre.
            recent = recent(e.author(), e.peer());
            String previous = recent.stream()
                    .filter(m -> m.getSender() == e.peer() && (e.messageId() == null || m.getId() < e.messageId()))
                    .filter(m -> "TEXT".equals(m.getKind()))
                    .map(DirectMessage::getBody).findFirst().orElse(null);
            if (previous != null) f = MinorSignals.analyze(text, previous);
        }
        if (f.score() == 0) return;
        if (conversation && recent == null) recent = recent(e.author(), e.peer());

        boolean sexual = MinorSignals.sexual(text) || (recent != null && recent.stream()
                .anyMatch(m -> "TEXT".equals(m.getKind()) && MinorSignals.sexual(m.getBody())));
        String excerpt = conversation ? excerpt(recent) : single(e.author(), e.source(), text);
        Instant now = clock.instant();

        if (f.strong()) {
            open(e.author(), e.peer(), null, e.source(), f.score(), f.statedAge(), String.join(", ", f.labels()),
                    sexual, excerpt, now);
            return;
        }
        // Indice faible : cumul sur 7 jours, avec au moins deux familles d'indices différentes.
        weak.save(new WeakSignal(e.author(), e.peer(), f.score(), String.join(", ", f.labels()), now));
        var signals = weak.recent(e.author(), now.minus(WEAK_WINDOW));
        int total = signals.stream().mapToInt(WeakSignal::score).sum();
        Set<String> families = new LinkedHashSet<>();
        signals.forEach(s -> families.addAll(List.of(s.terms().split(", "))));
        if (total >= weakThreshold && families.size() >= 2) {
            weak.consume(e.author());
            open(e.author(), e.peer(), null, SafetyTicket.Source.ACCUMULATED, total, null,
                    String.join(", ", families), sexual, excerpt, now);
        }
    }

    void report(long reporter, long subject, String reason) {
        if (tickets.existsBySubjectAndReporterAndStatus(subject, reporter, SafetyTicket.Status.OPEN)) return;
        if (!users.existsById(subject)) return;
        var recent = recent(subject, reporter);
        int score = 0;
        Integer age = null;
        Set<String> terms = new LinkedHashSet<>();
        terms.add("signalé par un membre");
        boolean sexual = false;
        for (DirectMessage m : recent) {
            if (!"TEXT".equals(m.getKind())) continue;
            sexual |= MinorSignals.sexual(m.getBody());
            if (m.getSender() != subject) continue;
            var f = MinorSignals.analyze(m.getBody());
            score = Math.max(score, f.score());
            if (f.statedAge() != null) age = f.statedAge();
            terms.addAll(f.labels());
        }
        open(subject, reporter, reporter, SafetyTicket.Source.REPORT, score, age, String.join(", ", terms),
                sexual, recent.isEmpty() ? null : excerpt(recent), clock.instant());
    }

    private void open(long subject, Long peer, Long reporter, SafetyTicket.Source source, int score, Integer age,
                      String terms, boolean high, String excerpt, Instant now) {
        var user = users.findById(subject).orElse(null);
        if (user == null || user.getRole() == null || !"USER".equals(user.getRole().getName())) return;
        SafetyTicket ticket = null;
        if (source != SafetyTicket.Source.REPORT) {
            // Même conversation, ticket encore ouvert depuis moins de 24 h : on complète au lieu de dupliquer.
            ticket = tickets.findBySubjectOrderByCreatedAtDesc(subject).stream()
                    .filter(t -> t.getStatus() == SafetyTicket.Status.OPEN && t.getSource() != SafetyTicket.Source.REPORT
                            && Objects.equals(t.getPeer(), peer) && t.getCreatedAt().isAfter(now.minus(MERGE_WINDOW)))
                    .findFirst().orElse(null);
        }
        boolean created = ticket == null;
        if (created) ticket = new SafetyTicket(subject, peer, reporter, source, now);
        boolean wasHigh = !created && ticket.getSeverity() == SafetyTicket.Severity.HIGH;
        ticket.merge(score, age, terms, high, excerpt, now);
        ticket = tickets.save(ticket);
        if (created) audit.info("safety ticket={} kind=PRESUMED_MINOR subject={} source={} severity={}",
                ticket.getId(), subject, source, ticket.getSeverity());
        if (created || (!wasHigh && ticket.getSeverity() == SafetyTicket.Severity.HIGH)) maybeSuspend(subject, ticket, now);
    }

    private void maybeSuspend(long subject, SafetyTicket latest, Instant now) {
        var counting = tickets.counting(subject, now.minus(WINDOW));
        boolean high = counting.stream().anyMatch(t -> t.getSeverity() == SafetyTicket.Severity.HIGH);
        if (counting.size() < suspendAfter && !(high && counting.size() >= suspendAfterHigh)) return;
        var user = users.findById(subject).orElse(null);
        if (user == null || !"active".equalsIgnoreCase(user.getStatus())) return;
        user.setStatus("suspended");
        users.save(user);
        latest.markAutoSuspended();
        tickets.save(latest);
        sessions.revokeAll(user.getUsername());
        events.publishEvent(new SafetyEvents.Suspended(subject));
        audit.info("safety auto-suspension subject={} tickets={} high={}", subject, counting.size(), high);
    }

    // --- Extrait ---------------------------------------------------------------------------------

    private List<DirectMessage> recent(long a, long b) {
        return messages.between(a, b, PageRequest.of(0, EXCERPT));
    }

    /** Extrait des derniers messages, du plus ancien au plus récent, médias remplacés par un libellé. */
    private String excerpt(List<DirectMessage> recent) {
        var lines = new ArrayList<Map<String, Object>>();
        for (int i = recent.size() - 1; i >= 0; i--) {
            DirectMessage m = recent.get(i);
            var line = new LinkedHashMap<String, Object>();
            line.put("id", m.getId());
            line.put("from", m.getSender());
            line.put("at", m.getSentAt() == null ? null : m.getSentAt().toString());
            line.put("kind", m.getKind());
            line.put("text", label(m));
            lines.add(line);
        }
        return write(lines);
    }

    private String single(long author, SafetyTicket.Source source, String text) {
        var line = new LinkedHashMap<String, Object>();
        line.put("from", author);
        line.put("at", clock.instant().toString());
        line.put("kind", source.name());
        line.put("text", cut(text));
        return write(List.of(line));
    }

    private static String label(DirectMessage m) {
        if (m.getWithdrawnAt() != null) return "[message retiré]";
        return switch (m.getKind()) {
            case "TEXT" -> cut(m.getBody());
            case "PHOTO" -> "[photo]";
            case "ONCE" -> "[photo éphémère]";
            case "GIF" -> "[gif]";
            case "VOICE" -> "[vocal]";
            default -> "[" + m.getKind().toLowerCase(java.util.Locale.ROOT) + "]";
        };
    }

    private static String cut(String s) { return s == null ? "" : s.length() > 2000 ? s.substring(0, 2000) : s; }

    private String write(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (Exception e) {
            return null;
        }
    }

    // --- Purge -----------------------------------------------------------------------------------

    /** Chaque nuit : extraits effacés 90 jours après la décision, indices faibles après 7 jours. */
    @Scheduled(cron = "${matcho.safety.purge-cron:0 30 3 * * *}")
    void purge() {
        Instant now = clock.instant();
        tx.executeWithoutResult(s -> {
            int excerpts = tickets.purgeExcerpts(now.minus(Duration.ofDays(90)));
            weak.purge(now.minus(WEAK_WINDOW));
            if (excerpts > 0) audit.info("safety purge excerpts={}", excerpts);
        });
    }
}

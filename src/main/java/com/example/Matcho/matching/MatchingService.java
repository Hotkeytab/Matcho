package com.example.Matcho.matching;

import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/**
 * Coordonne les recherches et les appels sur une seule instance. Les changements de présence, de
 * partenaire et de file sont protégés par le même verrou.
 */
@Service
public class MatchingService {
    /**
     * Vue d’un participant. Les deux pairs partagent la salle et seul l’initiateur prépare l’offre
     * WebRTC.
     */
    public record Match(UUID room, long peer, boolean initiator, boolean voice) {
        /** Rencontre ou appel vidéo. */
        public Match(UUID room, long peer, boolean initiator) { this(room, peer, initiator, false); }
    }

    /**
     * Données éphémères de négociation ou de texte destinées uniquement au partenaire de la salle
     * active.
     */
    public record Signal(Kind kind, String data) {}
    /** Chaque valeur indique comment interpréter les données du signal privé. */
    public enum Kind {
        /** Offre SDP de l’initiateur. */
        OFFER,
        /** Réponse SDP du partenaire. */
        ANSWER,
        /** Candidat réseau de la négociation WebRTC. */
        ICE,
        CAPTURE,
        /** Caméra allumée (« on ») ou éteinte (« off ») pendant un appel entre amis. */
        CAMERA,
        /** Texte éphémère limité à la salle active. */
        TEXT
    }

    /** Notification privée. La rencontre et le signal sont renseignés selon le type de l’événement. */
    public record Event(String type, UUID room, Match match, Signal signal) {}

    /** Transport privé appelé sous le verrou du moteur de rencontres. */
    public interface Channel {
        /**
         * Place l’événement en file sans attendre le réseau. Retourne faux si le transport ne peut pas
         * l’accepter.
         *
         * @param event événement à traiter
         * @return vrai si la mise en file a été acceptée
         */
        boolean offer(Event event);
    }

    private final Map<Long, Instant> presence = new LinkedHashMap<>();
    private final Map<Long, Match> calls = new HashMap<>();
    private final Map<Long, List<Signal>> inbox = new HashMap<>();
    private final Map<Long, Channel> channels = new HashMap<>();
    private final Map<Long, SearchProfile> waiting = new HashMap<>();
    private final Map<Long, Long> previous = new HashMap<>();
    private final Set<Long> reporting = new HashSet<>();
    private final Incidents incidents;
    private final MatchDirectory directory;
    private final Duration timeout;
    private final Clock clock;
    private org.springframework.context.ApplicationEventPublisher events = event -> {};

    /** Publication des textes et signalements vers la détection « Présumé mineur ». */
    @Autowired
    void setEvents(org.springframework.context.ApplicationEventPublisher events) { this.events = events; }

    @Autowired
    MatchingService(Incidents incidents, @Value("${matcho.timeout-seconds:60}") int timeout, MatchDirectory directory) {
        this(incidents, timeout, Clock.systemUTC(), directory);
    }

    MatchingService(Incidents incidents, int timeout, Clock clock, MatchDirectory directory) {
        this.directory = directory;
        this.incidents = incidents;
        this.timeout = Duration.ofSeconds(timeout);
        this.clock = clock;
    }

    /**
     * Autorise la consultation de la photo pendant la rencontre active uniquement.
     *
     * @param id identifiant du compte
     * @param peer identifiant de l’autre membre
     * @return vrai pour les deux membres de la rencontre en cours
     */
    public synchronized boolean paired(long id,long peer) {
        expire();
        return calls.containsKey(id) && calls.get(id).peer()==peer;
    }

    synchronized boolean busy(long id) {
        expire();
        return presence.containsKey(id) || reporting.contains(id);
    }

    synchronized Optional<Long> peerInRoom(long id, UUID room) {
        expire();
        Match match = calls.get(id);
        return match != null && match.room().equals(room) ? Optional.of(match.peer()) : Optional.empty();
    }

    synchronized Match active(long id) {
        expire();
        var match=calls.get(id);
        if (match==null) throw new ResponseStatusException(NOT_FOUND);
        touch(id);
        return match;
    }

    /**
     * Crée les deux vues de la même salle sans passer par le tirage aléatoire.
     *
     * @param caller identifiant de l’appelant
     * @param recipient identifiant du destinataire
     * @param voice vrai pour un appel vocal
     * @return vue de la salle pour le destinataire
     */
    Match direct(long caller,long recipient,boolean voice) {
        Match result;
        synchronized (this) {
            if (caller==recipient || busy(caller) || busy(recipient)) throw new ResponseStatusException(CONFLICT);
            UUID room=UUID.randomUUID();
            touch(caller);
            touch(recipient);
            start(caller,new Match(room,recipient,true,voice));
            result=new Match(room,caller,false,voice);
            start(recipient,result);
        }
        remember(recipient,result,true);
        return result;
    }

    /**
     * Rattache une salle existante au canal privé, puis livre les signaux HTTP déjà reçus.
     *
     * @param id identifiant du compte
     * @param room UUID de la salle
     * @param channel canal WebSocket de ce participant
     */
    synchronized void attach(long id,UUID room,Channel channel) {
        var match=current(id,room);
        if (channels.containsKey(id) && channels.get(id)!=channel) throw new ResponseStatusException(CONFLICT);
        channels.put(id,channel);
        notify(id,new Event("MATCHED",room,match,null));
        var pending=inbox.get(id);
        if (pending!=null) {
            while (!pending.isEmpty() && channel.offer(new Event("SIGNAL",room,null,pending.get(0))))
                pending.remove(0);
            if (pending.isEmpty()) inbox.remove(id);
            else throw new ResponseStatusException(TOO_MANY_REQUESTS);
        }
    }

    /**
     * Annule uniquement une recherche en attente lorsque les préférences changent.
     *
     * @param id identifiant du compte
     */
    public synchronized void stopWaiting(long id) {
        if (waiting.containsKey(id)) leave(id);
    }

    /**
     * Replace le membre en fin de liste pour conserver l’ordre des dernières activités utilisé par le
     * nettoyage.
     */
    private void touch(long id) {
        presence.remove(id);
        presence.put(id, clock.instant());
    }

    /**
     * Parcourt les présences de la plus ancienne à la plus récente. L’inactivité d’un seul participant
     * termine toute la rencontre.
     */
    @Scheduled(fixedDelayString = "${matcho.cleanup-ms:5000}")
    public synchronized void expire() {
        Instant cutoff = clock.instant().minus(timeout);
        while (!presence.isEmpty()) {
            var oldest = presence.entrySet().iterator().next();
            if (oldest.getValue().isAfter(cutoff)) break;
            leave(oldest.getKey());
        }
    }

    /**
     * Démarre ou consulte une recherche HTTP. Un résultat vide indique que le membre attend encore.
     *
     * @param id identifiant du compte concerné
     * @return rencontre disponible ou résultat vide en attente
     */
    public Optional<Match> join(long id) {
        return join(id, null);
    }

    /**
     * Associe un canal facultatif à la recherche. Charge les exclusions hors verrou puis revérifie la
     * présence pour éviter une double inscription concurrente.
     *
     * @param id identifiant du compte concerné
     * @param channel canal de la connexion concernée
     * @return rencontre disponible ou résultat vide en attente
     */
    public Optional<Match> join(long id, Channel channel) {
        synchronized (this) {
            expire();
            if (reporting.contains(id)) throw new ResponseStatusException(CONFLICT);
            if (presence.containsKey(id)) return resume(id, channel);
        }
        SearchProfile profile = directory.lookup(id, incidents.excluded(id));
        Optional<Match> result;
        synchronized (this) {
            expire();
            if (reporting.contains(id)) throw new ResponseStatusException(CONFLICT);
            if (presence.containsKey(id)) return resume(id, channel);
            if (channel != null) channels.put(id, channel);
            result = pair(id, profile);
        }
        result.ifPresent(match -> remember(id, match, false));
        return result;
    }

    /**
     * Actualise la présence sans changer de salle. Refuse avec 409 le remplacement du canal actif par
     * une autre connexion.
     */
    private Optional<Match> resume(long id, Channel channel) {
        if (channel != null && channels.get(id) != channel) throw new ResponseStatusException(CONFLICT);
        touch(id);
        return Optional.ofNullable(calls.get(id));
    }

    /**
     * Sélectionne uniformément un partenaire admissible en un passage par échantillonnage réservoir.
     * Exclut les signalements et le dernier partenaire mémorisé. Sans candidat, inscrit le demandeur en
     * attente.
     */
    private Optional<Match> pair(long id, SearchProfile profile) {
        touch(id);
        Long peer = null;
        int eligible = 0;
        for (var candidate : waiting.entrySet()) {
            long other = candidate.getKey();
            if (!profile.accepts(other, candidate.getValue()) || !candidate.getValue().accepts(id, profile)
                    || Objects.equals(previous.get(id), other) || Objects.equals(previous.get(other), id)) continue;
            if (java.util.concurrent.ThreadLocalRandom.current().nextInt(++eligible) == 0) peer = other;
        }
        if (peer == null) {
            waiting.put(id, profile);
            notify(id, new Event("WAITING", null, null, null));
        } else {
            waiting.remove(peer);
            UUID room = UUID.randomUUID();
            start(id, new Match(room, peer, true));
            start(peer, new Match(room, id, false));
        }
        return Optional.ofNullable(calls.get(id));
    }

    /** Enregistre la paire hors verrou afin de ne pas bloquer les autres signaux sur une écriture SQL. */
    private void remember(long id, Match match, boolean direct) {
        try {
            directory.record(id, match.peer(), match.room(), clock.instant(), direct);
        } catch (RuntimeException failure) {
            synchronized (this) {
                if (match.equals(calls.get(id))) leave(id);
            }
            throw failure;
        }
    }

    /** Enregistre la vue de la rencontre pour un participant et lui adresse l’événement MATCHED. */
    private void start(long id, Match match) {
        calls.put(id, match);
        notify(id, new Event("MATCHED", match.room(), match, null));
    }

    /**
     * Propose un événement au canal du membre s’il est connecté. Les événements d’état ne sont pas
     * conservés pour une lecture ultérieure.
     */
    private void notify(long id, Event event) {
        Channel channel = channels.get(id);
        if (channel != null) channel.offer(event);
    }

    /**
     * Ferme la rencontre de la paire signalée et retire les recherches qui auraient mémorisé des
     * exclusions obsolètes.
     *
     * @param id identifiant du compte concerné
     * @param peer identifiant de l’autre compte
     */
    public synchronized void exclude(long id, long peer) {
        Match call = calls.get(id);
        if (call != null && call.peer() == peer) leave(id);
        if (waiting.containsKey(id)) leave(id);
        if (waiting.containsKey(peer)) leave(peer);
    }

    /**
     * Ignore la fermeture tardive d’un ancien canal afin de préserver la connexion qui l’a remplacé.
     *
     * @param id identifiant du compte concerné
     * @param channel canal de la connexion concernée
     */
    public synchronized void disconnect(long id, Channel channel) {
        if (channels.get(id) == channel) leave(id);
    }

    /**
     * Prolonge la présence du canal actif après nettoyage. Un canal périmé ou différent reçoit un
     * conflit 409.
     *
     * @param id identifiant du compte concerné
     * @param channel canal de la connexion concernée
     */
    public synchronized void heartbeat(long id, Channel channel) {
        expire();
        if (channels.get(id) != channel) throw new ResponseStatusException(CONFLICT);
        touch(id);
    }

    /**
     * Retire le demandeur de la file ou libère les deux participants. Un second départ ne recrée aucun
     * état.
     *
     * @param id identifiant du compte concerné
     */
    public synchronized void leave(long id) {
        Match match = calls.get(id);
        clear(id, match);
        if (match != null) clear(match.peer(), match);
    }

    /** Émet ENDED puis retire les données locales du membre, notamment les signaux privés non lus. */
    private void clear(long id, Match match) {
        notify(id, new Event("ENDED", match == null ? null : match.room(), null, null));
        channels.remove(id);
        presence.remove(id);
        calls.remove(id);
        waiting.remove(id);
        inbox.remove(id);
        previous.remove(id);
    }

    /**
     * Vérifie que la salle correspond encore à la rencontre du demandeur. Un UUID périmé entraîne 409
     * avant toute transmission.
     */
    private Match current(long id, UUID room) {
        expire();
        Match match = calls.get(id);
        if (match == null || !match.room().equals(room)) throw new ResponseStatusException(CONFLICT);
        touch(id);
        return match;
    }

    /**
     * Termine la salle fournie et relance immédiatement la recherche pour le demandeur. Revérifie la
     * salle après lecture des exclusions afin qu’un ancien swipe ne ferme pas la nouvelle rencontre.
     *
     * @param id identifiant du compte concerné
     * @param room UUID de la rencontre en cours
     * @return nouvelle rencontre disponible ou résultat vide en attente
     */
    public Optional<Match> next(long id, UUID room) {
        synchronized (this) {
            current(id, room);
        }
        SearchProfile profile = directory.lookup(id, incidents.excluded(id));
        Optional<Match> result;
        synchronized (this) {
            Match old = current(id, room);
            clear(old.peer(), old);
            calls.remove(id);
            inbox.remove(id);
            previous.put(id, old.peer());
            notify(id, new Event("ENDED", room, null, null));
            result = pair(id, profile);
        }
        result.ifPresent(match -> remember(id, match, false));
        return result;
    }

    /**
     * Valide le motif et déduit la personne signalée de la salle. Les deux participants restent hors
     * file pendant la sauvegarde, sans bloquer les autres recherches.
     *
     * @param id identifiant du compte concerné
     * @param room UUID de la rencontre en cours
     * @param reason motif du signalement, de 1 à 255 caractères
     */
    public void report(long id, UUID room, String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 255)
            throw new ResponseStatusException(BAD_REQUEST);
        long peer;
        synchronized (this) {
            peer = current(id, room).peer();
            reporting.add(id);
            reporting.add(peer);
            leave(id);
        }
        try {
            incidents.save(new Incident(id, peer, reason));
            events.publishEvent(new com.example.Matcho.safety.SafetyEvents.Reported(id, peer, reason));
        } finally {
            synchronized (this) {
                reporting.remove(id);
                reporting.remove(peer);
            }
        }
    }

    /**
     * Transmet au partenaire de la salle vérifiée. Le texte est limité à 2 000 caractères et les autres
     * données à 32 768. Une file saturée entraîne 429.
     *
     * @param id identifiant du compte concerné
     * @param room UUID de la rencontre en cours
     * @param signal type et contenu du signal destiné à l’autre participant
     */
    public synchronized void send(long id, UUID room, Signal signal) {
        long peer = current(id, room).peer();
        if (signal == null || signal.kind() == null || signal.data() == null || signal.data().isBlank()
                || signal.data().length() > (signal.kind() == Kind.TEXT ? 2000 : 32768))
            throw new ResponseStatusException(BAD_REQUEST);
        if (signal.kind() == Kind.CAPTURE && !"1".equals(signal.data()))
            throw new ResponseStatusException(BAD_REQUEST);
        if (signal.kind() == Kind.CAMERA && !"on".equals(signal.data()) && !"off".equals(signal.data()))
            throw new ResponseStatusException(BAD_REQUEST);
        if (signal.kind() == Kind.TEXT) {
            signal = new Signal(Kind.TEXT, com.example.Matcho.messages.MessageController.cleanText(signal.data()));
            events.publishEvent(new com.example.Matcho.safety.SafetyEvents.TextAuthored(id, peer, signal.data(),
                    com.example.Matcho.safety.SafetyTicket.Source.VIDEO_TEXT, null));
        }
        Channel channel = channels.get(peer);
        if (channel != null) {
            if (!channel.offer(new Event("SIGNAL", room, null, signal)))
                throw new ResponseStatusException(TOO_MANY_REQUESTS);
            return;
        }
        var pending = inbox.computeIfAbsent(peer, ignored -> new ArrayList<>());
        if (pending.size() >= 64) throw new ResponseStatusException(TOO_MANY_REQUESTS);
        pending.add(signal);
    }

    /**
     * Retourne les signaux HTTP du demandeur puis vide sa file en une opération. Une nouvelle lecture
     * sans envoi retourne une liste vide.
     *
     * @param id identifiant du compte concerné
     * @param room UUID de la rencontre en cours
     * @return signaux retirés de la file du participant
     */
    public synchronized List<Signal> receive(long id, UUID room) {
        current(id, room);
        return Optional.ofNullable(inbox.remove(id)).orElseGet(List::of);
    }
}

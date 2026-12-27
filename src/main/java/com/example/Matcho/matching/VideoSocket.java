package com.example.Matcho.matching;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.Auth.LiveConnections;
import com.example.Matcho.Config.Security.RateLimits;
import com.example.Matcho.Auth.Sessions;
import static com.example.Matcho.Config.Security.RateLimits.Action.*;
import com.example.Matcho.Utils.JwtUtil;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.server.ResponseStatusException;

/**
 * Canal WebSocket privé des rencontres. Chaque client dispose d’une file bornée et d’un seul rédacteur
 * actif.
 */
@Component
public class VideoSocket extends TextWebSocketHandler {
    /**
     * Commande JSON du client. L’identité de l’émetteur provient uniquement du principal de la
     * connexion.
     */
    record Command(String type, UUID room, MatchingService.Signal signal, String reason, String refreshToken) {}
    private final MatchingService matches;
    private final CurrentUser users;
    private final LiveConnections live;
    private final ObjectMapper json;
    private final JwtUtil tokens;
    private final Executor writers;
    private final Sessions sessions;
    private final RateLimits limits;
    private final com.example.Matcho.social.Presence presence;
    private final Members members;

    /** MATCHED enrichi de la fiche publique du partenaire, pour l’afficher dès la connexion. */
    record Matched(String type, UUID room, MatchingService.Match match, Members.Card peer) {}

    /**
     * Relie le moteur de rencontres aux transports privés et aux contrôles de session.
     * @param matches moteur de rencontres
     * @param live registre des connexions révocables
     * @param users accès aux comptes actifs
     * @param json convertisseur JSON des trames
     * @param sessions service de sessions révocables
     * @param limits quotas par compte et opération
     * @param presence présence en ligne indépendante de la rencontre
     * @param tokens lecteur des jetons signés
     * @param writers pool des écritures réseau
     */
    public VideoSocket(MatchingService matches, LiveConnections live, CurrentUser users, ObjectMapper json,
                       Sessions sessions, RateLimits limits, JwtUtil tokens, com.example.Matcho.social.Presence presence,
                       Members members, @org.springframework.beans.factory.annotation.Qualifier("videoWriters") Executor writers) {
        this.members = members;
        this.matches = matches;
        this.users = users;
        this.live = live;
        this.json = json;
        this.tokens = tokens;
        this.presence = presence;
        this.sessions = sessions;
        this.limits = limits;
        this.writers = writers;
    }

    /**
     * Vérifie le titulaire et son accès vidéo, limite la taille des trames et rattache la connexion à la
     * génération du JWT.
     *
     * @param socket connexion WebSocket du participant
     * @throws IOException si le transport échoue
     */
    @Override
    public void afterConnectionEstablished(WebSocketSession socket) throws IOException {
        String auth = socket.getHandshakeHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (socket.getPrincipal() == null || auth == null || !auth.startsWith("Bearer ")) {
            socket.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        users.requireVideoAccess(socket.getPrincipal());
        long id = users.id(socket.getPrincipal());
        var claims = tokens.claims(auth.substring(7));
        socket.getAttributes().put("claims", claims);
        long expiry = claims.getExpiration().getTime();
        socket.setTextMessageSizeLimit(65536);
        Client client = new Client(socket, id, expiry);
        socket.getAttributes().put("client", client);
        bind(client,claims);
    }

    private record Renewed(String type, Sessions.Tokens tokens) {}

    /** Seule la socket qui présente son propre secret est rattachée à la nouvelle génération. */
    private void renew(Client client,String refresh) throws IOException {
        var socket=client.socket;
        var old=(io.jsonwebtoken.Claims)socket.getAttributes().get("claims");
        if (refresh==null || !refresh.startsWith(old.get("sid",String.class)+".")) {
            client.status("ERROR_401");
            return;
        }
        live.remove(socket);
        boolean attached=false;
        try {
            var pair=sessions.refresh(refresh);
            var claims=tokens.claims(pair.jwt());
            bind(client,claims);
            sessions.validate(claims);
            if (!socket.isOpen() || !client.queue.offer(new Renewed("REFRESHED",pair)) || !client.schedule()) return;
            attached=true;
        } finally {
            if (!attached) {
                live.remove(socket);
                matches.disconnect(client.id,client);
                socket.close(CloseStatus.POLICY_VIOLATION);
            }
        }
    }

    private void bind(Client client,io.jsonwebtoken.Claims claims) {
        WebSocketSession socket = client.socket;
        socket.getAttributes().put("claims",claims);
        client.expiry=claims.getExpiration().getTime();
        live.add(socket, claims, () -> {
            matches.disconnect(client.id, client);
            try { socket.close(CloseStatus.POLICY_VIOLATION); } catch (IOException ignored) {}
        });
    }

    /**
     * Commande JSON type, room, signal ou reason. Répond sur le canal privé par événement ou ERROR_nnn.
     *
     * @param socket connexion WebSocket du participant
     * @param message message reçu du client
     * @throws IOException si le transport échoue
     */
    @Override
    protected void handleTextMessage(WebSocketSession socket, TextMessage message) throws IOException {
        Client client = (Client) socket.getAttributes().get("client");
        if (client.expiry <= System.currentTimeMillis()) {
            socket.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        try {
            if (client.checkAt <= System.currentTimeMillis()) {
                try {
                    sessions.validate((io.jsonwebtoken.Claims) socket.getAttributes().get("claims"));
                } catch (ResponseStatusException denied) {
                    socket.close(CloseStatus.POLICY_VIOLATION);
                    return;
                }
                client.checkAt = System.currentTimeMillis() + 5000;
            }
            String key = "user:" + socket.getPrincipal().getName();
            limits.check(FRAME, key);
            presence.touch(client.id);
            Command cmd = json.readValue(message.getPayload(), Command.class);
            if (cmd == null || cmd.type() == null) throw new IllegalArgumentException();
            switch (cmd.type()) {
                case "JOIN", "NEXT" -> limits.check(SEARCH, key);
                case "SIGNAL" -> limits.check(cmd.signal() != null && (cmd.signal().kind() == MatchingService.Kind.TEXT
                        || cmd.signal().kind() == MatchingService.Kind.CAPTURE
                        || cmd.signal().kind() == MatchingService.Kind.CAMERA)
                        ? MESSAGE : SIGNAL, key);
                case "REPORT" -> limits.check(REPORT, key);
            }
            if ("JOIN".equals(cmd.type()) || "NEXT".equals(cmd.type()) || "ATTACH".equals(cmd.type()))
                users.requireVideoAccess(socket.getPrincipal());
            if ("ATTACH".equals(cmd.type())) {
                matches.attach(client.id,cmd.room(),client);
                return;
            }
            if ("REFRESH".equals(cmd.type())) {
                limits.check(REFRESH,key);
                renew(client,cmd.refreshToken());
                return;
            }
            if ("JOIN".equals(cmd.type())) {
                matches.join(client.id, client);
                return;
            }
            matches.heartbeat(client.id, client);
            switch (cmd.type()) {
                case "PING" -> client.status("PONG");
                case "NEXT" -> matches.next(client.id, cmd.room());
                case "LEAVE" -> matches.disconnect(client.id, client);
                case "SIGNAL" -> matches.send(client.id, cmd.room(), cmd.signal());
                case "REPORT" -> matches.report(client.id, cmd.room(), cmd.reason());
                default -> throw new IllegalArgumentException();
            }
        } catch (ResponseStatusException e) {
            client.status("ERROR_" + e.getStatusCode().value());
        } catch (com.fasterxml.jackson.core.JsonProcessingException | IllegalArgumentException e) {
            client.status("ERROR_400");
        }
    }

    /**
     * Détache le flux du registre des sessions puis libère la rencontre si ce canal est toujours actif.
     *
     * @param socket connexion WebSocket du participant
     * @param status motif de fermeture fourni par le transport
     */
    @Override
    public void afterConnectionClosed(WebSocketSession socket, CloseStatus status) {
        live.remove(socket);
        var client = (Client) socket.getAttributes().get("client");
        if (client != null) matches.disconnect(client.id, client);
    }

    /**
     * Ajoute la fiche du partenaire à MATCHED, hors du verrou de rencontre. Une lecture impossible
     * laisse peer à null : le client peut alors appeler GET /api/members/{peer}.
     */
    private Object enrich(Object event) {
        if (!(event instanceof MatchingService.Event e) || !"MATCHED".equals(e.type()) || e.match() == null) return event;
        Members.Card card;
        try {
            card = members.forMatch(e.match().peer());
        } catch (RuntimeException unavailable) {
            card = null;
        }
        return new Matched(e.type(), e.room(), e.match(), card);
    }

    /**
     * État local d’une connexion. L’expiration du JWT et le contrôle périodique de la session complètent
     * les notifications de révocation.
     */
    private final class Client implements MatchingService.Channel {
        private final WebSocketSession socket;
        private final long id;
        private volatile long expiry;
        private long checkAt;
        private final AtomicBoolean writing = new AtomicBoolean();
        private final BlockingQueue<Object> queue = new ArrayBlockingQueue<>(64);

        Client(WebSocketSession socket, long id, long expiry) {
            this.socket = socket;
            this.id = id;
            this.expiry = expiry;
        }

        /**
         * Envoie un événement de contrôle privé sans inclure les données de rencontre.
         *
         * @param type type de notification à émettre
         */
        void status(String type) {
            offer(new MatchingService.Event(type, null, null, null));
        }

        /**
         * Accepte un événement si la socket est ouverte et si sa file dispose de place. Le succès
         * indique une mise en file, sans garantie de réception.
         *
         * @param event événement à traiter
         * @return vrai si la mise en file a été acceptée
         */
        public boolean offer(MatchingService.Event event) {
            if (!socket.isOpen() || !queue.offer(event)) return false;
            return schedule();
        }

        /**
         * Réserve un seul rédacteur par client. En cas de rejet par le pool, libère la réservation et
         * abandonne les événements en attente.
         */
        private boolean schedule() {
            if (writing.compareAndSet(false, true)) {
                try {
                    writers.execute(this::drain);
                } catch (RejectedExecutionException e) {
                    writing.set(false);
                    queue.clear();
                    return false;
                }
            }
            return true;
        }

        /**
         * Écrit les événements dans leur ordre d’arrivée hors du verrou de rencontre. Revérifie la file
         * après libération pour reprendre les envois arrivés pendant la transition.
         */
        private void drain() {
            try {
                Object next;
                while (socket.isOpen() && (next = queue.poll()) != null) {
                    if (expiry <= System.currentTimeMillis()) {
                        socket.close(CloseStatus.POLICY_VIOLATION);
                        break;
                    }
                    socket.sendMessage(new TextMessage(json.writeValueAsString(enrich(next))));
                }
            } catch (IOException | RuntimeException e) {
                matches.disconnect(id, this);
                try { socket.close(CloseStatus.SERVER_ERROR); } catch (IOException ignored) {}
            } finally {
                writing.set(false);
                if (socket.isOpen() && !queue.isEmpty()) schedule();
            }
        }
    }
}

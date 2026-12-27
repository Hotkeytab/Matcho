package com.example.Matcho.notifications;

import com.example.Matcho.social.PreferenceStore;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * Réveille l'application fermée par FCM. Le message ne contient que le type d'événement (« message »,
 * « call »…) : ni texte, ni nom, ni identifiant. L'appli recharge ensuite le contenu chez Matcho avec
 * son JWT. Envoi asynchrone avec file bornée : une panne de Google ne bloque ni n'annule l'événement,
 * le flux SSE et la relecture à l'ouverture restent la référence.
 */
@Service
public class PushSender {
    /** Événements qui méritent de réveiller l'appareil, avec leur durée de vie chez FCM (s). */
    static final Map<String, Integer> WAKES = Map.of(
        "message", 86400, "call", 30, "friend", 86400, "match", 86400, "reaction", 3600, "capture", 3600);
    /** Réponses FCM qui signifient que le jeton ne sert plus. */
    static final Set<String> GONE = Set.of("UNREGISTERED", "INVALID_ARGUMENT", "NOT_FOUND");

    /** Envoi d'un message FCM ; retourne le code HTTP et le corps de réponse. */
    public interface Transport {
        record Reply(int status, String body) {}
        Reply send(String token, String type, int ttlSeconds) throws Exception;
    }

    private final PushTokens tokens;
    private final PreferenceStore preferences;
    private final ObjectProvider<Transport> transport;
    private final MeterRegistry metrics;
    private final ConcurrentHashMap<String, Long> recent = new ConcurrentHashMap<>();
    private final ThreadPoolExecutor sender = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(1024), r -> { var t = new Thread(r, "matcho-push"); t.setDaemon(true); return t; });

    PushSender(PushTokens tokens, PreferenceStore preferences, ObjectProvider<Transport> transport, MeterRegistry metrics) {
        this.tokens = tokens;
        this.preferences = preferences;
        this.transport = transport;
        this.metrics = metrics;
    }

    public boolean enabled() { return transport.getIfAvailable() != null; }

    /**
     * Programme le réveil des appareils du destinataire. Ignoré si FCM n'est pas configuré, si le membre a
     * coupé « Recevoir les alertes », ou si le même signal vient d'être envoyé (rafale de messages).
     */
    public void signal(long recipient, String type) {
        Integer ttl = WAKES.get(type);
        var fcm = transport.getIfAvailable();
        if (ttl == null || fcm == null || recipient <= 0) return;
        long now = System.currentTimeMillis();
        String key = recipient + ":" + type;
        Long previous = recent.put(key, now);
        // Deux signaux identiques à moins de 300 ms (même transaction relayée) : un seul réveil suffit.
        if (previous != null && now - previous < 300 && !"call".equals(type)) return;
        try {
            sender.execute(() -> deliver(fcm, recipient, type, ttl));
        } catch (RejectedExecutionException full) {
            metrics.counter("matcho.push.dropped").increment();
        }
    }

    void deliver(Transport fcm, long recipient, String type, int ttl) {
        try {
            if (!preferences.settings(recipient).notifications()) return;
            for (String token : tokens.forMember(recipient)) {
                Transport.Reply reply;
                try {
                    reply = fcm.send(token, type, ttl);
                } catch (Exception unavailable) {
                    metrics.counter("matcho.push.failed").increment();
                    continue;
                }
                if (reply.status() / 100 == 2) metrics.counter("matcho.push.sent").increment();
                else if (reply.status() == 404 || reply.status() == 400 && GONE.stream().anyMatch(reply.body()::contains)) {
                    tokens.deleteOwned(token, recipient);
                    metrics.counter("matcho.push.expired").increment();
                } else metrics.counter("matcho.push.failed").increment();
            }
        } catch (RuntimeException database) {
            metrics.counter("matcho.push.failed").increment();
        }
    }

    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 60000)
    void cleanup() {
        long limit = System.currentTimeMillis() - 60000;
        recent.values().removeIf(t -> t < limit);
    }

    @jakarta.annotation.PreDestroy void close() { sender.shutdownNow(); }
}

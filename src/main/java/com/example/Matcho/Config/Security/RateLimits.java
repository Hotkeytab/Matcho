package com.example.Matcho.Config.Security;

import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/**
 * Compteurs à fenêtres fixes, locaux à cette instance. Chaque couple action et sujet dispose de son
 * propre compteur.
 */
@Component
public class RateLimits {
    /**
     * L’ordre des constantes correspond aux valeurs de la propriété matcho.limits. Toute modification
     * doit préserver cette correspondance.
     */
    public enum Action {
        /** Tentatives de connexion par compte et par minute. */
        LOGIN,
        /** Inscriptions par IP et par heure. */
        REGISTER,
        /** Recherches vidéo par minute. */
        SEARCH,
        /** Envois de texte par minute. */
        MESSAGE,
        /** Signalements par heure. */
        REPORT,
        /** Signaux WebRTC par minute. */
        SIGNAL,
        /** Renouvellements par IP et par minute. */
        REFRESH,
        /** Codes envoyés par compte et par heure. */
        EMAIL,
        /** Trames entrantes par minute. */
        FRAME,
        /** Requêtes HTTP par minute. */
        REQUEST
    }
    private record Key(Action action, String subject) {}
    private record Window(Instant expires, int count) {}
    private final Map<Key, Window> windows = new HashMap<>();
    private final Clock clock;
    private final int[] quotas;
    private Instant cleanup = Instant.MIN;

    /**
     * Charge les quotas dans l’ordre des actions et utilise l’horloge UTC du serveur.
     *
     * @param quotas limites positives dans l’ordre des constantes de Action
     */
    @Autowired
    public RateLimits(@Value("${matcho.limits:5,5,30,60,10,300,30,5,600,900}") int[] quotas) {
        this(Clock.systemUTC(), quotas);
    }

    /**
     * Accepte une horloge injectable et copie les quotas pour éviter une modification externe. Chaque
     * action exige un entier strictement positif.
     *
     * @param clock horloge utilisée pour les fenêtres et le nettoyage
     * @param quotas limites positives dans l’ordre des constantes de Action
     */
    public RateLimits(Clock clock, int[] quotas) {
        if (quotas.length != Action.values().length || Arrays.stream(quotas).anyMatch(n -> n < 1))
            throw new IllegalArgumentException("Invalid quotas");
        this.quotas = quotas.clone();
        this.clock = clock;
    }

    /**
     * Consomme une unité pour le sujet fourni. La fenêtre débute à sa première requête et dure une heure
     * pour les inscriptions, signalements et courriels, une minute sinon. Renvoie 429 au dépassement ou
     * si la table ne peut accueillir de nouveau sujet.
     *
     * @param action opération dont le compteur doit être débité
     * @param subject clé de comptage du compte ou de l’adresse distante
     */
    public synchronized void check(Action action, String subject) {
        var now = clock.instant();
        if (!now.isBefore(cleanup)) {
            windows.values().removeIf(value -> !now.isBefore(value.expires()));
            cleanup = now.plusSeconds(60);
        }
        Key key = new Key(action, subject);
        var window = windows.get(key);
        if (window == null && windows.size() >= 100000) throw new ResponseStatusException(TOO_MANY_REQUESTS);
        if (window == null || !now.isBefore(window.expires())) {
            long seconds = switch (action) {
                case REGISTER, REPORT, EMAIL -> 3600;
                default -> 60;
            };
            window = new Window(now.plusSeconds(seconds), 0);
        }
        if (window.count() >= quotas[action.ordinal()]) throw new ResponseStatusException(TOO_MANY_REQUESTS);
        windows.put(key, new Window(window.expires(), window.count() + 1));
    }
}

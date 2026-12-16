package com.example.Matcho.social;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Présence locale par membre, indépendante de la file de recherche. */
@Service
public class Presence {
    private final ConcurrentHashMap<Long, Instant> expiry = new ConcurrentHashMap<>();
    /**
     * Prolonge la présence du titulaire pendant une minute.
     *
     * @param id identifiant du compte
     */
    public void touch(long id) { expiry.put(id, Instant.now().plusSeconds(60)); }
    /**
     * Vérifie la date limite sans attendre le nettoyage.
     *
     * @param id identifiant du compte
     * @return vrai si la présence est encore valide
     */
    public boolean online(long id) { return expiry.getOrDefault(id, Instant.EPOCH).isAfter(Instant.now()); }
    /**
     * Efface le signal de présence du titulaire.
     *
     * @param id identifiant du compte
     */
    public void offline(long id) { expiry.remove(id); }
    /** Libère les présences expirées. */
    @Scheduled(fixedDelay = 60000)
    public void cleanup() { expiry.values().removeIf(t -> !t.isAfter(Instant.now())); }
}

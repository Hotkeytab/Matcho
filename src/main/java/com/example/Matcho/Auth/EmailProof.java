package com.example.Matcho.Auth;

import com.example.Matcho.Config.Security.RateLimits;
import com.example.Matcho.User.model.User;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/**
 * Conserve sur cette instance une seule empreinte par compte, adresse et usage. Un redémarrage invalide
 * les codes.
 */
@Service
public class EmailProof {
    enum Purpose { VERIFY, ADMIN, RESET }

    /** Vrai si un code peut être remis : par SMTP, ou dans la console en mode développement. */
    boolean available() { return smtp() || devLog; }

    private boolean smtp() { return mail.getIfAvailable() != null && !sender.isBlank(); }

    void invalidate(User user) {
        pending.keySet().removeIf(k -> k.account() == user.getId());
    }
    private record Key(long account, String address, Purpose purpose) {}
    private record Challenge(byte[] digest, Instant expiry) {}
    private final Map<Key, Challenge> pending = new ConcurrentHashMap<>();
    private final ObjectProvider<JavaMailSender> mail;
    private final RateLimits limits;
    private final String sender;
    private final boolean devLog;
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(EmailProof.class);

    /**
     * @param devLog matcho.mail.dev-log : sans SMTP, écrit le code dans la console au lieu de répondre
     *               503. Réservé au développement local, ne jamais activer en production.
     */
    EmailProof(ObjectProvider<JavaMailSender> mail, RateLimits limits,
               @Value("${matcho.mail.from:}") String sender,
               @Value("${matcho.mail.dev-log:false}") boolean devLog) {
        this.mail = mail;
        this.limits = limits;
        this.sender = sender;
        this.devLog = devLog;
        if (devLog) log.warn("matcho.mail.dev-log=true : sans SMTP, les codes de confirmation sont écrits dans "
                + "cette console. Réservé au développement local, à désactiver en production.");
    }

    /** Calcule l’empreinte SHA-256 du code UTF-8 pour éviter de conserver le code en clair. */
    private byte[] digest(String code) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Décompte le quota du compte et envoie un code valable dix minutes. Le code précédent est remplacé
     * seulement après l’envoi SMTP. Un transport indisponible entraîne une réponse 503.
     *
     * @param user compte concerné
     * @param purpose usage autorisé du code
     */
    void send(User user, Purpose purpose) {
        limits.check(RateLimits.Action.EMAIL, String.valueOf(user.getId()));
        String code = UUID.randomUUID().toString();
        var transport = mail.getIfAvailable();
        if (transport == null || sender.isBlank()) {
            if (!devLog) throw new ResponseStatusException(SERVICE_UNAVAILABLE);
            // Mode développement : le code n’est envoyé à personne, il est affiché dans la console du serveur.
            log.warn("[DEV] Code {} pour le compte {} ({}) : {}", purpose, user.getId(), user.getUsername(), code);
            pending.put(new Key(user.getId(), user.getEmail(), purpose),
                    new Challenge(digest(code), Instant.now().plusSeconds(600)));
            return;
        }
        var message = new SimpleMailMessage();
        message.setFrom(sender);
        message.setTo(user.getEmail());
        message.setSubject(switch (purpose) {
            case ADMIN -> "Matcho — Connexion administrateur";
            case RESET -> "Matcho — Réinitialisation du mot de passe";
            case VERIFY -> "Matcho — Confirmation";
        });
        message.setText("Code personnel valable 10 minutes. Ne le partagez pas.\n" + code);
        try {
            transport.send(message);
        } catch (MailException failure) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE);
        }
        pending.put(new Key(user.getId(), user.getEmail(), purpose),
                new Challenge(digest(code), Instant.now().plusSeconds(600)));
    }

    /**
     * Vérifie le code pour l’adresse et l’usage demandés. Le retrait conditionnel garantit qu’une seule
     * validation concurrente réussit. Un code absent, expiré ou déjà utilisé entraîne une réponse 401.
     *
     * @param user compte concerné
     * @param purpose usage autorisé du code
     * @param code code reçu à l’adresse du compte
     */
    void consume(User user, Purpose purpose, String code) {
        Key key = new Key(user.getId(), user.getEmail(), purpose);
        var challenge = pending.get(key);
        if (code == null || code.length() != 36 || challenge == null || !challenge.expiry().isAfter(Instant.now())
                || !MessageDigest.isEqual(challenge.digest(), digest(code)) || !pending.remove(key, challenge))
            throw new ResponseStatusException(UNAUTHORIZED);
    }

    /** Retire les codes périmés en mémoire. La validation contrôle aussi la date entre deux nettoyages. */
    @Scheduled(fixedDelay = 600000)
    public void cleanup() {
        pending.values().removeIf(value -> !value.expiry().isAfter(Instant.now()));
    }
}

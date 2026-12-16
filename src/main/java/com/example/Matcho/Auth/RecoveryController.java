package com.example.Matcho.Auth;

import com.example.Matcho.User.repository.UserRepository;
import com.example.Matcho.Config.Security.RateLimits;
import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Récupération par courriel sans révéler l’existence d’un compte. */
@RestController
@RequestMapping("/api/auth/password")
public class RecoveryController {
    /** Adresse du compte à récupérer. */
    public record Address(String email) {}
    /** Code de récupération à usage unique et nouveau mot de passe. Ne pas journaliser. */
    public record Reset(String email, String code, String newPassword) {}
    private final EmailProof proof;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final Sessions sessions;
    private final RateLimits limits;

    RecoveryController(EmailProof proof, UserRepository users, PasswordEncoder encoder, Sessions sessions, RateLimits limits) {
        this.proof = proof;
        this.users = users;
        this.encoder = encoder;
        this.sessions = sessions;
        this.limits = limits;
    }

    private String address(String email) {
        if (email == null || email.isBlank() || email.length() > 254) throw new ResponseStatusException(BAD_REQUEST);
        return email.strip();
    }

    /**
     * Demande un code personnel valable dix minutes. Retourne 202 même pour un compte inconnu.
     *
     * @param input valeurs du corps JSON
     * @param request requête HTTP utilisée pour le quota par IP
     */
    @PostMapping("/forgot")
    @ResponseStatus(ACCEPTED)
    public void forgot(@RequestBody Address input, jakarta.servlet.http.HttpServletRequest request) {
        limits.check(RateLimits.Action.EMAIL, "reset:" + request.getRemoteAddr());
        String email = address(input.email());
        if (!proof.available()) throw new ResponseStatusException(SERVICE_UNAVAILABLE);
        var account = users.findByEmail(email);
        if (account == null || !"active".equalsIgnoreCase(account.getStatus())) return;
        try {
            proof.send(account, EmailProof.Purpose.RESET);
        } catch (ResponseStatusException failure) {
            org.slf4j.LoggerFactory.getLogger(getClass()).warn("Reset delivery unavailable or rate limited");
        }
    }

    /**
     * Consomme le code RESET, remplace le mot de passe et révoque les sessions. Retourne 204.
     *
     * @param input valeurs du corps JSON
     * @param request requête HTTP utilisée pour le quota par IP
     */
    @PostMapping("/reset")
    @ResponseStatus(NO_CONTENT)
    @Transactional
    public void reset(@RequestBody Reset input, jakarta.servlet.http.HttpServletRequest request) {
        limits.check(RateLimits.Action.LOGIN, "reset:" + request.getRemoteAddr());
        String next = input.newPassword();
        if (next == null || next.isBlank() || next.length() < 12 || next.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(BAD_REQUEST);
        var account = users.findByEmail(address(input.email()));
        if (account == null || !"active".equalsIgnoreCase(account.getStatus())) throw new ResponseStatusException(UNAUTHORIZED);
        proof.consume(account, EmailProof.Purpose.RESET, input.code());
        proof.invalidate(account);
        account.setPassword(encoder.encode(next));
        sessions.revokeAll(account.getUsername());
    }
}

package com.example.Matcho.Auth;

import com.example.Matcho.Utils.Dto.AuthenticationRequest;
import java.security.Principal;
import com.example.Matcho.Config.Security.RateLimits;
import com.example.Matcho.User.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.List;
import org.springframework.security.authentication.*;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Gère les connexions par mot de passe, les confirmations par courriel et les sessions du titulaire. */
@RestController
@RequestMapping("/api")
public class AuthController {
    /** Jeton opaque à usage unique fourni pour la rotation. */
    public record Refresh(String refreshToken) {}
    private final AuthenticationManager manager;
    private final UserDetailsService accounts;
    private final Sessions sessions;

    private final EmailProof proof;
    private final RateLimits limits;
    private final UserRepository users;
    private final PasswordEncoder encoder;

    AuthController(AuthenticationManager manager, UserDetailsService accounts, Sessions sessions,
                   RateLimits limits, UserRepository users, PasswordEncoder encoder, EmailProof proof) {
        this.proof = proof;
        this.limits = limits;
        this.users = users;
        this.encoder = encoder;
        this.manager = manager;
        this.accounts = accounts;
        this.sessions = sessions;
    }

    /**
     * JSON username, password et code admin facultatif. Retourne les jetons (200), une demande de code (202) ou 401.
     *
     * @param request pseudonyme, mot de passe et éventuel code administrateur
     * @param device User-Agent déclaré par le client, éventuellement absent
     * @return paire de jetons ou réponse 202 sans jeton pour la seconde étape
     */
    @PostMapping("/authenticate")
    public org.springframework.http.ResponseEntity<Sessions.Tokens> login(@RequestBody AuthenticationRequest request,
                                 @RequestHeader(value = "User-Agent", required = false) String device) {
        if (request.getUsername() == null || request.getPassword() == null)
            throw new ResponseStatusException(BAD_REQUEST);
        if (request.getUsername().length() > 48 || request.getPassword().length() > 128)
            throw new ResponseStatusException(BAD_REQUEST);
        limits.check(RateLimits.Action.LOGIN, request.getUsername().toLowerCase(java.util.Locale.ROOT));
        try {
            manager.authenticate(new UsernamePasswordAuthenticationToken(request.getUsername(), request.getPassword()));
            var user = users.findByUsername(request.getUsername());
            if ("ADMIN".equals(user.getRole().getName())) {
                if (request.getCode() == null) {
                    proof.send(user, EmailProof.Purpose.ADMIN);
                    return org.springframework.http.ResponseEntity.accepted().build();
                }
                proof.consume(user, EmailProof.Purpose.ADMIN, request.getCode());
            }
            return org.springframework.http.ResponseEntity.ok(sessions.open(accounts.loadUserByUsername(request.getUsername()), device));
        } catch (DisabledException e) {
            // Compte suspendu : seul le titulaire, mot de passe exact, apprend la raison du refus.
            var user = users.findByUsername(request.getUsername());
            if (user != null && "suspended".equalsIgnoreCase(user.getStatus())
                    && encoder.matches(request.getPassword(), user.getPassword()))
                throw new Restricted("suspended");
            throw new ResponseStatusException(UNAUTHORIZED);
        } catch (AuthenticationException e) {
            throw new ResponseStatusException(UNAUTHORIZED);
        }
    }

    /** Code de confirmation envoyé à l’adresse du compte. */
    public record Confirmation(String code) {}

    /**
     * JWT en entrée. Envoie un code à l’adresse enregistrée, retourne 202 ou 503 si SMTP indisponible.
     *
     * @param principal identité authentifiée par Spring Security
     */
    @PostMapping("/auth/email/send")
    @ResponseStatus(ACCEPTED)
    public void sendEmail(Principal principal) {
        proof.send(users.findByUsername(principal.getName()), EmailProof.Purpose.VERIFY);
    }

    /**
     * JWT et code JSON à usage unique. Confirme l’adresse et retourne 204 ou 401.
     *
     * @param principal identité authentifiée par Spring Security
     * @param input code personnel reçu par courriel
     */
    @PostMapping("/auth/email/confirm")
    @ResponseStatus(NO_CONTENT)
    @org.springframework.transaction.annotation.Transactional
    public void confirm(Principal principal, @RequestBody Confirmation input) {
        var user = users.findByUsername(principal.getName());
        proof.consume(user, EmailProof.Purpose.VERIFY, input.code());
        user.confirmEmail();
    }

    /** Secrets de la demande de changement de mot de passe, à exclure des journaux. */
    public record PasswordChange(String currentPassword, String newPassword) {}

    /**
     * Ancien et nouveau mot de passe. Révoque toutes les sessions et retourne 204 ou 400.
     *
     * @param principal identité authentifiée par Spring Security
     * @param input mot de passe actuel et nouveau mot de passe
     */
    @PostMapping("/auth/password")
    @ResponseStatus(NO_CONTENT)
    @org.springframework.transaction.annotation.Transactional
    public void password(Principal principal, @RequestBody PasswordChange input) {
        var user = users.findByUsername(principal.getName());
        String next = input.newPassword();
        if (next == null || next.isBlank() || next.length() < 12 || next.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72
                || input.currentPassword() == null || !encoder.matches(input.currentPassword(), user.getPassword()))
            throw new ResponseStatusException(BAD_REQUEST);
        proof.invalidate(user);
        user.setPassword(encoder.encode(next));
        sessions.revokeAll(principal.getName());
    }

    /**
     * Échange un refreshToken à usage unique contre une nouvelle paire. Refus 401.
     *
     * @param request jeton de renouvellement à usage unique
     * @return nouvelle paire de jetons de la même session
     */
    @PostMapping("/auth/refresh")
    public Sessions.Tokens refresh(@RequestBody Refresh request) {
        return sessions.refresh(request.refreshToken());
    }

    /**
     * JWT en entrée. Liste les sessions du titulaire sans leurs secrets.
     *
     * @param principal identité authentifiée par Spring Security
     * @return sessions non expirées du compte
     */
    @GetMapping("/auth/sessions")
    public List<Sessions.Device> devices(Principal principal) { return sessions.list(principal.getName()); }

    /**
     * JWT et identifiant de session. Révoque uniquement une session du titulaire, sinon 404.
     *
     * @param principal identité authentifiée par Spring Security
     * @param id identifiant de la session à révoquer
     */
    @DeleteMapping("/auth/sessions/{id}")
    @ResponseStatus(NO_CONTENT)
    public void revoke(Principal principal, @PathVariable String id) { sessions.revoke(principal.getName(), id); }

    /**
     * Déconnecte la session identifiée par le JWT et retourne 204.
     *
     * @param principal identité authentifiée par Spring Security
     * @param id identifiant de la session à révoquer
     */
    @PostMapping("/auth/logout")
    @ResponseStatus(NO_CONTENT)
    public void logout(Principal principal, @RequestAttribute("sessionId") String id) {
        sessions.revoke(principal.getName(), id);
    }

    /**
     * Révoque toutes les sessions du titulaire du JWT et retourne 204.
     *
     * @param principal identité authentifiée par Spring Security
     */
    @DeleteMapping("/auth/sessions")
    @ResponseStatus(NO_CONTENT)
    public void logoutAll(Principal principal) { sessions.revokeAll(principal.getName()); }
}

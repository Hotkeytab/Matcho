package com.example.Matcho.Auth;

import com.example.Matcho.Config.Security.RateLimits;
import com.example.Matcho.User.model.User;
import com.example.Matcho.User.repository.RoleRepository;
import com.example.Matcho.User.repository.UserRepository;
import com.example.Matcho.User.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HashSet;
import java.util.Locale;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/**
 * Connexion et inscription avec Google. Le jeton d'identité est vérifié localement
 * ({@link GoogleIdTokens}). Un compte déjà lié s'ouvre ; sinon une adresse identique (confirmée par
 * Google) est liée automatiquement ; sinon l'appli complète pseudo, genre, naissance et pays.
 */
@RestController
@RequestMapping("/api/auth")
public class GoogleAuthController {
    /** Champs demandés à l'inscription Google ; l'adresse vient du jeton. */
    public record Signup(String username, String gender, LocalDate dateOfBirth, String country,
                         String firstName, String lastName) {}
    /** Jeton Google et, pour un nouveau compte, les champs du profil. */
    public record GoogleLogin(String idToken, Signup profile) {}
    /** Réponse 202 : nouveau compte à compléter, avec les suggestions de Google. */
    public record ProfileNeeded(String email, String firstName, String lastName) {}

    private static final SecureRandom RANDOM = new SecureRandom();
    private final GoogleIdTokens tokens;
    private final UserRepository users;
    private final UserService service;
    private final RoleRepository roles;
    private final UserDetailsService accounts;
    private final Sessions sessions;
    private final RateLimits limits;
    private final PasswordEncoder encoder;

    GoogleAuthController(GoogleIdTokens tokens, UserRepository users, UserService service, RoleRepository roles,
                         UserDetailsService accounts, Sessions sessions, RateLimits limits, PasswordEncoder encoder) {
        this.tokens = tokens;
        this.users = users;
        this.service = service;
        this.roles = roles;
        this.accounts = accounts;
        this.sessions = sessions;
        this.limits = limits;
        this.encoder = encoder;
    }

    /**
     * Jeton Google et profil facultatif. 200 avec les jetons Matcho, 202 si le profil manque, 400 champ
     * invalide, 401 jeton refusé, 403 compte administrateur ou suspendu, 409 pseudo pris ou adresse
     * liée à un autre compte Google, 503 si Google n'est pas configuré.
     *
     * @param input jeton d'identité Google et éventuel profil
     * @param device User-Agent déclaré par le client
     * @param request requête, pour limiter les inscriptions par IP
     * @return jetons de session ou demande de profil
     */
    @PostMapping("/google")
    @Transactional
    public ResponseEntity<?> google(@RequestBody GoogleLogin input,
                                    @RequestHeader(value = "User-Agent", required = false) String device,
                                    HttpServletRequest request) {
        if (!tokens.configured()) throw new ResponseStatusException(SERVICE_UNAVAILABLE);
        if (input == null || input.idToken() == null || input.idToken().isBlank() || input.idToken().length() > 4096)
            throw new ResponseStatusException(BAD_REQUEST);
        // Pas de quota par IP ici (IP partagées par les opérateurs) : quota par compte dans open(), par IP à l'inscription.
        var identity = tokens.verify(input.idToken());

        User user = users.findByGoogleSubject(identity.subject());
        if (user == null) {
            user = users.findFirstByEmailIgnoreCase(identity.email());
            if (user != null) {
                // Adresse confirmée par Google : liaison automatique (choix du 27/12/2026).
                if (user.getGoogleSubject() != null) throw new ResponseStatusException(CONFLICT);
                user.linkGoogle(identity.subject());
                user.confirmEmail();
                user.setUpdatedAt(LocalDateTime.now());
            }
        }
        if (user != null) return ResponseEntity.ok(open(user, device));
        if (input.profile() == null)
            return ResponseEntity.accepted().body(new ProfileNeeded(identity.email(), identity.givenName(), identity.familyName()));

        limits.check(RateLimits.Action.REGISTER, request.getRemoteAddr());
        var created = create(identity, input.profile());
        try {
            created = service.saveUser(created);
            users.flush();
        } catch (org.springframework.dao.DataIntegrityViolationException duplicate) {
            throw new ResponseStatusException(CONFLICT);
        }
        return ResponseEntity.ok(open(created, device));
    }

    private Sessions.Tokens open(User user, String device) {
        // Les administrateurs gardent le mot de passe et le code par courriel.
        if (user.getRole() != null && "ADMIN".equals(user.getRole().getName())) throw new ResponseStatusException(FORBIDDEN);
        if ("suspended".equalsIgnoreCase(user.getStatus())) throw new Restricted("suspended");
        if (!"active".equalsIgnoreCase(user.getStatus())) throw new ResponseStatusException(FORBIDDEN);
        limits.check(RateLimits.Action.LOGIN, user.getUsername().toLowerCase(Locale.ROOT));
        return sessions.open(accounts.loadUserByUsername(user.getUsername()), device);
    }

    private User create(GoogleIdTokens.Identity identity, Signup profile) {
        String username = profile.username() == null ? null : profile.username().strip();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        if (username == null || !username.matches("[a-zA-Z0-9_.-]{3,48}")
                || !field(profile.gender()) || !field(profile.firstName()) || !field(profile.lastName()) || !field(profile.country())
                || !com.example.Matcho.User.CurrentUser.adult(profile.dateOfBirth()))
            throw new ResponseStatusException(BAD_REQUEST);
        var role = roles.findByName("USER");
        if (role == null) throw new ResponseStatusException(SERVICE_UNAVAILABLE);
        var user = new User();
        user.setUsername(username);
        user.setEmail(identity.email());
        // Mot de passe aléatoire jamais transmis : « Mot de passe oublié » permet d'en choisir un.
        byte[] secret = new byte[32];
        RANDOM.nextBytes(secret);
        user.setPassword(encoder.encode(Base64.getEncoder().encodeToString(secret)));
        user.setGender(profile.gender().strip());
        user.setFirstName(profile.firstName().strip());
        user.setLastName(profile.lastName().strip());
        user.setCountry(profile.country().strip());
        user.setDateOfBirth(profile.dateOfBirth());
        user.setRole(role);
        user.setCoins(0);
        user.setStatus("active");
        user.setFriends(new HashSet<>());
        user.setPrivileges(new HashSet<>());
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        user.confirmEmail();
        user.linkGoogle(identity.subject());
        return user;
    }

    private static boolean field(String value) {
        return value != null && !value.isBlank() && value.length() <= 255;
    }
}

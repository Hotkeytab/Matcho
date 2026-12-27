package com.example.Matcho.notifications;

import com.example.Matcho.User.CurrentUser;
import java.security.Principal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/**
 * Enregistrement des appareils pour les notifications appli fermée (FCM). Le jeton n'est jamais journalisé.
 * Cinq appareils au plus par compte : le plus ancien est oublié.
 */
@RestController
@RequestMapping("/api/push")
public class PushController {
    public record Device(String token) {}
    static final int MAX_DEVICES = 5;

    private final CurrentUser users;
    private final PushTokens tokens;

    PushController(CurrentUser users, PushTokens tokens) {
        this.users = users;
        this.tokens = tokens;
    }

    private static String valid(Device body) {
        String token = body == null ? null : body.token();
        if (token == null || token.isEmpty() || token.length() > 512 || !token.matches("[A-Za-z0-9_:\\-.]+"))
            throw new ResponseStatusException(BAD_REQUEST);
        return token;
    }

    @PutMapping("/token")
    @ResponseStatus(NO_CONTENT)
    @Transactional
    public void register(Principal principal, @RequestBody Device body) {
        long me = users.id(principal);
        String token = valid(body);
        var existing = tokens.findById(token).orElse(null);
        if (existing == null) tokens.save(new PushToken(token, me));
        else {
            existing.memberId = me;
            existing.updatedAt = java.time.Instant.now();
        }
        var all = tokens.forMember(me);
        if (all.size() > MAX_DEVICES) tokens.deleteAllById(all.subList(MAX_DEVICES, all.size()));
    }

    @DeleteMapping("/token")
    @ResponseStatus(NO_CONTENT)
    public void unregister(Principal principal, @RequestBody Device body) {
        tokens.deleteOwned(valid(body), users.id(principal));
    }
}

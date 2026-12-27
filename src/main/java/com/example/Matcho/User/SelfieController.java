package com.example.Matcho.User;

import com.example.Matcho.User.model.User;
import com.example.Matcho.User.repository.UserRepository;
import java.security.Principal;
import java.util.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Défi local déclaré par le client. Aucune image, aucune preuve d'identité. */
@RestController
@Transactional
@RequestMapping("/api/selfie")
public class SelfieController {
    private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();
    private final UserRepository users;
    private final com.example.Matcho.media.MediaStore media;

    SelfieController(UserRepository users, com.example.Matcho.media.MediaStore media) {
        this.media = media;
        this.users = users;
    }

    public record Step(String nonce, String gesture, int index, boolean done, boolean compare, boolean matched) {}

    private User lock(Principal principal) {
        return users.lockForSelfie(principal.getName()).filter(u -> "active".equalsIgnoreCase(u.getStatus())).orElseThrow(() -> new ResponseStatusException(FORBIDDEN));
    }

    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void invalidateMissingPhotos() {
        users.invalidateMissingPhotos();
    }

    private void requirePhoto(User user) {
        if (!media.existsById("avatar:" + user.getId()))
            throw new ResponseStatusException(PRECONDITION_FAILED);
    }

    @PostMapping
    public Step start(Principal principal, @RequestParam(defaultValue = "false") boolean compare) {
        User user = lock(principal);
        requirePhoto(user);
        List<String> moves = new ArrayList<>(List.of("LEFT", "RIGHT", "SMILE", "BLINK"));
        Collections.shuffle(moves, RANDOM);
        return issue(user, moves, System.currentTimeMillis() + 90_000, compare);
    }

    @DeleteMapping("/photo")
    @ResponseStatus(NO_CONTENT)
    public void remove(Principal principal) {
        lock(principal).removePhotoBadge();
    }

    private Step issue(User user, List<String> remaining, long expiry, boolean compare) {
        String nonce = (compare ? "photo-" : "") + UUID.randomUUID();
        user.beginStep(nonce, String.join(",", remaining), expiry, System.currentTimeMillis());
        return new Step(nonce, remaining.get(0), 5 - remaining.size(), false, compare, false);
    }

    @PostMapping("/step")
    public Step advance(Principal principal, @RequestBody Step request) {
        User user = lock(principal);
        if (request.nonce() == null || !request.nonce().equals(user.selfieNonce()))
            throw new ResponseStatusException(CONFLICT);
        requirePhoto(user);
        long now = System.currentTimeMillis();
        if (now >= user.selfieExpiry()) throw new ResponseStatusException(GONE);
        List<String> moves = Arrays.asList(user.selfieMoves().split(","));
        boolean compare = user.selfieNonce().startsWith("photo-");
        if (compare != request.compare() || request.matched() != (compare && moves.size() == 1))
            throw new ResponseStatusException(CONFLICT);
        if (request.done() || request.index() != 5 - moves.size() || !moves.get(0).equals(request.gesture())
                || now - user.selfieIssued() < 300) throw new ResponseStatusException(CONFLICT);
        if (moves.size() > 1) return issue(user, moves.subList(1, moves.size()), user.selfieExpiry(), compare);
        if (compare) user.completePhotoMatch();
        else user.completeSelfie();
        return new Step(null, null, 4, true, compare, compare);
    }
}

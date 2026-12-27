package com.example.Matcho.messages;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.social.Contacts;
import com.example.Matcho.social.PreferenceStore;
import java.security.Principal;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/**
 * Indicateur « en train d'écrire ». Rien n'est enregistré : le serveur relaie seulement l'identifiant de
 * l'auteur sur le flux SSE du destinataire, jamais le texte. Il suit l'option de présence « en ligne » :
 * un membre qui la masque ne signale pas non plus sa frappe. Un signal au plus toutes les 2 s par
 * conversation ; le destinataire l'efface de lui-même après quelques secondes sans nouveau signal.
 */
@RestController
@RequestMapping("/api/messages")
public class TypingController {
    static final long INTERVAL_MS = 2000;
    private final CurrentUser users;
    private final Contacts contacts;
    private final PreferenceStore preferences;
    private final InboxEvents inbox;
    private final ConcurrentHashMap<String, Long> last = new ConcurrentHashMap<>();

    TypingController(CurrentUser users, Contacts contacts, PreferenceStore preferences, InboxEvents inbox) {
        this.users = users;
        this.contacts = contacts;
        this.preferences = preferences;
        this.inbox = inbox;
    }

    /**
     * Retourne 204 (aussi quand le signal est ignoré : présence masquée ou trop rapproché), 403 sans
     * droit de discussion réciproque.
     */
    @PostMapping("/{peer}/typing")
    @ResponseStatus(NO_CONTENT)
    public void typing(Principal principal, @PathVariable long peer) {
        long me = users.id(principal);
        if (me == peer) throw new ResponseStatusException(BAD_REQUEST);
        contacts.requireFriends(me, peer);
        if (contacts.excluded(me, peer) || !preferences.settings(me).showPresence()) return;
        long now = System.currentTimeMillis();
        String key = me + ":" + peer;
        boolean[] due = {false};
        last.compute(key, (k, previous) -> {
            if (previous != null && now - previous < INTERVAL_MS) return previous;
            due[0] = true;
            return now;
        });
        if (due[0]) inbox.alert(peer, "typing", Long.toString(me));
    }

    @Scheduled(fixedDelay = 60000)
    void cleanup() {
        long limit = System.currentTimeMillis() - 60000;
        last.values().removeIf(t -> t < limit);
    }
}

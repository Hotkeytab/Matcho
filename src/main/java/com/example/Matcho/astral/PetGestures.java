package com.example.Matcho.astral;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.messages.InboxEvents;
import com.example.Matcho.social.Contacts;
import jakarta.persistence.*;
import java.security.Principal;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
public class PetGestures {
    private static final Set<String> ACTIONS = Set.of("hug","rose","tease","miss","coffee","tickle");
    /** Invitation à un petit jeu animé : jeu connu et graine 0-999, qui fixe la même issue sur les deux écrans. */
    private static final Pattern GAME = Pattern.compile(
        "play-(ball|pong|rope|bubbles|frisbee|snow|hide|cake|stars|mirror)-(0|[1-9]\\d{0,2})");
    /**
     * Duels où chaque joueur choisit : nombre de coups possibles. Pour wave, coup = question × 2 + réponse
     * (30 questions) ; pour arm, coup = nombre de tapes en 5 s, plafonné à 99.
     */
    private static final Map<String,Integer> ROUNDS = Map.of("rps",3, "penalty",3, "candy",2, "hide",3,
        "snow",3, "wave",60, "arm",100);
    private static final Pattern MOVE = Pattern.compile("move-([a-z]+)-(0|[1-9]\\d?)");
    /** Signaux émis : invitation à un duel et révélation des deux coups (le mien d'abord, puis 1 si j'ai lancé). */
    private static final Pattern ROUND_SIGNAL = Pattern.compile(
        "round-(rps|penalty|candy|hide|snow|arm)|round-wave-(\\d|[12]\\d)" +
        "|done-(rps|penalty|candy|hide|snow|wave|arm)-(0|[1-9]\\d?)-(0|[1-9]\\d?)-[01]");
    private static final int ROUND_SECONDS = 30;

    /** Noms de signaux (sans « pet- ») propres au duo, acceptés aussi par le relais. */
    public static boolean isGame(String action) {
        return GAME.matcher(action).matches() || ROUND_SIGNAL.matcher(action).matches();
    }

    private final EntityManager db;
    private final CurrentUser users;
    private final Contacts contacts;
    private final ApplicationEventPublisher events;
    private final InboxEvents inbox;

    PetGestures(EntityManager db, CurrentUser users, Contacts contacts, ApplicationEventPublisher events, InboxEvents inbox) {
        this.db=db;
        this.users=users;
        this.contacts=contacts;
        this.events=events;
        this.inbox=inbox;
    }

    private record Gesture(long sender, long peer, String action) {}

    private boolean allows(AstralAccount account) {
        return account!=null && account.friendPet!=null && !Boolean.FALSE.equals(account.allowGestures);
    }

    @PostMapping("/api/astral/gestures/{peer}/{action}")
    @ResponseStatus(NO_CONTENT)
    @Transactional
    public void perform(Principal principal, @PathVariable long peer, @PathVariable String action) {
        long me=users.id(principal);
        var move=MOVE.matcher(action);
        boolean round=move.matches() && ROUNDS.containsKey(move.group(1))
            && Integer.parseInt(move.group(2)) < ROUNDS.get(move.group(1));
        if (!(ACTIONS.contains(action) || GAME.matcher(action).matches() || round) || me==peer)
            throw new ResponseStatusException(BAD_REQUEST);
        contacts.requireFriends(me,peer);
        if (contacts.excluded(me,peer)) throw new ResponseStatusException(FORBIDDEN);
        var first=db.find(AstralAccount.class,Math.min(me,peer),LockModeType.PESSIMISTIC_WRITE);
        var second=db.find(AstralAccount.class,Math.max(me,peer),LockModeType.PESSIMISTIC_WRITE);
        if (!allows(first) || !allows(second)) throw new ResponseStatusException(FORBIDDEN);
        var mine=me<peer ? first : second;
        var theirs=me<peer ? second : first;
        var now=Instant.now();
        if (round) {
            play(me,peer,mine,theirs,move.group(1),Integer.parseInt(move.group(2)),now);
            return;
        }
        throttle(mine,now);
        events.publishEvent(new Gesture(me,peer,action));
    }

    private void throttle(AstralAccount mine, Instant now) {
        if (mine.lastGesture!=null && mine.lastGesture.plusSeconds(15).isAfter(now))
            throw new ResponseStatusException(TOO_MANY_REQUESTS);
        mine.lastGesture=now;
    }

    private static boolean open(AstralAccount account, long peer, String game, Instant now) {
        return account.roundPeer!=null && account.roundPeer==peer && game.equals(account.roundGame)
            && account.roundMove!=null && account.roundAt!=null && account.roundAt.plusSeconds(ROUND_SECONDS).isAfter(now);
    }

    /**
     * Révélation simultanée : le premier coup reste secret sur le serveur et l'ami reçoit seulement l'invitation.
     * Le second coup révèle les deux aux deux joueurs, puis la manche est effacée. Une invitation compte comme un geste
     * (15 s) ; répondre est libre. Sans réponse en 30 s, la manche expire.
     */
    private void play(long me, long peer, AstralAccount mine, AstralAccount theirs, String game, int move, Instant now) {
        if (open(theirs,me,game,now)) {
            int other=theirs.roundMove;
            // Même longueur d'onde : on répond à la question posée par l'ami.
            if ("wave".equals(game) && other/2!=move/2) throw new ResponseStatusException(BAD_REQUEST);
            clear(theirs);
            clear(mine);
            events.publishEvent(new Gesture(peer,me,"done-"+game+"-"+move+"-"+other+"-0"));
            events.publishEvent(new Gesture(me,peer,"done-"+game+"-"+other+"-"+move+"-1"));
            return;
        }
        if (open(mine,peer,game,now)) throw new ResponseStatusException(CONFLICT);
        throttle(mine,now);
        mine.roundPeer=peer;
        mine.roundGame=game;
        mine.roundMove=move;
        mine.roundAt=now;
        events.publishEvent(new Gesture(me,peer,"round-"+game+("wave".equals(game) ? "-"+move/2 : "")));
    }

    private static void clear(AstralAccount account) {
        account.roundPeer=null;
        account.roundGame=null;
        account.roundMove=null;
        account.roundAt=null;
    }

    @TransactionalEventListener
    public void deliver(Gesture gesture) {
        inbox.alert(gesture.peer(), "pet-"+gesture.action(), Long.toString(gesture.sender()));
    }
}

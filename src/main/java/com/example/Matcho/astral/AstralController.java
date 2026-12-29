package com.example.Matcho.astral;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.User.model.User;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.*;
import java.security.Principal;
import java.time.*;
import java.util.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Entity
@Table(name="astral_accounts")
class AstralAccount {
    @Id long owner;
    @Column(nullable=false, columnDefinition="TEXT") String snapshot;
    Boolean privateLikes, showBadge;
    String intent;
    Integer publicPet, chosenFrame, friendPet;
    Instant lastGesture;
    Boolean allowGestures;
    /** Coup secret d'une manche de duo en attente de l'ami (chifoumi), effacé à la révélation. */
    Long roundPeer;
    String roundGame;
    Integer roundMove;
    Instant roundAt;
}

@Entity
@Table(name="astral_movements", uniqueConstraints=@UniqueConstraint(columnNames={"owner","revision"}))
class AstralMovement {
    @Id @GeneratedValue Long id;
    long owner, revision, createdMillis;
    int xpDelta, crystalDelta, rulesVersion = 1;
    String operation;
}

@RestController
@RequestMapping("/api/astral")
public class AstralController {
    private final CurrentUser users;
    private final EntityManager db;
    private final ObjectMapper json;
    public AstralController(CurrentUser users, EntityManager db, ObjectMapper json) {
        this.users = users;
        this.db = db;
        this.json = json;
    }
    public record Command(String op, String value, Long revision) {}
    public record Snapshot(Journey state, int level, int grade, long serverTime, Map<String,Integer> prices) {}

    @PostMapping
    @Transactional(rollbackFor=Exception.class, isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Snapshot execute(Principal principal, @RequestBody Command command) throws Exception {
        long id = users.id(principal);
        User member = db.find(User.class,id,LockModeType.PESSIMISTIC_WRITE);
        var account = db.find(AstralAccount.class,id);
        Journey state;
        if (account == null) {
            account = new AstralAccount();
            account.owner = id;
            state = new Journey();
            state.shareWithFriends = state.explainSharing = member.companionDefault();
            state.sign = Journey.zodiac(member.getDateOfBirth());
        } else state = json.readValue(account.snapshot,Journey.class);
        long now = System.currentTimeMillis();
        LocalDate date = Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate joined = member.getCreatedAt()==null ? null : member.getCreatedAt().toLocalDate();
        int grade = Journey.grade(joined,date);
        int oldXp = state.xp, oldGems = state.crystals;
        String op = command.op(), value = command.value() == null ? "" : command.value();
        Journey.require(op != null && value.length() <= 64);
        boolean visit = op.equals("visit");
        if (!visit && (!Objects.equals(command.revision(), state.revision) || state.day != date.toEpochDay()))
            throw new ResponseStatusException(CONFLICT);
        if (!visit || state.day != date.toEpochDay()) {
            if (visit) state.visit(date.toEpochDay());
            else {
                if (op.equals("exchange")) {
                    var midnight = date.atStartOfDay(ZoneOffset.UTC).toInstant();
                    var mutual = db.createQuery("""
                        select a.id from DirectMessage a where a.sender=:owner and a.sentAt>=:start
                        and a.withdrawnAt is null and exists (select b.id from DirectMessage b
                        where b.sender=a.recipient and b.recipient=:owner and b.sentAt>=:start
                        and b.withdrawnAt is null)
                        """,Long.class).setParameter("owner",id).setParameter("start",midnight)
                        .setMaxResults(1).getResultList();
                    if (mutual.isEmpty()) throw new ResponseStatusException(PRECONDITION_FAILED);
                }
                if (op.equals("frame")) {
                    Journey.require(value.matches("-1|[0-7]"));
                    int number = Integer.parseInt(value);
                    Journey.require(number <= grade);
                    state.frame = number;
                } else state.apply(op,value,now);
            }
            String snapshot = json.writeValueAsString(state);
            if (!snapshot.equals(account.snapshot)) {
                state.revision++;
                account.snapshot = json.writeValueAsString(state);
                account.privateLikes = state.privateLikes;
                account.showBadge = state.showBadge;
                account.intent = state.intent;
                account.chosenFrame = state.frame < 0 ? null : state.frame;
                account.allowGestures = state.petGestures;
                account.friendPet = state.shareWithFriends ? state.sign : null;
                account.publicPet = state.showPet && state.hatched ? state.sign : null;
                if (!db.contains(account)) db.persist(account);
                if (oldXp != state.xp || oldGems != state.crystals) {
                    var movement = new AstralMovement();
                    movement.owner = id;
                    movement.revision = state.revision;
                    movement.operation = op.equals("buy") ? "buy:"+value : op;
                    movement.createdMillis = now;
                    movement.xpDelta = state.xp - oldXp;
                    movement.crystalDelta = state.crystals - oldGems;
                    db.persist(movement);
                }
            }
        }
        return new Snapshot(state,Journey.level(state.xp),grade,now,Journey.PRICES);
    }
}

package com.example.Matcho.social;

import com.example.Matcho.User.model.User;
import com.example.Matcho.messages.MessageRepository;
import jakarta.persistence.*;
import java.util.*;
import java.time.Instant;
import java.time.Duration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Une ligne représente une invitation, deux lignes inverses forment une amitié acceptée. */
@Service
@Transactional
public class Contacts {
    /** Événement local sans coordonnées du demandeur. */
    public record Invitation(long recipient) {}
    /** Like réciproque après une rencontre : recipient apprend qu’il a un match avec peer. */
    public record Matched(long recipient, long peer) {}
    private final org.springframework.context.ApplicationEventPublisher events;
    /** Identifiants classés en invitations reçues, émises et contacts mutuels. */
    public record Lists(Set<Long> incoming, Set<Long> outgoing, Set<Long> friends) {}
    private final EntityManager db;
    private final JdbcTemplate sql;
    private final Blocks blocks;
    private final MessageRepository messages;

    Contacts(EntityManager db, JdbcTemplate sql, Blocks blocks, MessageRepository messages,
             org.springframework.context.ApplicationEventPublisher events) {
        this.events=events;
        this.db=db;
        this.sql=sql;
        this.blocks=blocks;
        this.messages=messages;
    }

    /**
     * Vérifie le consentement réciproque, le statut de la cible et les exclusions.
     *
     * @param me identifiant du titulaire
     * @param peer identifiant de l’autre membre
     */
    public void requireFriends(long me, long peer) {
        if (me == peer || messages.permitted(me, peer) == 0) throw new ResponseStatusException(FORBIDDEN);
    }

    /**
     * Vérifie les blocages dans les deux sens.
     *
     * @param me identifiant du titulaire
     * @param peer identifiant de l’autre membre
     * @return ensemble des exclusions réciproques
     */
    public boolean excluded(long me, long peer) {
        return blocks.excluded(me).contains(peer);
    }

    private void lock(long me, long peer) {
        if (me == peer) throw new ResponseStatusException(BAD_REQUEST);
        for (long id : new long[]{Math.min(me,peer), Math.max(me,peer)}) {
            if (db.find(User.class,id,LockModeType.PESSIMISTIC_WRITE) == null)
                throw new ResponseStatusException(NOT_FOUND);
        }
    }

    /**
     * Classe les relations en écartant les paires exclues.
     *
     * @param me identifiant du titulaire
     * @return identifiants classés selon le consentement
     */
    public Lists lists(long me) {
        Set<Long> sent = new HashSet<>(sql.queryForList("select friend_id from friendships where user_id=?", Long.class, me));
        Set<Long> received = new HashSet<>(sql.queryForList("select user_id from friendships where friend_id=?", Long.class, me));
        var denied = blocks.excluded(me);
        sent.removeAll(denied);
        received.removeAll(denied);
        Set<Long> friends = new HashSet<>(sent);
        friends.retainAll(received);
        sent.removeAll(friends);
        received.removeAll(friends);
        return new Lists(received,sent,friends);
    }

    /** Relations réciproques brutes. Le Matching exclut les blocages dans les deux sens séparément. */
    public Set<Long> mutualIds(long me) {
        return new HashSet<>(sql.queryForList("""
            select f.friend_id from friendships f join friendships r
                on r.user_id=f.friend_id and r.friend_id=f.user_id
            where f.user_id=?
            """, Long.class, me));
    }

    private void add(long me, long peer) {
        sql.update("insert into friendships(user_id,friend_id) values (?,?)", me, peer);
    }

    /**
     * Les requêtes répétées ne créent pas de doublon. Une invitation inverse exige une décision explicite.
     *
     * @param me identifiant du titulaire
     * @param peer identifiant de l’autre membre
     */
    public void invite(long me, long peer) {
        lock(me,peer);
        if (excluded(me,peer) || !"active".equalsIgnoreCase(db.find(User.class,peer).getStatus()))
            throw new ResponseStatusException(FORBIDDEN);
        var state=lists(me);
        if (state.incoming().contains(peer)) throw new ResponseStatusException(CONFLICT);
        if (!state.outgoing().contains(peer) && !state.friends().contains(peer)) {
            add(me,peer);
            events.publishEvent(new Invitation(peer));
        }
    }

    /**
     * Transforme un like réciproque en amitié, comme un match d’application de rencontre. Les deux
     * membres sont avertis. Sans effet si la paire est exclue, inactive ou déjà amie.
     *
     * @param me membre qui vient d’aimer
     * @param peer membre qui l’avait déjà aimé
     * @return vrai si un nouveau match a été créé
     */
    public boolean match(long me, long peer) {
        lock(me,peer);
        if (excluded(me,peer)) return false;
        for (long id : new long[]{me,peer})
            if (!"active".equalsIgnoreCase(db.find(User.class,id).getStatus())) return false;
        var state=lists(me);
        if (state.friends().contains(peer)) return false;
        if (!state.outgoing().contains(peer)) add(me,peer);
        if (!state.incoming().contains(peer)) add(peer,me);
        events.publishEvent(new Matched(me,peer));
        events.publishEvent(new Matched(peer,me));
        return true;
    }

    /**
     * Applique une décision à une invitation reçue et encore valide.
     *
     * @param me identifiant du titulaire
     * @param peer identifiant de l’autre membre
     * @param accept vrai pour accepter, faux pour refuser
     */
    public void decide(long me, long peer, boolean accept) {
        lock(me,peer);
        if (!lists(me).incoming().contains(peer)) throw new ResponseStatusException(NOT_FOUND);
        if (accept) add(me,peer);
        else unlink(me,peer);
    }

    /**
     * Supprime les relations de la paire dans les deux sens.
     *
     * @param me identifiant du titulaire
     * @param peer identifiant de l’autre membre
     */
    public void remove(long me, long peer) {
        lock(me,peer);
        unlink(me,peer);
    }

    /**
     * Retire toutes les lignes de jointure qui référencent le compte, dans les deux sens, avant sa
     * suppression. Les tables friendships et room_users portent des clés étrangères vers users.
     *
     * @param id identifiant du compte supprimé
     */
    public void forget(long id) {
        sql.update("delete from compliment_progress where sender=? or recipient=?", id,id);
        sql.update("delete from astral_compliments where sender=? or recipient=?", id,id);
        sql.update("delete from astral_movements where owner=?", id);
        sql.update("delete from astral_accounts where owner=?", id);
        sql.update("delete from gallery_photo_reports where owner=?", id);
        // Conserver les motifs en attente sans conserver le compte du déclarant supprimé.
        sql.update("update gallery_photo_reports set reporter=-id where reporter=?", id);
        sql.update("delete from media_usage where account=?", id);
        sql.update("delete from gallery_photos where owner=?", id);
        sql.update("delete from card_actions where actor=? or peer=?", id, id);
        sql.update("delete from friendships where user_id=? or friend_id=?", id, id);
        sql.update("delete from room_users where user_id=?", id);
    }

    private void unlink(long a,long b) {
        sql.update("delete from astral_compliments where (sender=? and recipient=?) or (sender=? and recipient=?)",a,b,b,a);
        sql.update("delete from card_actions where (actor=? and peer=?) or (actor=? and peer=?)",a,b,b,a);
        sql.update("delete from friendships where (user_id=? and friend_id=?) or (user_id=? and friend_id=?)",a,b,b,a);
    }

    /**
     * Efface aussi les invitations pour éviter de rétablir les échanges lors du déblocage.
     *
     * @param me identifiant du titulaire
     * @param peer identifiant de l’autre membre
     */
    public long block(long me, long peer) {
        lock(me,peer);
        var cooldown = db.find(BlockCooldown.class, me + ":" + peer, LockModeType.PESSIMISTIC_WRITE);
        if (cooldown != null) {
            var remaining = Duration.between(Instant.now(), cooldown.availableAt);
            if (!remaining.isNegative() && !remaining.isZero()) return remaining.getSeconds() + (remaining.getNano() == 0 ? 0 : 1);
            db.remove(cooldown);
        }
        blocks.save(new MemberBlock(me,peer));
        unlink(me,peer);
        return 0;
    }

    /** Un deuxième DELETE, notamment après une coupure, ne prolonge jamais le délai. */
    public void unblock(long me, long peer) {
        String key = me + ":" + peer;
        if (me == peer) throw new ResponseStatusException(BAD_REQUEST);
        // Un ancien profil supprimé peut encore figurer dans la liste.
        for (long id : new long[]{Math.min(me,peer), Math.max(me,peer)})
            db.find(User.class, id, LockModeType.PESSIMISTIC_WRITE);
        var block = db.find(MemberBlock.class, key, LockModeType.PESSIMISTIC_WRITE);
        if (block == null) return;
        db.remove(block);
        db.merge(new BlockCooldown(key, Instant.now()));
    }
}

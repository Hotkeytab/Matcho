package com.example.Matcho.astral;

import com.example.Matcho.messages.DirectMessage;
import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

/** Une ligne par sens. Les messages peuvent expirer sans perdre la progression. */
@Entity
@Table(name="compliment_progress", indexes=@Index(columnList="recipient"))
class ComplimentWindow {
    @Id String pairKey;
    long sender, recipient;
    int outgoing, incoming;
    Instant lastSent;
    // Uniquement sur la ligne canonique (plus petit identifiant en premier).
    Integer exchanges;
    Boolean voiceSeen;
}

@Service
public class ComplimentProgress {
    static final int REQUIRED = 20;
    private static final Set<String> TYPES = Set.of("TEXT","PHOTO","GIF","VOICE","ONCE");
    private final EntityManager db;

    public ComplimentProgress(EntityManager db) { this.db=db; }

    // Verrou commun aux deux sens, y compris lors de la création des compteurs.
    private void lock(long a, long b) {
        if (db.createNativeQuery("""
            select user_id from friendships where user_id=?1 and friend_id=?2 for update
            """).setParameter(1,Math.min(a,b)).setParameter(2,Math.max(a,b)).getResultList().isEmpty())
            throw new ResponseStatusException(FORBIDDEN);
    }

    private ComplimentWindow window(long sender, long recipient) {
        String key=sender+":"+recipient;
        var w=db.find(ComplimentWindow.class,key,LockModeType.PESSIMISTIC_WRITE);
        if (w!=null) return w;
        // Reprendre les échanges encore disponibles lors de la mise en service.
        w=new ComplimentWindow();
        w.pairKey=key;
        w.sender=sender;
        w.recipient=recipient;
        var previous=db.createQuery("""
            from DirectMessage m where m.sender=?1 and m.recipient=?2 and m.kind='COMPLIMENT'
            order by m.id desc
            """,DirectMessage.class).setParameter(1,sender).setParameter(2,recipient)
            .setMaxResults(1).getResultList();
        long after=0;
        if (!previous.isEmpty()) {
            w.lastSent=previous.get(0).getSentAt();
            after=previous.get(0).getId();
        }
        w.outgoing=history(sender,recipient,after);
        w.incoming=history(recipient,sender,after);
        db.persist(w);
        return w;
    }

    private int history(long sender,long recipient,long after) {
        return db.createQuery("""
            select m.id from DirectMessage m where m.sender=?1 and m.recipient=?2 and m.id>?3
            and m.withdrawnAt is null and (m.kind is null or m.kind in :types)
            """,Long.class).setParameter(1,sender).setParameter(2,recipient).setParameter(3,after)
            .setParameter("types",TYPES).setMaxResults(REQUIRED).getResultList().size();
    }

    /** Dans la transaction du nouvel envoi, avant insertion et après dédoublonnage. */
    public int record(long sender,long recipient,String kind) {
        if (!TYPES.contains(kind)) return 0;
        lock(sender,recipient);
        var mine=window(sender,recipient);
        var theirs=window(recipient,sender);
        var pair=sender<recipient ? mine : theirs;
        if (pair.exchanges==null) {
            var history=db.createQuery("""
                select coalesce(m.kind,'TEXT'), count(m) from DirectMessage m
                where ((m.sender=?1 and m.recipient=?2) or (m.sender=?2 and m.recipient=?1))
                and m.withdrawnAt is null and (m.kind is null or m.kind in :types) group by m.kind
                """,Object[].class).setParameter(1,sender).setParameter(2,recipient)
                .setParameter("types",TYPES).getResultList();
            long count=history.stream().mapToLong(row -> (Long)row[1]).sum();
            pair.exchanges=(int)Math.min(100,Math.max(count, mine.outgoing+mine.incoming));
            pair.voiceSeen=history.stream().anyMatch(row -> "VOICE".equals(row[0]));
        }
        int moment=pair.exchanges==0 ? 1 : pair.exchanges==99 ? 2 : 0;
        pair.exchanges=Math.min(100,pair.exchanges+1);
        if ("VOICE".equals(kind) && !Boolean.TRUE.equals(pair.voiceSeen)) {
            pair.voiceSeen=true;
            moment|=4;
        }
        if (mine.outgoing<REQUIRED) mine.outgoing++;
        if (theirs.incoming<REQUIRED) theirs.incoming++;
        return moment;
    }

    ComplimentWindow eligible(long sender,long recipient, jakarta.servlet.http.HttpServletResponse response) {
        lock(sender,recipient);
        var w=window(sender,recipient);
        if (w.lastSent!=null) {
            var wait=Duration.between(Instant.now(),w.lastSent.plusSeconds(3600));
            if (!wait.isNegative() && !wait.isZero()) {
                response.setHeader("Retry-After",Long.toString(wait.getSeconds()+(wait.getNano()>0?1:0)));
                throw new ResponseStatusException(TOO_MANY_REQUESTS);
            }
        }
        if (w.incoming<REQUIRED || w.outgoing<REQUIRED)
            throw new ResponseStatusException(PRECONDITION_FAILED);
        return w;
    }
}

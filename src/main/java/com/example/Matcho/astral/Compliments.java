package com.example.Matcho.astral;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.User.model.User;
import com.example.Matcho.messages.Outbox;
import com.example.Matcho.social.Contacts;
import jakarta.persistence.*;
import java.security.Principal;
import java.util.Set;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Entity
@Table(name="astral_compliments",indexes=@Index(columnList="recipient,kind"))
class Compliment {
    @Id String pairKey;
    long sender, recipient;
    String kind;
}

/**
 * Un avis remplaçable par interlocuteur, après un échange effectif, sans texte libre. Chaque nouveau choix
 * (premier ou différent) publie un message COMPLIMENT dans la conversation ; le retrait n'en publie pas.
 */
@RestController
public class Compliments {
    private final EntityManager db;
    private final Contacts contacts;
    private final CurrentUser users;
    private final Outbox outbox;
    private final ComplimentProgress progress;
    public Compliments(EntityManager db, Contacts contacts, CurrentUser users, Outbox outbox, ComplimentProgress progress) {
        this.progress=progress;
        this.outbox=outbox;
        this.db=db;
        this.contacts=contacts;
        this.users=users;
    }

    @PutMapping("/api/astral/compliments/{peer}")
    @Transactional
    @ResponseStatus(NO_CONTENT)
    public void give(Principal principal, @PathVariable long peer, @RequestParam String kind,
                     jakarta.servlet.http.HttpServletResponse response) {
        long id=users.id(principal);
        if (id==peer || !Set.of("kind","fun","respect","talk","culture","sun","remove").contains(kind))
            throw new ResponseStatusException(BAD_REQUEST);
        db.find(User.class,Math.min(id,peer),LockModeType.PESSIMISTIC_WRITE);
        db.find(User.class,Math.max(id,peer),LockModeType.PESSIMISTIC_WRITE);
        var key=id+":"+peer;
        var old=db.find(Compliment.class,key);
        if (kind.equals("remove")) {
            if (old!=null) db.remove(old);
            return;
        }
        contacts.requireFriends(id,peer);
        var window=progress.eligible(id,peer,response);
        if (old==null) {
            old=new Compliment();
            old.pairKey=key;
            old.sender=id;
            old.recipient=peer;
            old.kind=kind;
            db.persist(old);
        } else if (old.kind.equals(kind)) return;
        else old.kind=kind;
        // Bulle animée dans la conversation, pour les deux membres ; un choix répété n'en recrée pas.
        window.lastSent=outbox.publish(id,peer,"COMPLIMENT",kind,null).getSentAt();
        window.incoming=window.outgoing=0;
    }

    public static String badge(EntityManager db, long id) {
        var result=db.createQuery("""
            select c.kind from Compliment c where c.recipient=?1 group by c.kind
            having count(c.sender)>=3 order by count(c.sender) desc,c.kind
            """,String.class).setParameter(1,id).setMaxResults(1).getResultList();
        return result.isEmpty() ? "" : result.get(0);
    }
}

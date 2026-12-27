package com.example.Matcho.media;

import jakarta.persistence.*;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Entity
@Table(name="media_usage", indexes={@Index(columnList="account,uploaded"),@Index(columnList="uploaded")})
class MediaUsage {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    long account;
    Instant uploaded;
    String category;
    int amount;
}

@Entity
@Table(name="media_capacity")
class MediaCapacity {
    @Id long id;
    long reservedBytes;
    Instant measured;
}

/** Limites glissantes. La réservation et l'écriture du média partagent la transaction. */
@Service
public class MediaBudget {
    private final EntityManager db;
    private final JdbcTemplate sql;
    private final long limit;
    private final long reserve;
    private final java.io.File volume;

    MediaBudget(EntityManager db, JdbcTemplate sql,
            @Value("${matcho.storage.max-bytes:5000000000}") long limit,
            @Value("${matcho.storage.min-free:2000000000}") long reserve,
            @Value("${matcho.storage.volume:.}") java.io.File volume) {
        this.db=db;
        this.sql=sql;
        this.limit=limit;
        this.reserve=reserve;
        this.volume=volume;
    }

    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void init() {
        try {
            sql.update("insert into media_capacity(id,reserved_bytes) values(1,0)");
        } catch (org.springframework.dao.DuplicateKeyException existing) {
            // Le compteur survit au redémarrage.
        }
    }

    public void lockAccount(long account) {
        if (db.find(com.example.Matcho.User.model.User.class,account,LockModeType.PESSIMISTIC_WRITE)==null)
            throw new ResponseStatusException(NOT_FOUND);
    }

    /** Un retrait libère une place, sans réinitialiser les compteurs d’envoi. */
    public void removed(long account) {
        var usage=new MediaUsage();
        usage.account=account;
        usage.category="VACANT";
        usage.uploaded=Instant.now();
        db.persist(usage);
    }

    public void gallery(long account,int bytes) {
        var vacancies=db.createQuery("from MediaUsage m where m.account=?1 and m.category='VACANT' and m.uploaded>?2 order by m.uploaded",MediaUsage.class)
            .setParameter(1,account).setParameter(2,Instant.now().minusSeconds(86400))
            .setMaxResults(1).setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
        if (!vacancies.isEmpty()) db.remove(vacancies.get(0));
        reserve(account,vacancies.isEmpty() ? "FIRST_GALLERY" : "GALLERY",bytes);
    }

    public void reserve(long account,String kind,int bytes) {
        lockAccount(account);
        var now=Instant.now();
        var rows=db.createQuery("from MediaUsage m where m.account=?1 and m.uploaded>?2",MediaUsage.class)
            .setParameter(1,account).setParameter(2,now.minusSeconds(86400))
            .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
        String category=switch(kind) {
            case "ONCE","GIF" -> "PHOTO";
            default -> kind;
        };
        int max=switch(category) {
            case "VOICE" -> 20;
            case "AVATAR" -> 3;
            case "GALLERY" -> 5;
            case "FIRST_GALLERY" -> 6;
            default -> 10;
        };
        var same=rows.stream().filter(r -> category.equals(r.category)).toList();
        if (same.size()>=max || ("PHOTO".equals(category) &&
                same.stream().filter(r -> r.uploaded.isAfter(now.minusSeconds(60))).count()>=3)
                || rows.stream().mapToLong(r -> r.amount).sum()+bytes>10000000L)
            throw new ResponseStatusException(UNPROCESSABLE_ENTITY,"media_quota");

        var capacity=db.find(MediaCapacity.class,1L,LockModeType.PESSIMISTIC_WRITE);
        if (capacity==null || volume.getUsableSpace()<reserve+bytes)
            throw new ResponseStatusException(INSUFFICIENT_STORAGE);
        // Les retraits sont crédités au prochain relevé. Ne jamais sous-estimer les ajouts concurrents.
        if (capacity.measured==null || (capacity.reservedBytes+bytes>limit && capacity.measured.isBefore(now.minusSeconds(60)))) {
            capacity.reservedBytes=sql.queryForObject("select coalesce(sum(octet_length(payload)),0) from private_media",Long.class)
                +sql.queryForObject("select coalesce(sum(octet_length(jpeg)),0) from gallery_photos",Long.class);
            capacity.measured=now;
        }
        if (capacity.reservedBytes+bytes>limit) throw new ResponseStatusException(INSUFFICIENT_STORAGE);
        capacity.reservedBytes+=bytes;
        var usage=new MediaUsage();
        usage.account=account;
        usage.category=category;
        usage.uploaded=now;
        usage.amount=bytes;
        db.persist(usage);
    }

    @Scheduled(fixedDelay=600000)
    @Transactional
    public void purgeUsage() {
        db.createQuery("delete from MediaUsage m where m.uploaded<=?1")
            .setParameter(1,Instant.now().minusSeconds(86400)).executeUpdate();
    }
}

package com.example.Matcho.matching;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/gallery")
public class GalleryModeration {
    private final EntityManager db;
    private final PhotoScreening screening;

    GalleryModeration(EntityManager db, PhotoScreening screening) {
        this.db=db;
        this.screening=screening;
    }

    // Les anciennes photos n'ont pas de statut. Alterner les essais pour éviter qu'un fichier
    // illisible ne bloque la file. Verrouiller chaque ligne contre une suppression concurrente.
    @Scheduled(fixedDelayString="${matcho.moderation.retry-ms:60000}", initialDelay=30000)
    @Transactional
    public void retry() {
        var pending=db.createQuery("from GalleryPhoto p where p.status is null or p.status='PENDING' "
                +"order by coalesce(p.lastAttempt,p.created),p.id",GalleryPhoto.class)
            .setMaxResults(6).setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
        for (var photo:pending) {
            photo.lastAttempt=Instant.now();
            photo.status=switch(screening.check(photo.jpeg)) {
                case CLEAR -> GalleryPhoto.APPROVED;
                case SENSITIVE -> GalleryPhoto.REJECTED;
                case UNAVAILABLE -> GalleryPhoto.PENDING;
            };
        }
    }

    public record Report(String photo, String status, String reason, Instant date) {}

    @GetMapping
    @Transactional(readOnly=true)
    public List<Report> queue(@RequestParam(defaultValue="0") int page) {
        if (page<0 || page>Integer.MAX_VALUE/50) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return db.createQuery("select p.id,p.status,r.reason,r.createdAt from GalleryPhoto p, PhotoReport r "
                +"where r.photo=p.id and (p.reviewedAt is null or r.createdAt>p.reviewedAt) "
                +"order by r.createdAt,r.id",Object[].class)
            .setFirstResult(page*50).setMaxResults(50).getResultList().stream()
            .map(row -> new Report((String)row[0],(String)row[1],(String)row[2],(Instant)row[3])).toList();
    }

    private GalleryPhoto reported(UUID id) {
        var photo=db.find(GalleryPhoto.class,id.toString(),LockModeType.PESSIMISTIC_WRITE);
        if (photo==null || !(GalleryPhoto.APPROVED.equals(photo.status) || GalleryPhoto.HIDDEN.equals(photo.status))
                || db.createQuery("select r.id from PhotoReport r where r.photo=?1 and r.createdAt>?2",Long.class)
                    .setParameter(1,photo.id).setParameter(2,photo.reviewedAt==null ? Instant.EPOCH : photo.reviewedAt)
                    .setMaxResults(1).getResultList().isEmpty())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return photo;
    }

    @GetMapping("/{id}")
    @Transactional
    public ResponseEntity<byte[]> preview(@PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_JPEG)
            .body(reported(id).jpeg);
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void review(@PathVariable UUID id, @RequestParam boolean approve) {
        var photo=reported(id);
        photo.status=approve ? GalleryPhoto.APPROVED : GalleryPhoto.REJECTED;
        photo.reviewedAt=Instant.now();
    }
}

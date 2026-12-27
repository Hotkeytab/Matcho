package com.example.Matcho.matching;

import jakarta.persistence.*;
import java.time.Instant;

/** Signalement d'une photo de galerie précise. Un seul par membre et par photo. */
@Entity
@Table(name="gallery_photo_reports",
    uniqueConstraints=@UniqueConstraint(columnNames={"photo","reporter"}),
    indexes={@Index(columnList="photo"),@Index(columnList="reporter")})
class PhotoReport {
    /** Motifs acceptés, affichés tels quels dans l'appli. */
    static final java.util.Set<String> REASONS=java.util.Set.of("NUDITY","VIOLENCE","HATE","SHOCKING","OTHER");

    @Id @GeneratedValue Long id;
    @Column(length=36) String photo;
    long owner;
    long reporter;
    @Column(length=12) String reason;
    Instant createdAt;

    protected PhotoReport() {}
    PhotoReport(String photo,long owner,long reporter,String reason) {
        this.photo=photo;
        this.owner=owner;
        this.reporter=reporter;
        this.reason=reason;
        this.createdAt=Instant.now();
    }
}

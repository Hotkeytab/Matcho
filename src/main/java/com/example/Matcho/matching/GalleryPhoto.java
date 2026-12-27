package com.example.Matcho.matching;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name="gallery_photos",indexes=@Index(columnList="owner"))
class GalleryPhoto {
    /** En attente du filtre (modèle indisponible) : visible par son propriétaire seulement. */
    static final String PENDING="PENDING";
    /** Filtre passé : visible par les membres compatibles. */
    static final String APPROVED="APPROVED";
    /** Refusée par le filtre lors d'un nouvel essai : visible par son propriétaire, qui peut la retirer. */
    static final String REJECTED="REJECTED";
    /** Masquée après plusieurs signalements, en attente d'un administrateur. */
    static final String HIDDEN="HIDDEN";

    @Id @Column(length=36) String id;
    long owner;
    Instant created;
    @Lob @Column(length=6291456) byte[] jpeg;
    /** Null pour les photos d'avant le filtre serveur : traitées comme en attente. */
    @Column(length=12) String status;
    /** Dernière décision d'un administrateur : seuls les signalements postérieurs comptent. */
    Instant reviewedAt;
    Instant lastAttempt;

    protected GalleryPhoto() {}
    GalleryPhoto(String id,long owner,byte[] jpeg,String status) {
        this.id=id;
        this.owner=owner;
        this.jpeg=jpeg;
        this.status=status;
        this.created=Instant.now();
    }

    String state() { return status==null ? PENDING : status; }
}

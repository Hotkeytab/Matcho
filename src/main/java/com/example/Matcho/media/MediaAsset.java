package com.example.Matcho.media;

import jakarta.persistence.*;

/** Contenu privé en base. Une photo de profil a un destinataire nul et une clé stable. */
@Entity
@Table(name="private_media")
class MediaAsset {
    @Id String assetKey;
    long ownerId;
    Long recipientId;
    String mime;
    @Lob @Column(length=6291456)
    byte[] payload;

    protected MediaAsset() {}

    MediaAsset(String key,long owner,Long peer,MediaCodec.Content content) {
        assetKey=key;
        ownerId=owner;
        recipientId=peer;
        mime=content.mime();
        payload=content.bytes();
    }
}

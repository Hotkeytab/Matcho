package com.example.Matcho.matching;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Une ligne par participant permet de garder les favoris et les likes privés. */
@Entity
@Table(name="encounters", indexes=@Index(columnList="memberId,startedAt"))
class Encounter {
    @Id String entryId;
    long memberId;
    long peerId;
    String room;
    Instant startedAt;
    boolean directCall;
    boolean liked;
    boolean favorite;

    protected Encounter() {}

    Encounter(long member, long peer, UUID room, Instant now, boolean direct) {
        entryId=member + ":" + room;
        memberId=member;
        peerId=peer;
        this.room=room.toString();
        startedAt=now;
        directCall=direct;
    }

    EncounterController.Entry view(boolean friend, boolean matched) {
        return new EncounterController.Entry(room,peerId,startedAt,directCall,liked,favorite,friend,matched);
    }
}

package com.example.Matcho.social;

import jakarta.persistence.*;

/** Blocage directionnel qui interdit les échanges dans les deux sens. */
@Entity
@Table(name="member_blocks", indexes=@Index(columnList="targetId"))
public class MemberBlock {
    @Id String pairKey;
    long ownerId;
    long targetId;

    /** Constructeur de persistance. */
    protected MemberBlock() {}
    MemberBlock(long owner, long target) {
        pairKey = owner + ":" + target;
        ownerId = owner;
        targetId = target;
    }
}

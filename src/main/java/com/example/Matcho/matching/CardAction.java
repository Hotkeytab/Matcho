package com.example.Matcho.matching;

import jakarta.persistence.*;

@Entity
@Table(name="card_actions",indexes={@Index(columnList="actor,peer"),@Index(columnList="peer,kind")})
class CardAction {
    @Id @Column(length=90) String id;
    long actor;
    long peer;
    @Column(length=36) String kind;

    protected CardAction() {}
    CardAction(String id,long actor,long peer,String kind) {
        this.id=id;
        this.actor=actor;
        this.peer=peer;
        this.kind=kind;
    }
}

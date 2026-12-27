package com.example.Matcho.astral;

import jakarta.persistence.EntityManager;

public record PublicStyle(boolean privateLikes, String intent, Integer pet, String badge, Integer frame) {
    public static PublicStyle forUser(EntityManager db, long id) {
        var row = db.createQuery("select a.privateLikes,a.intent,a.publicPet,a.showBadge,a.chosenFrame from AstralAccount a where a.owner=?1",Object[].class)
            .setParameter(1,id).getResultList();
        if (row.isEmpty()) return new PublicStyle(false,"",null,"",null);
        Object[] fields = row.get(0);
        return new PublicStyle(Boolean.TRUE.equals(fields[0]),(String)fields[1],(Integer)fields[2],
            Boolean.TRUE.equals(fields[3]) ? Compliments.badge(db,id) : "",(Integer)fields[4]);
    }
}

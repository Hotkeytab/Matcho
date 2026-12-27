package com.example.Matcho.matching;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Position approximative pour la distance dans Matching, séparée du compte. Arrondie à 0,01° (environ 1 km)
 * dès réception ; la valeur exacte n'est jamais enregistrée ni renvoyée. Le rayon est un choix du titulaire.
 */
@Entity
@Table(name="member_places", indexes=@Index(name="member_places_lat_lon", columnList="lat,lon"))
public class MemberPlace {
    /** Rayon appliqué tant que le titulaire n'en a pas choisi (km). */
    public static final int DEFAULT_RADIUS = 50;
    public static final int MIN_RADIUS = 5;
    public static final int MAX_RADIUS = 200;
    /** Une position plus ancienne n'est plus utilisée (ni filtre ni distance affichée). */
    public static final long MAX_AGE_SECONDS = 30L * 24 * 3600;

    @Id Long memberId;
    Double lat;
    Double lon;
    Integer radius;
    Instant updatedAt;

    protected MemberPlace() {}

    MemberPlace(long memberId) { this.memberId = memberId; }

    static double round(double value) { return Math.round(value * 100.0) / 100.0; }

    void locate(double lat, double lon, Instant now) {
        this.lat = round(lat);
        this.lon = round(lon);
        this.updatedAt = now;
    }

    void forget() {
        lat = null;
        lon = null;
        updatedAt = null;
    }

    boolean located(Instant now) {
        return lat != null && lon != null && updatedAt != null && updatedAt.isAfter(now.minusSeconds(MAX_AGE_SECONDS));
    }

    int radius() { return radius == null ? DEFAULT_RADIUS : radius; }

    /** Distance orthodromique en km entre deux positions déjà arrondies. */
    static double km(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 6371.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /**
     * Distance publiée : en km entiers, jamais en dessous de 2 (« à moins de 2 km ») pour ne pas révéler
     * davantage que l'arrondi ; par pas de 5 km au-delà de 20 km.
     */
    static int shown(double km) {
        if (km < 2) return 2;
        if (km <= 20) return (int) Math.round(km);
        return (int) (Math.round(km / 5.0) * 5);
    }
}

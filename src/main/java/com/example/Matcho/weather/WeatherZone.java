package com.example.Matcho.weather;

import jakarta.persistence.*;

/**
 * Dernière prévision connue d'une zone de 0,1° (environ 10 km). Aucune donnée de membre : seule la
 * zone arrondie est enregistrée, jamais qui l'a demandée.
 */
@Entity
@Table(name = "weather_zones")
public class WeatherZone {
    @Id @Column(length = 16) String zone;
    @Column(length = 48) String symbol;
    Double temperature, wind;
    long fetchedMillis, expiresMillis;
    @Column(length = 64) String lastModified;
}

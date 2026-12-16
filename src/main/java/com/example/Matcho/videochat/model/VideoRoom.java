package com.example.Matcho.videochat.model;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

import com.example.Matcho.User.model.User;

import jakarta.persistence.*;

/**
 * Salon nommé persistant avec ses participants. Les appels aléatoires utilisent des identifiants de
 * salle temporaires.
 */
@Entity
@Table(name = "video_rooms")
public class VideoRoom {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String roomName;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @ManyToMany
    @JoinTable(
        name = "room_users",
        joinColumns = @JoinColumn(name = "room_id"),
        inverseJoinColumns = @JoinColumn(name = "user_id")
    )
    private Set<User> participants = new HashSet<>();

    /** Initialise la date de création du salon. */
    public VideoRoom() {
        this.createdAt = LocalDateTime.now();
    }

    /** @return identifiant technique attribué lors de la persistance */
    public Long getId() {
        return id;
    }

    /** @param id identifiant technique attribué lors de la persistance */
    public void setId(Long id) {
        this.id = id;
    }

    /** @return nom unique du salon persistant */
    public String getRoomName() {
        return roomName;
    }

    /** @param roomName nom unique du salon persistant */
    public void setRoomName(String roomName) {
        this.roomName = roomName;
    }

    /** @return date de création enregistrée par le serveur */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /** @param createdAt date de création enregistrée par le serveur */
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    /** @return ensemble des comptes associés au salon */
    public Set<User> getParticipants() {
        return participants;
    }

    /** @param participants ensemble des comptes associés au salon */
    public void setParticipants(Set<User> participants) {
        this.participants = participants;
    }
}
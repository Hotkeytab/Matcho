package com.example.Matcho.videochat.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Matcho.videochat.model.VideoRoom;

import java.util.Optional;

/** Accès aux salons persistants par identifiant ou nom unique. */
@Repository
public interface VideoRoomRepository extends JpaRepository<VideoRoom, Long> {
    
    /**
     * Recherche le salon par son nom unique. Le résultat est vide si ce nom est inconnu.
     *
     * @param roomName nom unique du salon
     * @return salon correspondant si présent
     */
    Optional<VideoRoom> findByRoomName(String roomName);
}
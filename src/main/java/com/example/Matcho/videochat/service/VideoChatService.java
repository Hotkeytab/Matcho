package com.example.Matcho.videochat.service;

import com.example.Matcho.User.model.User;
import com.example.Matcho.User.repository.UserRepository;
import com.example.Matcho.videochat.model.VideoRoom;
import com.example.Matcho.videochat.repository.VideoRoomRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Gère les salons nommés persistants, indépendamment des paires temporaires de MatchingService. */
@Service
public class VideoChatService {

    private final VideoRoomRepository videoRoomRepository;
    private final UserRepository userRepository;

    /**
     * Relie les salons persistants aux comptes des participants.
     * @param videoRoomRepository dépôt des salons
     * @param userRepository dépôt des comptes
     */
    public VideoChatService(VideoRoomRepository videoRoomRepository, UserRepository userRepository) {
        this.videoRoomRepository = videoRoomRepository;
        this.userRepository = userRepository;
    }

    /**
     * Horodate le salon et retourne l’entité enregistrée avec son identifiant.
     *
     * @param videoRoom salon à enregistrer
     * @return salon créé
     */
    public VideoRoom createRoom(VideoRoom videoRoom) {
        videoRoom.setCreatedAt(LocalDateTime.now());
        return videoRoomRepository.save(videoRoom);
    }

    /**
     * Retourne le salon correspondant au nom unique ou lève une exception si le salon est absent.
     *
     * @param roomName nom unique du salon
     * @return salon associé à ce nom
     */
    public VideoRoom getRoomByName(String roomName) {
        return videoRoomRepository.findByRoomName(roomName)
                .orElseThrow(() -> new RuntimeException("Room not found"));
    }

    /**
     * Retourne la liste complète des salons persistés.
     *
     * @return liste des salons persistés
     */
    public List<VideoRoom> getAllRooms() {
        return videoRoomRepository.findAll();
    }

    /**
     * Recherche le salon et le compte, ajoute le participant à l’ensemble et retourne le salon
     * sauvegardé.
     *
     * @param roomName nom unique du salon
     * @param userId identifiant du compte
     * @return salon après ajout
     */
    public VideoRoom addUserToRoom(String roomName, Long userId) {
        VideoRoom videoRoom = getRoomByName(roomName);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        videoRoom.getParticipants().add(user);
        return videoRoomRepository.save(videoRoom);
    }

    /**
     * Retire le compte de l’ensemble des participants puis retourne le salon sauvegardé.
     *
     * @param roomName nom unique du salon
     * @param userId identifiant du compte
     * @return salon après retrait
     */
    public VideoRoom removeUserFromRoom(String roomName, Long userId) {
        VideoRoom videoRoom = getRoomByName(roomName);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));
        videoRoom.getParticipants().remove(user);
        return videoRoomRepository.save(videoRoom);
    }

    /**
     * Résout le nom avant suppression. Un salon inconnu provoque une exception.
     *
     * @param roomName nom unique du salon
     */
    public void deleteRoom(String roomName) {
        VideoRoom videoRoom = getRoomByName(roomName);
        videoRoomRepository.delete(videoRoom);
    }

    /**
     * Retourne l’ensemble des comptes associés au salon nommé.
     *
     * @param roomName nom unique du salon
     * @return participants rattachés au salon
     */
    public Set<User> getParticipantsInRoom(String roomName) {
        VideoRoom videoRoom = getRoomByName(roomName);
        return videoRoom.getParticipants();
    }
}
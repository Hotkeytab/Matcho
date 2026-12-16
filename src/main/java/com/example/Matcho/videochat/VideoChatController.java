package com.example.Matcho.videochat;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.Matcho.videochat.model.VideoRoom;
import com.example.Matcho.videochat.service.VideoChatService;

import java.util.List;

/**
 * Administration des anciens salons persistés. Les rencontres aléatoires utilisent MatchController et
 * VideoSocket.
 */
@RestController
@RequestMapping("/api/video-chat")
public class VideoChatController {

    private final VideoChatService videoChatService;

    /**
     * Expose les opérations administratives du service de salons.
     * @param videoChatService service des salons persistés
     */
    public VideoChatController(VideoChatService videoChatService) {
        this.videoChatService = videoChatService;
    }

    /**
     * Administration. JSON de salon en entrée. Retourne le salon historique créé.
     *
     * @param videoRoom salon à enregistrer
     * @return salon créé
     */
    @PostMapping("/rooms")
    public ResponseEntity<VideoRoom> createRoom(@RequestBody VideoRoom videoRoom) {
        VideoRoom createdRoom = videoChatService.createRoom(videoRoom);
        return ResponseEntity.ok(createdRoom);
    }

    /**
     * Administration. Sans paramètre, retourne les salons historiques.
     *
     * @return liste des salons persistés
     */
    @GetMapping("/rooms")
    public ResponseEntity<List<VideoRoom>> getAllRooms() {
        List<VideoRoom> rooms = videoChatService.getAllRooms();
        return ResponseEntity.ok(rooms);
    }

    /**
     * Administration. Nom en entrée. Retourne le salon historique correspondant.
     *
     * @param roomName nom unique du salon
     * @return salon associé à ce nom
     */
    @GetMapping("/rooms/{roomName}")
    public ResponseEntity<VideoRoom> getRoomByName(@PathVariable String roomName) {
        VideoRoom room = videoChatService.getRoomByName(roomName);
        return room != null ? ResponseEntity.ok(room) : ResponseEntity.notFound().build();
    }

    /**
     * Administration. Nom et userId en entrée. Retourne le salon après ajout du participant.
     *
     * @param roomName nom unique du salon
     * @param userId identifiant du compte
     * @return salon actualisé après ajout du compte
     */
    @PostMapping("/rooms/{roomName}/join")
    public ResponseEntity<VideoRoom> joinRoom(@PathVariable String roomName, @RequestParam Long userId) {
        VideoRoom updatedRoom = videoChatService.addUserToRoom(roomName, userId);
        return ResponseEntity.ok(updatedRoom);
    }

    /**
     * Administration. Nom et userId en entrée. Retourne le salon après retrait du participant.
     *
     * @param roomName nom unique du salon
     * @param userId identifiant du compte
     * @return salon actualisé après retrait du compte
     */
    @PostMapping("/rooms/{roomName}/leave")
    public ResponseEntity<VideoRoom> leaveRoom(@PathVariable String roomName, @RequestParam Long userId) {
        VideoRoom updatedRoom = videoChatService.removeUserFromRoom(roomName, userId);
        return ResponseEntity.ok(updatedRoom);
    }
}

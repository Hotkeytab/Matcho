package com.example.Matcho.matching;

import com.example.Matcho.User.CurrentUser;
import java.security.Principal;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;

/**
 * Accès HTTP à la même file de rencontres que la WebSocket. Le principal détermine toujours le
 * participant.
 */
@RestController
@RequestMapping("/api/matches")
class MatchController {
    private final MatchingService service;
    private final CurrentUser users;

    MatchController(MatchingService service, CurrentUser users) {
        this.service = service;
        this.users = users;
    }

    /**
     * JWT d’un adulte déclaré avec adresse confirmée. Retourne la rencontre (200) ou la mise en attente (202).
     *
     * @param principal identité authentifiée par Spring Security
     * @return réponse 200 avec la rencontre ou 202 sans corps
     */
    @PostMapping
    ResponseEntity<MatchingService.Match> join(Principal principal) {
        users.requireVideoAccess(principal);
        return service.join(users.id(principal)).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.accepted().build());
    }

    /**
     * UUID de salle active. Change de partenaire et retourne une rencontre (200), une attente (202) ou un conflit (409).
     *
     * @param principal identité authentifiée par Spring Security
     * @param room UUID de la rencontre en cours
     * @return réponse 200 avec la rencontre ou 202 sans corps
     */
    @PostMapping("/{room}/next")
    ResponseEntity<MatchingService.Match> next(Principal principal, @PathVariable UUID room) {
        users.requireVideoAccess(principal);
        return service.next(users.id(principal), room).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.accepted().build());
    }

    /**
     * JWT en entrée. Ferme la rencontre ou retire le membre de la file. Retourne 200 sans contenu.
     *
     * @param principal identité authentifiée par Spring Security
     */
    @DeleteMapping
    void leave(Principal principal) {
        service.leave(users.id(principal));
    }

    /**
     * UUID de salle et motif texte de 1 à 255 caractères. Signale puis termine la rencontre, retourne 200 ou 409.
     *
     * @param principal identité authentifiée par Spring Security
     * @param room UUID de la rencontre en cours
     * @param reason motif du signalement, de 1 à 255 caractères
     */
    @PostMapping("/{room}/reports")
    void report(Principal principal, @PathVariable UUID room, @RequestBody String reason) {
        service.report(users.id(principal), room, reason);
    }

    /**
     * UUID et JSON kind, data. Transmet au partenaire uniquement. Retourne 200, 400, 409 ou 429.
     *
     * @param principal identité authentifiée par Spring Security
     * @param room UUID de la rencontre en cours
     * @param signal type et contenu du signal destiné à l’autre participant
     */
    @PostMapping("/{room}/signals")
    void send(Principal principal, @PathVariable UUID room, @RequestBody MatchingService.Signal signal) {
        service.send(users.id(principal), room, signal);
    }

    /**
     * UUID de la salle. Retourne et retire les signaux en attente du titulaire ou refuse avec 409.
     *
     * @param principal identité authentifiée par Spring Security
     * @param room UUID de la rencontre en cours
     * @return signaux en attente dans leur ordre d’arrivée
     */
    @PostMapping("/{room}/poll")
    List<MatchingService.Signal> poll(Principal principal, @PathVariable UUID room) {
        return service.receive(users.id(principal), room);
    }
}

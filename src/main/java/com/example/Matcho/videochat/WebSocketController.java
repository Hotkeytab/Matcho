package com.example.Matcho.videochat;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.SendTo;
import org.springframework.stereotype.Controller;
import org.springframework.web.util.HtmlUtils;

/** Contrôleur du prototype STOMP à destinations partagées. Les échanges privés passent par VideoSocket. */
@Controller
public class WebSocketController {

    /**
     * Ancien transport désactivé. Texte entrant transformé en annonce publique d’arrivée.
     *
     * @param message message reçu du client
     * @return annonce échappée du canal historique
     */
    @MessageMapping("/video-chat/join")
    @SendTo("/topic/room")
    public String joinRoom(String message) {
        return HtmlUtils.htmlEscape(message) + " joined the room!";
    }

    /**
     * Ancien transport désactivé. Texte entrant transformé en annonce publique de départ.
     *
     * @param message message reçu du client
     * @return annonce échappée du canal historique
     */
    @MessageMapping("/video-chat/leave")
    @SendTo("/topic/room")
    public String leaveRoom(String message) {
        return HtmlUtils.htmlEscape(message) + " left the room!";
    }

    /**
     * Ancien transport désactivé. Texte entrant échappé puis publié sur le canal commun.
     *
     * @param message message reçu du client
     * @return message échappé
     */
    @MessageMapping("/video-chat/message")
    @SendTo("/topic/messages")
    public String sendMessage(String message) {
        return HtmlUtils.htmlEscape(message);
    }
}
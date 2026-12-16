package com.example.Matcho.Config.WebSocket;

import org.springframework.messaging.*;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;

/**
 * Intercepteur prévu pour le transport STOMP historique. Son application nécessite un enregistrement sur
 * le canal entrant.
 */
public class JwtChannelInterceptor implements ChannelInterceptor {
    /**
     * Transmet la trame si ses en-têtes Spring contiennent un principal et la supprime sinon.
     *
     * @param message message reçu du client
     * @param channel canal de la connexion concernée
     * @return trame autorisée ou null en l’absence de principal
     */
    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        return SimpMessageHeaderAccessor.getUser(message.getHeaders()) == null ? null : message;
    }
}

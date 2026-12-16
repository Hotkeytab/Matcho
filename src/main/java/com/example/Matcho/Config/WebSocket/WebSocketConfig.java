package com.example.Matcho.Config.WebSocket;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Configuration STOMP historique activée uniquement avec le profil legacy-stomp. Les rencontres privées
 * utilisent un autre transport.
 */
@Configuration
@org.springframework.context.annotation.Profile("legacy-stomp")
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    /**
     * Sépare les destinations du courtier local des commandes applicatives préfixées par /app.
     *
     * @param config configuration du courtier STOMP
     */
    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        config.enableSimpleBroker("/topic", "/queue");
        config.setApplicationDestinationPrefixes("/app");
    }

    /**
     * Déclare le point de connexion SockJS historique /ws, distinct de la WebSocket native /ws/video.
     *
     * @param registry registre Spring à configurer
     */
    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .withSockJS();
    }

}

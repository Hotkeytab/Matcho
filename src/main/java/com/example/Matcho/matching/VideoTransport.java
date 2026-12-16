package com.example.Matcho.matching;

import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.socket.config.annotation.*;

/** Déclare la WebSocket native de signalisation et le pool dédié aux écritures réseau. */
@Configuration
@EnableScheduling
@EnableWebSocket
class VideoTransport implements WebSocketConfigurer {
    private final VideoSocket handler;

    VideoTransport(VideoSocket handler) {
        this.handler = handler;
    }

    /**
     * Crée un pool partagé à file bornée pour éviter qu’un client lent monopolise le traitement des
     * rencontres.
     *
     * @return pool partagé des écritures WebSocket
     */
    @Bean
    static ThreadPoolTaskExecutor videoWriters() {
        var pool = new ThreadPoolTaskExecutor();
        pool.setCorePoolSize(4);
        pool.setMaxPoolSize(16);
        pool.setQueueCapacity(512);
        pool.setThreadNamePrefix("video-out-");
        return pool;
    }

    /**
     * Associe le gestionnaire vidéo au chemin /ws/video protégé par la chaîne de sécurité HTTP.
     *
     * @param registry registre Spring à configurer
     */
    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, "/ws/video");
    }
}

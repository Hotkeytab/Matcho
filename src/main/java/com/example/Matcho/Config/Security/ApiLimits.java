package com.example.Matcho.Config.Security;

import jakarta.servlet.http.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;
import static com.example.Matcho.Config.Security.RateLimits.Action.*;

/**
 * Applique les quotas HTTP après résolution de la route Spring, indépendamment des identifiants présents
 * dans le chemin.
 */
@Configuration
public class ApiLimits implements WebMvcConfigurer {
    private final RateLimits limits;

    ApiLimits(RateLimits limits) { this.limits = limits; }

    /**
     * Installe le contrôle général et les quotas par opération sur les API HTTP. Les trames WebSocket
     * sont comptées dans VideoSocket.
     *
     * @param registry registre Spring à configurer
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            /**
             * Décompte une requête par titulaire ou adresse distante, puis le quota de l’action
             * éventuelle. Un dépassement interrompt le traitement avec 429.
             *
             * @param request requête HTTP entrante
             * @param response réponse HTTP en cours de construction
             * @param handler gestionnaire sélectionné pour cette route
             * @return vrai si les contrôles de quota permettent de poursuivre
             */
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                String ip = "ip:" + request.getRemoteAddr();
                var principal = request.getUserPrincipal();
                String key = principal == null ? ip : "user:" + principal.getName();
                limits.check(REQUEST, key);
                String route = String.valueOf(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
                if (request.getMethod().equals("POST")) {
                    switch (route) {
                        case "/api/users/register" -> limits.check(REGISTER, ip);
                        case "/api/auth/refresh" -> limits.check(REFRESH, ip);
                        case "/api/matches", "/api/matches/{room}/next" -> limits.check(SEARCH, key);
                        case "/api/messages/{peer}", "/api/messages/{peer}/media", "/api/messages/{peer}/gifts" -> limits.check(MESSAGE, key);
                        case "/api/matches/{room}/reports", "/api/moderation/{peer}/reports" -> limits.check(REPORT, key);
                        case "/api/matches/{room}/signals" -> limits.check(SIGNAL, key);
                    }
                }
                return true;
            }
        }).addPathPatterns("/api/**");
    }
}

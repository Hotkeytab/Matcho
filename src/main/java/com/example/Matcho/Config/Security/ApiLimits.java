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

    private final com.example.Matcho.User.CurrentUser users;

    ApiLimits(RateLimits limits, com.example.Matcho.User.CurrentUser users) {
        this.limits = limits;
        this.users = users;
    }

    /**
     * Fonctions de mise en relation réservées aux adultes déclarés : messages, amis, code de contact, cadeaux,
     * gestes et jeux des compagnons, appels, rencontres, Matching et fiches des autres membres. Restent ouverts
     * le compte, le profil, la date de naissance, les réglages, le blocage, le signalement et la suppression.
     */
    private static final java.util.List<String> ADULT_ONLY = java.util.List.of("/api/messages", "/api/friends",
            "/api/contact-code", "/api/gifts", "/api/astral/gestures", "/api/astral/compliments", "/api/calls",
            "/api/matches", "/api/cards", "/api/encounters", "/api/video-chat", "/api/presence", "/api/members",
            "/api/users/{userId}/addFriend");
    /** Variables de chemin désignant l'autre membre : lui aussi doit être adulte. */
    private static final java.util.List<String> PEERS = java.util.List.of("peer", "recipient", "friendId");

    static boolean adultOnly(String route) {
        for (String prefix : ADULT_ONLY)
            if (route.equals(prefix) || route.startsWith(prefix + "/")) return true;
        return false;
    }

    private void requireAdults(HttpServletRequest request, HttpServletResponse response, java.security.Principal principal) {
        boolean allowed = users.adult(users.id(principal));
        if (allowed && request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof java.util.Map<?, ?> vars) {
            String route = String.valueOf(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
            for (Object key : PEERS) allowed &= adultPeer(vars.get(key));
            if (route.equals("/api/members/{id}")) allowed &= adultPeer(vars.get("id"));
        }
        if (!allowed) {
            response.setHeader("X-Matcho-Restriction", "adult");
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN, "adult");
        }
    }

    private boolean adultPeer(Object value) {
        if (value == null) return true;
        try { return users.adult(Long.parseLong(value.toString())); }
        catch (NumberFormatException e) { return false; }
    }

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
                response.setHeader("X-Matcho-Time", Long.toString(System.currentTimeMillis()));
                String ip = "ip:" + request.getRemoteAddr();
                var principal = request.getUserPrincipal();
                String key = principal == null ? ip : "user:" + principal.getName();
                limits.check(REQUEST, key);
                String route = String.valueOf(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
                if (principal != null && adultOnly(route)) requireAdults(request, response, principal);
                if (("POST".equals(request.getMethod()) && "/api/messages/{peer}/media".equals(route))
                        || ("PUT".equals(request.getMethod()) && ("/api/photo".equals(route) || route.startsWith("/api/cards/photos/"))))
                    limits.check(REQUEST,"media:"+ip);
                if ("PUT".equals(request.getMethod()) && route.startsWith("/api/cards/"))
                    limits.check(MESSAGE, "cards:" + key);
                if ("PUT".equals(request.getMethod()) && "/api/messages/{peer}/{id}".equals(route))
                    users.requireSelfie(principal);
                if (request.getMethod().equals("POST")) {
                    switch (route) {
                        case "/api/users/register" -> limits.check(REGISTER, ip);
                        case "/api/auth/refresh" -> limits.check(REFRESH, ip);
                        case "/api/matches", "/api/matches/{room}/next" -> limits.check(SEARCH, key);
                        case "/api/contact-code", "/api/contact-code/invite" -> limits.check(SEARCH, "code:" + key);
                        case "/api/selfie" -> limits.check(SEARCH, "selfie:" + key);
                        case "/api/messages/{peer}/capture" -> limits.check(MESSAGE, key);
                        case "/api/messages/{peer}", "/api/messages/{peer}/media", "/api/messages/{peer}/gifts" -> {
                            limits.check(MESSAGE, key);
                            users.requireSelfie(principal);
                        }
                        case "/api/matches/{room}/reports", "/api/moderation/{peer}/reports" -> limits.check(REPORT, key);
                        case "/api/matches/{room}/signals" -> limits.check(SIGNAL, key);
                    }
                }
                return true;
            }

            @Override
            public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
                if (response.getStatus() >= 400 && "/api/messages/{peer}/{messageId}/reaction".equals(
                        request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE))) {
                    org.slf4j.LoggerFactory.getLogger(ApiLimits.class)
                            .warn("Reaction {} HTTP {}", request.getMethod(), response.getStatus());
                }
            }
        }).addPathPatterns("/api/**");
    }
}

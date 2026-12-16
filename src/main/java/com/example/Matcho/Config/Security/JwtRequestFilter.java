package com.example.Matcho.Config.Security;

import com.example.Matcho.Auth.Sessions;
import com.example.Matcho.Utils.JwtUtil;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.server.ResponseStatusException;

/** Établit le principal Spring Security pour la requête courante à partir du jeton Bearer. */
@Component
public class JwtRequestFilter extends OncePerRequestFilter {
    private final Sessions sessions;
    private final JwtUtil jwt;

    /**
     * Associe la vérification cryptographique au contrôle de la session en base.
     * @param sessions service de sessions révocables
     * @param jwt vérificateur des jetons signés
     */
    public JwtRequestFilter(Sessions sessions, JwtUtil jwt) {
        this.sessions = sessions;
        this.jwt = jwt;
    }

    /**
     * Vérifie la signature puis la session et expose son identifiant pour la déconnexion. La route de
     * renouvellement utilise son propre jeton. Sans en-tête, les règles de la route décident de l’accès.
     *
     * @param request requête HTTP entrante
     * @param response réponse HTTP en cours de construction
     * @param chain filtres restants de la requête
     * @throws ServletException si le traitement HTTP échoue
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && !request.getRequestURI().equals(request.getContextPath() + "/api/auth/refresh")) {
            try {
                if (!header.startsWith("Bearer ")) throw new IllegalArgumentException();
                var claims = jwt.claims(header.substring(7));
                var account = sessions.validate(claims);
                request.setAttribute("sessionId", claims.get("sid", String.class));
                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(account, null, account.getAuthorities()));
            } catch (JwtException | IllegalArgumentException | ResponseStatusException e) {
                response.sendError(401);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}

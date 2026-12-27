package com.example.Matcho.Config.Security;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.example.Matcho.User.service.CustomUserDetailsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/** Définit les accès HTTP par ordre de priorité et les composants d’authentification de l’application. */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final Logger logger = LoggerFactory.getLogger(SecurityConfig.class);

    private final CustomUserDetailsService userDetailsService;
    private final JwtRequestFilter jwtRequestFilter;

    /**
     * Réunit les composants d’authentification de la chaîne HTTP.
     * @param userDetailsService source des identités et des rôles
     * @param jwtRequestFilter filtre Bearer de la chaîne HTTP
     */
    public SecurityConfig(CustomUserDetailsService userDetailsService, JwtRequestFilter jwtRequestFilter) {
        this.userDetailsService = userDetailsService;
        this.jwtRequestFilter = jwtRequestFilter;
    }

    /**
     * Les règles spécifiques précèdent les règles générales. Les routes sans correspondance sont
     * refusées. L’identité est rétablie à chaque requête sans session HTTP.
     *
     * @param http configuration HTTP fournie par Spring Security
     * @param users service de résolution du titulaire actif
     * @return chaîne de sécurité pour les requêtes HTTP
     * @throws Exception si la configuration de sécurité échoue
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, com.example.Matcho.User.CurrentUser users) throws Exception {
    	
        logger.info("Configuring security chain");

        http
            .csrf(csrf -> csrf.disable())
            .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, error) -> response.sendError(401)))
            .authorizeHttpRequests(authz -> authz
                // Le renvoi interne vers /error doit conserver le statut d’origine (400, 404, 409…)
                // au lieu d’être refusé et transformé en 401. Aucun détail n’est exposé (include-message=never).
                .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                // Fin d'un flux SSE (/api/messages/events) : la reprise asynchrone interne ne repasse pas
                // par le filtre JWT. La requête d'origine a déjà été autorisée ; ce type de dispatch
                // ne peut pas être déclenché depuis l'extérieur.
                .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ASYNC).permitAll()
                .requestMatchers(request -> request.getLocalPort()==19191
                    && "127.0.0.1".equals(request.getLocalAddr())
                    && "127.0.0.1".equals(request.getRemoteAddr())
                    && "GET".equals(request.getMethod())
                    && "/actuator/prometheus".equals(request.getRequestURI())).permitAll()
                .requestMatchers("/api/users/register").permitAll()
                .requestMatchers("/api/authenticate", "/api/auth/refresh", "/api/auth/google",
                        "/api/auth/password/forgot", "/api/auth/password/reset").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/profiles").authenticated()
                .requestMatchers("/api/profiles", "/api/profiles/location/**", "/api/profiles/createdAfter/**").hasRole("ADMIN")
                .requestMatchers("/api/video-chat/**", "/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/users/{id}", "/api/users/{id}/addFriend/*", "/api/users/{id}/removeFriend/*")
                .access((authentication, context) -> new org.springframework.security.authorization.AuthorizationDecision(
                    authentication.get().isAuthenticated() && !(authentication.get() instanceof org.springframework.security.authentication.AnonymousAuthenticationToken)
                    && String.valueOf(users.id(authentication.get())).equals(context.getVariables().get("id"))))
                .requestMatchers("/api/users/**").hasRole("ADMIN")
                .requestMatchers("/api/**", "/ws/video").authenticated()
                .anyRequest().denyAll())
            .httpBasic(basic -> basic.disable())
            .sessionManagement(management -> management.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .addFilterBefore(jwtRequestFilter, UsernamePasswordAuthenticationFilter.class);
        
        logger.info("Security chain configured successfully");

        return http.build();
    }

    /**
     * Construit le gestionnaire qui vérifie les identifiants avec le service de comptes et le même
     * encodeur BCrypt.
     *
     * @param http configuration HTTP fournie par Spring Security
     * @return gestionnaire des authentifications par mot de passe
     * @throws Exception si la configuration de sécurité échoue
     */
    @Bean
    public AuthenticationManager authenticationManager(HttpSecurity http) throws Exception {
        AuthenticationManagerBuilder authenticationManagerBuilder = http.getSharedObject(AuthenticationManagerBuilder.class);
        authenticationManagerBuilder.userDetailsService(userDetailsService).passwordEncoder(passwordEncoder());
        return authenticationManagerBuilder.build();
    }

    /**
     * Fournit l’encodeur BCrypt utilisé par Spring Security et le changement de mot de passe.
     *
     * @return encodeur BCrypt partagé
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
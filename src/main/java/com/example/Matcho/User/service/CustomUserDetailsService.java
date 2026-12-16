package com.example.Matcho.User.service;

import java.util.ArrayList;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.example.Matcho.User.model.User;
import com.example.Matcho.User.repository.UserRepository;

/** Adapte les comptes persistés au contrat d’authentification Spring Security. */
@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    /**
     * Utilise le dépôt des comptes comme source des identités Spring.
     * @param userRepository dépôt des comptes
     */
    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;}

    /**
     * Charge le mot de passe encodé et le rôle du compte. Seul le statut actif autorise la connexion. Un
     * pseudonyme inconnu déclenche UsernameNotFoundException.
     *
     * @param username pseudonyme du compte
     * @return identité utilisée par Spring Security
     * @throws UsernameNotFoundException si la configuration de sécurité échoue
     */
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsername(username);
        if (user == null) {
            throw new UsernameNotFoundException("User not found with username: " + username);
        }
        return new org.springframework.security.core.userdetails.User(user.getUsername(), user.getPassword(),
                "active".equalsIgnoreCase(user.getStatus()), true, true, true,
                org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_" + user.getRole().getName()));
    }
}
package com.example.Matcho.User.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import com.example.Matcho.Profile.model.Profile;
import com.example.Matcho.User.model.Role;
import com.example.Matcho.User.model.User;
import com.example.Matcho.User.repository.RoleRepository;
import com.example.Matcho.User.repository.UserRepository;

/** Gère le cycle de vie des comptes et des contacts. Les appelants vérifient les droits du demandeur. */
@Service
public class UserService {
    private final UserRepository userRepository;
    private final com.example.Matcho.social.Contacts contacts;
    private final RoleRepository roleRepository;
    private final com.example.Matcho.Auth.Sessions sessions;

    /**
     * Rassemble la gestion des comptes, des rôles et de la révocation.
     * @param userRepository dépôt des comptes
     * @param roleRepository dépôt des rôles
     * @param contacts gestion centralisée du consentement mutuel
     * @param sessions service de sessions révocables
     */
    @Autowired
    public UserService(UserRepository userRepository, RoleRepository roleRepository, com.example.Matcho.Auth.Sessions sessions,
                       com.example.Matcho.social.Contacts contacts) {
        this.contacts = contacts;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.sessions = sessions;
    }

    /**
     * Complète au besoin le rôle USER et relie le profil au compte dans les deux sens avant la
     * sauvegarde en cascade.
     *
     * @param user compte concerné
     * @return compte enregistré avec son profil
     */
    public User saveUser(User user) {
        if (user.getRole() == null) {
            Role defaultRole = roleRepository.findByName("USER");
            user.setRole(defaultRole);
        }

        if (user.getProfile() == null ) {
            Profile profile = new Profile();
            profile.setBio("New user profile");
            profile.setCreatedAt(LocalDateTime.now());
            profile.setUpdatedAt(LocalDateTime.now());
            profile.setUser(user);
            user.setProfile(profile);
        }

        return userRepository.save(user);
    }

    /**
     * Applique les champs personnels fournis. Le pseudonyme, le mot de passe et l’adresse sont refusés
     * ici. La date de naissance ne peut être renseignée qu’une fois.
     *
     * @param id identifiant du compte concerné
     * @param userUpdates champs personnels à modifier
     * @return compte mis à jour
     */
    public User updateUser(Long id, User userUpdates) {
        User existingUser = userRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("User not found with id " + id));

        if (userUpdates.getPassword() != null || userUpdates.getEmail() != null || userUpdates.getUsername() != null)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
        for (String value : new String[]{userUpdates.getGender(), userUpdates.getFirstName(), userUpdates.getLastName(),
                userUpdates.getPhoneNumber(), userUpdates.getProfile() == null ? null : userUpdates.getProfile().getLocation()}) {
            if (value != null && (value.isBlank() || value.length() > 255))
                throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
        }
        if (userUpdates.getCountry() != null) {
            if (!userUpdates.getCountry().matches("[A-Za-z]{2}"))
                throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);
            existingUser.setCountry(userUpdates.getCountry().toUpperCase(java.util.Locale.ROOT));
        }
        if (userUpdates.getGender() != null && !userUpdates.getGender().isEmpty()) {
            existingUser.setGender(userUpdates.getGender());
        }

        if (userUpdates.getFirstName() != null && !userUpdates.getFirstName().isEmpty()) {
            existingUser.setFirstName(userUpdates.getFirstName());
        }

        if (userUpdates.getLastName() != null && !userUpdates.getLastName().isEmpty()) {
            existingUser.setLastName(userUpdates.getLastName());
        }

        if (userUpdates.getPhoneNumber() != null && !userUpdates.getPhoneNumber().isEmpty()) {
            existingUser.setPhoneNumber(userUpdates.getPhoneNumber());
        }

        if (existingUser.getDateOfBirth() == null && userUpdates.getDateOfBirth() != null) {
            existingUser.setDateOfBirth(userUpdates.getDateOfBirth());
        }

        if (userUpdates.getProfile() != null && userUpdates.getProfile().getLocation() != null
                && !userUpdates.getProfile().getLocation().isEmpty()) {
            if (existingUser.getProfile() == null) {
                existingUser.setProfile(new Profile());
            }
            existingUser.getProfile().setLocation(userUpdates.getProfile().getLocation());
        }

        existingUser.setUpdatedAt(LocalDateTime.now());

        return userRepository.save(existingUser);
    }

    /**
     * Retourne le compte correspondant à l’identifiant ou null si le compte est absent.
     *
     * @param id identifiant du compte concerné
     * @return compte trouvé ou valeur absente si aucun compte ne correspond
     */
    public User getUserById(Long id) {
        return userRepository.findById(id).orElse(null);
    }

    /**
     * Retourne tous les comptes sans pagination pour l’annuaire administratif.
     *
     * @return ensemble des comptes enregistrés
     */
    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    /**
     * Retourne le compte du pseudonyme fourni ou null si aucun compte ne correspond.
     *
     * @param username pseudonyme du compte
     * @return compte trouvé ou valeur absente si aucun compte ne correspond
     */
    public User getUserByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    /**
     * Retourne le compte associé à l’adresse ou null si elle est inconnue.
     *
     * @param email adresse électronique recherchée
     * @return compte trouvé ou valeur absente si aucun compte ne correspond
     */
    public User getUserByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    /**
     * Retourne le compte associé au numéro ou null si aucun compte ne correspond.
     *
     * @param phoneNumber numéro de téléphone recherché
     * @return compte trouvé ou valeur absente si aucun compte ne correspond
     */
    public User getUserByPhoneNumber(String phoneNumber) {
        return userRepository.findByPhoneNumber(phoneNumber);
    }

    /**
     * Révoque les sessions du compte et demande sa suppression dans la même transaction.
     *
     * @param id identifiant du compte concerné
     */
    @org.springframework.transaction.annotation.Transactional
    public void deleteUser(Long id) {
        userRepository.findById(id).ifPresent(user -> {
            sessions.revokeAll(user.getUsername());
            contacts.forget(id);
            userRepository.delete(user);
        });
    }
    
    /**
     * Crée une invitation. Son destinataire doit accepter depuis la route des demandes reçues.
     *
     * @param userId identifiant du compte
     * @param friendId identifiant du contact
     * @return compte après ajout du contact
     */
    public User addFriend(Long userId, Long friendId) {
        contacts.invite(userId, friendId);
        return getUserById(userId);
    }
    
    /**
     * Retire les deux liens sans effacer les anciens messages de la conversation.
     *
     * @param userId identifiant du compte
     * @param friendId identifiant du contact
     * @return compte après suppression du contact
     */
    public User removeFriend(Long userId, Long friendId) {
        contacts.remove(userId, friendId);
        return getUserById(userId);
    }

}
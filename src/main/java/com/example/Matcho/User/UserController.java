package com.example.Matcho.User;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.Matcho.Profile.model.Profile;
import com.example.Matcho.Profile.repository.ProfileRepository;
import com.example.Matcho.User.model.Role;
import com.example.Matcho.User.model.User;
import com.example.Matcho.User.repository.RoleRepository;
import com.example.Matcho.User.service.UserService;

/**
 * Inscription, gestion du compte personnel et annuaire administratif. Les règles de propriété sont
 * appliquées par SecurityConfig.
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final RoleRepository roleRepository;
    private final ProfileRepository profileRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    /**
     * Prépare les opérations d’inscription et de gestion du compte.
     * @param userService service de gestion des comptes
     * @param roleRepository dépôt des rôles
     * @param profileRepository dépôt des profils
     */
    @Autowired
    public UserController(UserService userService, RoleRepository roleRepository, ProfileRepository profileRepository) {
        this.userService = userService;
        this.roleRepository = roleRepository;
        this.profileRepository = profileRepository;
        this.passwordEncoder = new BCryptPasswordEncoder();
    }

    /**
     * Inscription publique. JSON username, password, email, gender, firstName, lastName, phoneNumber et dateOfBirth obligatoire (18 ans révolus). Retourne le compte sans mot de passe ou 400.
     *
     * @param user compte concerné
     * @return compte enregistré ou liste des erreurs de validation
     */
    @PostMapping("/register")
    public ResponseEntity<?> createUser(@RequestBody User user) {
        List<String> errors = new ArrayList<>();

        for (String value : new String[]{user.getGender(), user.getFirstName(), user.getLastName(), user.getPhoneNumber(), user.getCountry()}) {
            if (value != null && (value.isBlank() || value.length() > 255)) errors.add("Invalid personal field");
        }
        if (user.getUsername() != null && !user.getUsername().matches("[a-zA-Z0-9_.-]{3,48}"))
            errors.add("Invalid username");
        if (user.getEmail() != null && (!user.getEmail().matches("[^@ ]+@[^@ ]+[.][^@ ]+") || user.getEmail().length() > 254))
            errors.add("Invalid email");
        if (user.getPassword() != null && (user.getPassword().isBlank() || user.getPassword().length() < 12 ||
                user.getPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72))
            errors.add("Password length must be at least 12 characters and at most 72 bytes");
        if (user.getUsername() == null || user.getUsername().isEmpty()) {
            errors.add("Username cannot be null or empty");
        }

        if (user.getPassword() == null || user.getPassword().isEmpty()) {
            errors.add("Password cannot be null or empty");
        }

        if (user.getEmail() == null || user.getEmail().isEmpty()) {
            errors.add("Email cannot be null or empty");
        }

        if (user.getGender() == null || user.getGender().isEmpty()) {
            errors.add("Gender is required");
        }

        if (user.getFirstName() == null || user.getFirstName().isEmpty()) {
            errors.add("First name is required");
        }

        if (user.getLastName() == null || user.getLastName().isEmpty()) {
            errors.add("Last name is required");
        }

        if (user.getPhoneNumber() == null || user.getPhoneNumber().isEmpty()) {
            errors.add("Phone number is required");
        }

        // Winek est réservé aux adultes : date de naissance obligatoire, 18 ans révolus (UTC).
        if (!com.example.Matcho.User.CurrentUser.adult(user.getDateOfBirth())) errors.add("Adults only");

        Role role = roleRepository.findByName("USER");
        if (role == null) errors.add("Default role not found");
        if (!errors.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("errors", errors));
        }
        user.setId(null);
        user.setProfile(null);
        user.setFriends(new java.util.HashSet<>());
        user.setPrivileges(new java.util.HashSet<>());
        user.setRole(role);
        user.setCoins(0);
        user.setStatus("active");
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());

        User savedUser;
        try {
            savedUser = userService.saveUser(user);
        } catch (org.springframework.dao.DataIntegrityViolationException duplicate) {
            // Pseudonyme, adresse ou téléphone déjà utilisé (contraintes uniques) : 409 au lieu de 500.
            return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT).build();
        }

        return ResponseEntity.ok(savedUser);
    }

    /**
     * ID personnel et champs modifiables JSON. Retourne le compte actualisé ou 400 pour les champs protégés.
     *
     * @param id identifiant du compte concerné
     * @param userUpdates champs personnels à modifier
     * @return compte mis à jour
     */
    @PutMapping("/{id}")
    public ResponseEntity<User> updateUser(@PathVariable("id") Long id, @RequestBody User userUpdates) {
        try {
            return ResponseEntity.ok(userService.updateUser(id, userUpdates));
        } catch (org.springframework.dao.DataIntegrityViolationException duplicate) {
            // Téléphone déjà utilisé par un autre compte.
            return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT).build();
        }
    }

    /**
     * ID personnel en entrée. Retourne le compte sans mot de passe, sinon 403.
     *
     * @param id identifiant du compte concerné
     * @return compte trouvé ou valeur absente si aucun compte ne correspond
     */
    @GetMapping("/{id}")
    public ResponseEntity<User> getUserById(@PathVariable("id") Long id) {
        User user = userService.getUserById(id);
        return ResponseEntity.ok(user);
    }

    /**
     * Administration. Sans paramètre, retourne la liste des comptes.
     *
     * @return ensemble des comptes enregistrés
     */
    @GetMapping
    public ResponseEntity<List<User>> getAllUsers() {
        List<User> users = userService.getAllUsers();
        return ResponseEntity.ok(users);
    }

    /**
     * Administration. Recherche par pseudonyme et retourne le compte correspondant.
     *
     * @param username pseudonyme du compte
     * @return compte trouvé ou valeur absente si aucun compte ne correspond
     */
    @GetMapping("/username/{username}")
    public ResponseEntity<User> getUserByUsername(@PathVariable("username") String username) {
        User user = userService.getUserByUsername(username);
        return ResponseEntity.ok(user);
    }

    /**
     * Administration. Recherche par adresse e-mail et retourne le compte correspondant.
     *
     * @param email adresse électronique recherchée
     * @return compte trouvé ou valeur absente si aucun compte ne correspond
     */
    @GetMapping("/email/{email}")
    public ResponseEntity<User> getUserByEmail(@PathVariable("email") String email) {
        User user = userService.getUserByEmail(email);
        return ResponseEntity.ok(user);
    }

    /**
     * Administration. Recherche par téléphone et retourne le compte correspondant.
     *
     * @param phoneNumber numéro de téléphone recherché
     * @return compte trouvé ou valeur absente si aucun compte ne correspond
     */
    @GetMapping("/phone/{phoneNumber}")
    public ResponseEntity<User> getUserByPhoneNumber(@PathVariable("phoneNumber") String phoneNumber) {
        User user = userService.getUserByPhoneNumber(phoneNumber);
        return ResponseEntity.ok(user);
    }

    /**
     * Supprime son compte par ID. Retourne 204 ou 403 pour un autre titulaire.
     *
     * @param id identifiant du compte concerné
     * @return réponse 204 sans corps
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable("id") Long id) {
        userService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * ID personnel et ID du contact. Envoie une invitation et retourne le compte.
     *
     * @param userId identifiant du compte
     * @param friendId identifiant du contact
     * @return compte après ajout du contact
     */
    @PutMapping("/{userId}/addFriend/{friendId}")
    public ResponseEntity<User> addFriend(@PathVariable("userId") Long userId, @PathVariable("friendId") Long friendId) {
        User updatedUser = userService.addFriend(userId, friendId);
        return ResponseEntity.ok(updatedUser);
    }
    
    /**
     * ID personnel et ID du contact. Retire le contact et retourne le compte.
     *
     * @param userId identifiant du compte
     * @param friendId identifiant du contact
     * @return compte après suppression du contact
     */
    @DeleteMapping("/{userId}/removeFriend/{friendId}")
    public ResponseEntity<User> removeFriend(@PathVariable("userId") Long userId, @PathVariable("friendId") Long friendId) {
        User updatedUser = userService.removeFriend(userId, friendId);
        return ResponseEntity.ok(updatedUser);
    }
}

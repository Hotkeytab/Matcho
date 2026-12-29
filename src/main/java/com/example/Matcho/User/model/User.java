package com.example.Matcho.User.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.example.Matcho.Profile.model.Profile;
import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonManagedReference;

import jakarta.persistence.*;

/**
 * Compte persistant. Le mot de passe est accepté en entrée uniquement. Les contacts et privilèges ne
 * sont pas sérialisés dans les réponses.
 */
@Entity
@org.hibernate.annotations.DynamicUpdate
@Table(name = "users")
public class User {

	@Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(unique = true, length = 12)
    @com.fasterxml.jackson.annotation.JsonIgnore private String matchoCode;
    @com.fasterxml.jackson.annotation.JsonIgnore private Boolean cardPublished;
    private static final java.security.SecureRandom CODE_RANDOM = new java.security.SecureRandom();

    @PrePersist
    public void assignMatchoCode() {
        if (matchoCode != null) return;
        String alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder code = new StringBuilder(12);
        for (int i = 0; i < 12; i++) code.append(alphabet.charAt(CODE_RANDOM.nextInt(alphabet.length())));
        matchoCode = code.toString();
    }

    public String matchoCode() { return matchoCode; }
    public boolean cardPublished() { return Boolean.TRUE.equals(cardPublished); }
    public void publishCard(boolean publish) { cardPublished = publish; }

    @com.fasterxml.jackson.annotation.JsonIgnore private java.time.Instant selfiePassedAt;
    @com.fasterxml.jackson.annotation.JsonIgnore private String selfieNonce;
    @com.fasterxml.jackson.annotation.JsonIgnore private String selfieMoves;
    @com.fasterxml.jackson.annotation.JsonIgnore private Long selfieExpiry;
    @com.fasterxml.jackson.annotation.JsonIgnore private Long selfieIssued;

    @com.fasterxml.jackson.annotation.JsonIgnore private java.time.Instant photoMatchedAt;

    public boolean photoMatched() { return selfiePassed() && photoMatchedAt != null; }
    public void removePhotoBadge() {
        photoMatchedAt = null;
        beginStep(null, null, null, null);
    }
    public void completePhotoMatch() {
        completeSelfie();
        photoMatchedAt = selfiePassedAt;
    }

    public boolean selfiePassed() { return selfiePassedAt != null; }
    public String selfieNonce() { return selfieNonce; }
    public String selfieMoves() { return selfieMoves; }
    public Long selfieExpiry() { return selfieExpiry; }
    public Long selfieIssued() { return selfieIssued; }
    public void beginStep(String nonce, String moves, Long expiry, Long issued) {
        selfieNonce = nonce;
        selfieMoves = moves;
        selfieExpiry = expiry;
        selfieIssued = issued;
    }
    public void resetSelfie() {
        photoMatchedAt = null;
        selfiePassedAt = null;
        beginStep(null, null, null, null);
    }
    public void completeSelfie() {
        resetSelfie();
        selfiePassedAt = java.time.Instant.now();
    }

    @Column(nullable = false)
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.WRITE_ONLY)
    private String password;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String gender;

    @Column(nullable = false)
    private int coins;

    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    @Column(unique = true)

    private String phoneNumber;

    @Column
    private LocalDate dateOfBirth;
    
    @Column
    private String country;

    /** @return pays déclaré par le membre */
    public String getCountry() {
		return country;
	}

    /** @param country pays déclaré par le membre */
	public void setCountry(String country) {
		this.country = country;
	}

    private String status;

    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private Boolean emailVerified;

    /**
     * Traite une valeur absente sur un ancien compte comme une adresse non confirmée.
     *
     * @return vrai uniquement après confirmation de l’adresse
     */
    public boolean isEmailVerified() { return Boolean.TRUE.equals(emailVerified); }

    /** Marque l’adresse comme confirmée après consommation du code personnel par le contrôleur. */
    public void confirmEmail() { emailVerified = true; }

    /** Identifiant stable du compte Google lié (claim « sub »), jamais exposé. */
    @Column(unique = true, length = 64)
    @com.fasterxml.jackson.annotation.JsonIgnore private String googleSubject;

    /** @return identifiant Google lié, ou null */
    public String getGoogleSubject() { return googleSubject; }

    /** @param subject identifiant Google vérifié à lier au compte */
    public void linkGoogle(String subject) { googleSubject = subject; }

    @ManyToOne
    @JoinColumn(name = "role_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties({"users", "privileges"})
    private Role role;

    /** Côté inverse : la clé étrangère est profiles.user_id, le profil suit la suppression du compte. */
    @OneToOne(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonManagedReference
    private Profile profile;

    @ManyToMany
    @JoinTable(
        name = "friendships",
        joinColumns = @JoinColumn(name = "user_id"),
        inverseJoinColumns = @JoinColumn(name = "friend_id")
    )
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Set<User> friends;

    @ManyToMany
    @JoinTable(
        name = "user_privileges",
        joinColumns = @JoinColumn(name = "user_id"),
        inverseJoinColumns = @JoinColumn(name = "privilege_id")
    )
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Set<Privilege> privileges;

    // Null sur les comptes antérieurs, y compris ceux sans visite de la mascotte.
    @com.fasterxml.jackson.annotation.JsonIgnore private Boolean companionDefault = true;
    public boolean companionDefault() { return Boolean.TRUE.equals(companionDefault); }

    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    /** @return identifiant technique attribué lors de la persistance */
    public Long getId() {
  		return id;
  	}

    /** @param id identifiant technique attribué lors de la persistance */
  	public void setId(Long id) {
  		this.id = id;
  	}

    /** @return pseudonyme servant à la connexion */
  	public String getUsername() {
  		return username;
  	}

    /** @param username pseudonyme servant à la connexion */
  	public void setUsername(String username) {
  		this.username = username;
  	}

    /**
     * Renvoie la valeur interne utilisée pour l’authentification. Ne jamais l’inclure dans une réponse ou
     * un journal.
     *
     * @return valeur interne du champ confidentiel
     */
  	public String getPassword() {
  		return password;
  	}

    /** @param password mot de passe confidentiel fourni pour l’authentification */
  	public void setPassword(String password) {
  		this.password = password;
  	}

    /** @return adresse utilisée pour les confirmations du compte */
  	public String getEmail() {
  		return email;
  	}

    /** @param email adresse utilisée pour les confirmations du compte */
  	public void setEmail(String email) {
  		this.email = email;
  	}

    /** @return genre déclaré par le titulaire */
  	public String getGender() {
  		return gender;
  	}

    /** @param gender genre déclaré par le titulaire */
  	public void setGender(String gender) {
  		this.gender = gender;
  	}

    /** @return solde courant en jetons entiers */
  	public int getCoins() {
  		return coins;
  	}

    /**
     * Affecte le solde de l’entité. Les opérations financières doivent passer par WalletService pour
     * conserver leur historique.
     *
     * @param coins nouveau solde entier
     */
  	public void setCoins(int coins) {
  		this.coins = coins;
  	}

    /** @return prénom déclaré à l’inscription */
  	public String getFirstName() {
  		return firstName;
  	}

    /** @param firstName prénom déclaré à l’inscription */
  	public void setFirstName(String firstName) {
  		this.firstName = firstName;
  	}

    /** @return nom de famille déclaré à l’inscription */
  	public String getLastName() {
  		return lastName;
  	}

    /** @param lastName nom de famille déclaré à l’inscription */
  	public void setLastName(String lastName) {
  		this.lastName = lastName;
  	}

    /** @return numéro de téléphone associé au compte */
  	public String getPhoneNumber() {
  		return phoneNumber;
  	}

    /** @param phoneNumber numéro de téléphone associé au compte */
  	public void setPhoneNumber(String phoneNumber) {
  		this.phoneNumber = phoneNumber;
  	}

    /** @return date de naissance déclarée utilisée pour le contrôle vidéo */
  	public LocalDate getDateOfBirth() {
  		return dateOfBirth;
  	}

    /** @param dateOfBirth date de naissance déclarée utilisée pour le contrôle vidéo */
  	public void setDateOfBirth(LocalDate dateOfBirth) {
  		this.dateOfBirth = dateOfBirth;
  	}

    /** @return état du compte déterminant l’accès aux services */
  	public String getStatus() {
  		return status;
  	}

    /** @param status état du compte déterminant l’accès aux services */
  	public void setStatus(String status) {
  		this.status = status;
  	}

    /** @return rôle utilisé pour construire les autorités Spring */
  	public Role getRole() {
  		return role;
  	}

    /** @param role rôle utilisé pour construire les autorités Spring */
  	public void setRole(Role role) {
  		this.role = role;
  	}

    /** @return profil de présentation associé au compte */
  	public Profile getProfile() {
  		return profile;
  	}

    /** @param profile profil de présentation associé au compte */
  	public void setProfile(Profile profile) {
  		this.profile = profile;
  	}

    /** @return contacts ajoutés par le titulaire, sans garantie de réciprocité */
  	public Set<User> getFriends() {
  		return friends;
  	}

    /** @param friends contacts ajoutés par le titulaire, sans garantie de réciprocité */
  	public void setFriends(Set<User> friends) {
  		this.friends = friends;
  	}

    /** @return privilèges liés par la relation de persistance */
  	public Set<Privilege> getPrivileges() {
  		return privileges;
  	}

    /** @param privileges privilèges liés par la relation de persistance */
  	public void setPrivileges(Set<Privilege> privileges) {
  		this.privileges = privileges;
  	}

    /** @return date de création enregistrée par le serveur */
  	public LocalDateTime getCreatedAt() {
  		return createdAt;
  	}

    /** @param createdAt date de création enregistrée par le serveur */
  	public void setCreatedAt(LocalDateTime createdAt) {
  		this.createdAt = createdAt;
  	}

    /** @return date de la dernière modification enregistrée */
  	public LocalDateTime getUpdatedAt() {
  		return updatedAt;
  	}

    /** @param updatedAt date de la dernière modification enregistrée */
  	public void setUpdatedAt(LocalDateTime updatedAt) {
  		this.updatedAt = updatedAt;
  	}

}

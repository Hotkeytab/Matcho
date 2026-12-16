package com.example.Matcho.Profile.model;

import java.time.LocalDateTime;

import com.example.Matcho.User.model.User;
import com.fasterxml.jackson.annotation.JsonBackReference;

import jakarta.persistence.*;

/**
 * Informations de présentation liées à un compte. La référence inverse vers le titulaire est exclue de
 * la réponse JSON.
 */
@Entity
@Table(name = "profiles")
public class Profile {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column
    private String photo;

    @Column
    private String bio;

    @Column
    private String location;

	@Column
    private String website;

    @Column
    private String socialLinks;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    /** Seul côté propriétaire du lien : un profil unique par compte, porté par profiles.user_id. */
    @OneToOne(optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    @JsonBackReference
    private User user;

    /** @return identifiant technique attribué lors de la persistance */
    public Long getId() {
		return id;
	}

    /** @param id identifiant technique attribué lors de la persistance */
	public void setId(Long id) {
		this.id = id;
	}

    /** @return référence de la photo de profil */
	public String getPhoto() {
		return photo;
	}

    /** @param photo référence de la photo de profil */
	public void setPhoto(String photo) {
		this.photo = photo;
	}

    /** @return texte de présentation du profil */
	public String getBio() {
		return bio;
	}

    /** @param bio texte de présentation du profil */
	public void setBio(String bio) {
		this.bio = bio;
	}

    /** @return localité déclarée sur le profil */
	public String getLocation() {
		return location;
	}

    /** @param location localité déclarée sur le profil */
	public void setLocation(String location) {
		this.location = location;
	}

    /** @return adresse du site déclarée sur le profil */
	public String getWebsite() {
		return website;
	}

    /** @param website adresse du site déclarée sur le profil */
	public void setWebsite(String website) {
		this.website = website;
	}

    /** @return liens sociaux conservés sous forme de texte */
	public String getSocialLinks() {
		return socialLinks;
	}

    /** @param socialLinks liens sociaux conservés sous forme de texte */
	public void setSocialLinks(String socialLinks) {
		this.socialLinks = socialLinks;
	}

    /** @return date de création enregistrée par le serveur */
	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

    /** @return compte propriétaire du profil, exclu de la sérialisation inverse */
	public User getUser() {
		return user;
	}

    /** @param user compte propriétaire du profil, exclu de la sérialisation inverse */
	public void setUser(User user) {
		this.user = user;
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

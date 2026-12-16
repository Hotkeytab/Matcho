package com.example.Matcho.User.model;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonManagedReference;

import jakarta.persistence.*;

/** Rôle associé aux comptes. Son nom sert à construire l’autorité Spring Security préfixée par ROLE_. */
@Entity
@Table(name = "roles")
@JsonIgnoreProperties("users")
public class Role {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column
    private String description;

    @OneToMany(mappedBy = "role", cascade = CascadeType.ALL)

    private Set<User> users = new HashSet<>();

    @ManyToMany
    @JoinTable(
        name = "role_privileges",
        joinColumns = @JoinColumn(name = "role_id"),
        inverseJoinColumns = @JoinColumn(name = "privilege_id")
    )
    private Set<Privilege> privileges = new HashSet<>();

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

    /** @return nom unique dans le référentiel */
	public String getName() {
		return name;
	}

    /** @param name nom unique dans le référentiel */
	public void setName(String name) {
		this.name = name;
	}

    /** @return description lisible associée au nom technique */
	public String getDescription() {
		return description;
	}

    /** @param description description lisible associée au nom technique */
	public void setDescription(String description) {
		this.description = description;
	}

    /** @return comptes auxquels ce rôle est affecté */
	public Set<User> getUsers() {
		return users;
	}

    /** @param users comptes auxquels ce rôle est affecté */
	public void setUsers(Set<User> users) {
		this.users = users;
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
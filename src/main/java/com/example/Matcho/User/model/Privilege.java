package com.example.Matcho.User.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * Privilège associé aux rôles et aux comptes. Le service d’authentification actuel construit ses
 * autorités à partir du rôle.
 */
@Entity
@Table(name = "privileges")
public class Privilege {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column
    private String description;

    @ManyToMany(mappedBy = "privileges")
    private Set<Role> roles;

    @ManyToMany(mappedBy = "privileges")
    private Set<User> users;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

}

package com.example.Matcho.User.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Matcho.User.model.Role;

/** Recherche des rôles persistés, notamment le rôle USER attribué lors de l’inscription. */
@Repository
public interface RoleRepository extends JpaRepository<Role, Long> {
    /**
     * Retourne le rôle portant ce nom ou null si le rôle n’a pas été initialisé.
     *
     * @param name nom unique recherché
     * @return entité recherchée ou null
     */
    Role findByName(String name);

}
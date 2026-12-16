package com.example.Matcho.User.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.Matcho.User.model.Privilege;

/** Recherche des privilèges par leur nom unique. */
@Repository
public interface PrivilegeRepository extends JpaRepository<Privilege, Long> {
    /**
     * Retourne le privilège de ce nom ou null si aucun privilège ne correspond.
     *
     * @param name nom unique recherché
     * @return entité recherchée ou null
     */
    Privilege findByName(String name);
}
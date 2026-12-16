package com.example.Matcho.wallet;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Accès au journal des mouvements par référence unique. */
interface Movements extends JpaRepository<Movement, String> {
    /**
     * Retourne les 50 écritures les plus récentes du compte demandé.
     *
     * @param account identifiant du compte
     * @return écritures du compte par date décroissante
     */
    List<Movement> findTop50ByAccountIdOrderByCreatedAtDesc(long account);
}

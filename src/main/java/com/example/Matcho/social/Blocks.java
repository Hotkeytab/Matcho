package com.example.Matcho.social;

import java.util.*;
import org.springframework.data.jpa.repository.*;

/** Le déblocage supprime uniquement la décision du titulaire. */
public interface Blocks extends JpaRepository<MemberBlock, String> {
    /**
     * Liste les blocages émis par ce membre.
     *
     * @param id identifiant du compte
     * @return identifiants bloqués par le titulaire
     */
    @Query("select b.targetId from MemberBlock b where b.ownerId=?1")
    List<Long> mine(long id);

    interface BlockedProfile {
        long getId();
        String getUsername();
    }

    /** Aucun accès aux photos privées, à la présence ni aux coordonnées après blocage. */
    @Query("select b.targetId as id, u.username as username from MemberBlock b "
            + "left join User u on u.id=b.targetId where b.ownerId=?1 order by u.username, b.targetId")
    List<BlockedProfile> profiles(long owner);

    /**
     * Réunit les blocages émis et reçus.
     *
     * @param id identifiant du compte
     * @return ensemble des exclusions réciproques
     */
    @Query("select case when b.ownerId=?1 then b.targetId else b.ownerId end from MemberBlock b where b.ownerId=?1 or b.targetId=?1")
    Set<Long> excluded(long id);
}

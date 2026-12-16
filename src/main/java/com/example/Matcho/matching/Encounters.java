package com.example.Matcho.matching;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.domain.Pageable;
import java.util.List;

/** Historique personnel, sans les données de signalisation ou de chat. */
interface Encounters extends JpaRepository<Encounter,String> {
    @Query("""
        select e from Encounter e where e.memberId=:member and (:favorites=false or e.favorite=true)
          and (:likes=false or e.liked=true) order by e.startedAt desc, e.entryId desc
        """)
    List<Encounter> history(long member, boolean favorites, boolean likes, Pageable page);

    /** Vrai si les deux membres se sont déjà rencontrés. */
    boolean existsByMemberIdAndPeerId(long memberId, long peerId);

    /** Vrai si member a déjà aimé peer après une de leurs rencontres. */
    boolean existsByMemberIdAndPeerIdAndLikedTrue(long memberId, long peerId);
}

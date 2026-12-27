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

    @Query("""
        select e.room from Encounter e, Encounter other
        where e.memberId=:member and e.room in :rooms and e.liked=true
          and other.room=e.room and other.memberId=e.peerId and other.liked=true
        """)
    java.util.Set<String> matchedRooms(long member, List<String> rooms);

    // Les deux clics simultanés doivent voir le même ordre de verrouillage.
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Encounter e where e.entryId in :keys order by e.entryId")
    List<Encounter> lockPair(List<String> keys);
}

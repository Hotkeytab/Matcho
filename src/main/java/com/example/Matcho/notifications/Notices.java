package com.example.Matcho.notifications;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.*;
import org.springframework.transaction.annotation.Transactional;

interface Notices extends JpaRepository<Notice,Long> {
    List<Notice> findTop50ByRecipientAndIdLessThanOrderByIdDesc(long recipient,long before);
    long countByRecipientAndReadAtIsNull(long recipient);

    @Modifying
    @Query("""
        delete from Notice n where n.recipient = :me and n.kind in ('MESSAGE','REACTION')
        and exists (select m.id from DirectMessage m where m.id between :first and :through and
          ((n.kind='MESSAGE' and m.sender=:peer and m.recipient=:me and n.resourceId=cast(m.id as string))
          or (n.kind='REACTION' and m.sender=:me and m.recipient=:peer and
              n.resourceId like concat(cast(m.recipient as string), ':', cast(m.id as string), ':%'))))
        """)
    int removeHidden(long me, long peer, long first, long through);

    @Modifying
    @Transactional
    @Query("update Notice n set n.readAt=?3 where n.recipient=?1 and n.id<=?2 and n.readAt is null")
    int read(long recipient,long through,Instant when);
}

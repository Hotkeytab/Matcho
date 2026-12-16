package com.example.Matcho.notifications;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.*;
import org.springframework.transaction.annotation.Transactional;

interface Notices extends JpaRepository<Notice,Long> {
    List<Notice> findTop50ByRecipientAndIdLessThanOrderByIdDesc(long recipient,long before);
    long countByRecipientAndReadAtIsNull(long recipient);

    @Modifying
    @Transactional
    @Query("update Notice n set n.readAt=?3 where n.recipient=?1 and n.id<=?2 and n.readAt is null")
    int read(long recipient,long through,Instant when);
}

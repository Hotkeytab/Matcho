package com.example.Matcho.safety;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Indices faibles récents d'un membre. */
interface WeakSignals extends JpaRepository<WeakSignal, Long> {
    @Query("select w from WeakSignal w where w.subject = ?1 and w.createdAt > ?2")
    List<WeakSignal> recent(long subject, Instant after);

    @Modifying
    @Query("delete from WeakSignal w where w.subject = ?1")
    int consume(long subject);

    @Modifying
    @Query("delete from WeakSignal w where w.createdAt < ?1")
    int purge(Instant before);
}

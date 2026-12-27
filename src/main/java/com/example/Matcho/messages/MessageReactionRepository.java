package com.example.Matcho.messages;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Réactions lues par lot pour une page d'historique (une requête pour 50 messages). */
public interface MessageReactionRepository extends JpaRepository<MessageReaction, Long> {
    List<MessageReaction> findByMessageIdIn(Collection<Long> messageIds);

    Optional<MessageReaction> findByMessageIdAndMember(long messageId, long member);

    @Modifying
    @Query("delete from MessageReaction r where r.messageId = ?1 and r.member = ?2")
    int remove(long messageId, long member);

    @Modifying
    @Query("delete from MessageReaction r where r.messageId = ?1")
    int removeAllForMessage(long messageId);
}

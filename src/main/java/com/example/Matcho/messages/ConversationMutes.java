package com.example.Matcho.messages;

import java.util.List;
import org.springframework.data.jpa.repository.*;

public interface ConversationMutes extends JpaRepository<ConversationMute, Long> {
    boolean existsByOwnerIdAndPeer(long ownerId, long peer);
    void deleteByOwnerIdAndPeer(long ownerId, long peer);

    @Query("select m.peer from ConversationMute m where m.ownerId=?1 and m.peer in ?2")
    List<Long> mutedPeers(long owner, List<Long> peers);
}

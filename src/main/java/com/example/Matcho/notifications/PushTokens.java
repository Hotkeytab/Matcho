package com.example.Matcho.notifications;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface PushTokens extends JpaRepository<PushToken, String> {
    @Query("select t.token from PushToken t where t.memberId=?1 order by t.updatedAt desc")
    List<String> forMember(long memberId);

    @Transactional
    @Modifying
    @Query("delete from PushToken t where t.token=?1 and t.memberId=?2")
    int deleteOwned(String token, long memberId);
}

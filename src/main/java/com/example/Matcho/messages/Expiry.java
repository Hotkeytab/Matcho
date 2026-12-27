package com.example.Matcho.messages;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** La restriction Hibernate masque immédiatement les messages. JDBC purge aussi les lignes masquées. */
@Service
public class Expiry {
    private final JdbcTemplate db;
    public Expiry(JdbcTemplate db) { this.db=db; }

    @Scheduled(fixedDelay=5000)
    @Transactional
    public void purge() {
        var rows=db.queryForList("""
            select id,kind,body from direct_messages where expires_at<=current_timestamp
            order by expires_at limit 500 for update
            """);
        if (rows.isEmpty()) return;
        var ids=new java.util.ArrayList<Long>();
        var paths=new java.util.ArrayList<String>();
        for (var row:rows) {
            long id=((Number)row.get("id")).longValue();
            String body=(String)row.get("body");
            if (java.util.Set.of("VOICE","PHOTO","GIF","ONCE").contains(row.get("kind")) && body.startsWith("/api/media/"))
                paths.add(body.substring("/api/media/".length()));
            ids.add(id);
        }
        var batch=new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(db);
        if (!paths.isEmpty()) batch.update("delete from private_media where asset_key in (:paths) and recipient_id is not null",
            java.util.Map.of("paths",paths));
        var params=java.util.Map.of("ids",ids);
        batch.update("delete from message_reactions where message_id in (:ids)",params);
        batch.update("delete from member_notices where kind='MESSAGE' and resource_id in (:keys)",
            java.util.Map.of("keys",ids.stream().map(String::valueOf).toList()));
        batch.update("""
            delete from member_notices where kind='REACTION' and exists (
                select m.id from direct_messages m where m.id in (:ids)
                and m.sender=member_notices.recipient
                and member_notices.resource_id like concat(m.recipient, ':', m.id, ':%'))
            """,params);
        batch.update("delete from direct_messages where id in (:ids)",params);
    }
}

package com.example.Matcho.messages;

import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import redis.clients.jedis.Jedis;

/** Cache positif du catalogue public de langues. Aucun texte ni identifiant de compte. */
@Component
@ConditionalOnProperty(name="matcho.language-cache.enabled",havingValue="true")
class LanguageCache {
    private volatile long retryAt;
    private final int port;
    LanguageCache() { this(16389); }
    LanguageCache(int port) { this.port=port; }
    boolean contains(String code) { return access(code,false); }
    void remember(String code) { access(code,true); }

    private boolean access(String code, boolean write) {
        if (code==null || !code.matches("[a-z]{2,3}") || System.currentTimeMillis()<retryAt) return false;
        String key="matcho:languages:v1:"+code;
        try (var db=new Jedis("127.0.0.1",port,150)) {
            if (write) db.setex(key,300,"1");
            else return "1".equals(db.get(key));
        } catch (redis.clients.jedis.exceptions.JedisException unavailable) {
            retryAt=System.currentTimeMillis()+TimeUnit.SECONDS.toMillis(30);
        }
        return false;
    }
}

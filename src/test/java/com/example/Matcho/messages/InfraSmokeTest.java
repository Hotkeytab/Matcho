package com.example.Matcho.messages;

import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named="MATCHO_INFRA_CHECK",matches="yes")
@org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability
@ActiveProfiles("localinfra")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.DEFINED_PORT,
    properties={"spring.datasource.url=jdbc:h2:mem:infra;MODE=MySQL","spring.jpa.hibernate.ddl-auto=create-drop",
        "matcho.mail.from=test@example.org"})
class InfraSmokeTest {
    @Autowired LanguageCache cache;
    @Autowired RabbitTemplate rabbit;
    @SpyBean InboxEvents inbox;

    private HttpResponse<String> get(int port,String path) throws Exception {
        return HttpClient.newBuilder().proxy(ProxySelector.of(null)).build().send(
            HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path)).timeout(Duration.ofSeconds(4)).build(),
            HttpResponse.BodyHandlers.ofString());
    }

    @Test void localServices() throws Exception {
        assertEquals(401,get(18081,"/api/cards").statusCode());
        assertEquals(404,get(18081,"/actuator/prometheus").statusCode());
        assertNotEquals(200,get(18082,"/actuator/prometheus").statusCode());
        var metrics=get(19191,"/actuator/prometheus");
        assertEquals(200,metrics.statusCode());
        assertTrue(metrics.body().contains("jvm_memory_used_bytes"));
        cache.remember("fr");
        assertTrue(cache.contains("fr"));
        inbox.alert(-1,"message");
        rabbit.send(InboxRelay.EXCHANGE,"",new Message((UUID.randomUUID()+":999999999:history").getBytes()));
        verify(inbox,timeout(5000)).deliver(999999999L,"history");
        assertEquals(200,get(13000,"/api/health").statusCode());
        for (int i=0;i<15;i++) {
            if (get(19090,"/api/v1/query?query=up%7Bjob%3D%22matcho%22%7D").body().contains(",\"1\"]")) return;
            Thread.sleep(1000);
        }
        fail("Prometheus ne collecte pas les métriques");
    }
}

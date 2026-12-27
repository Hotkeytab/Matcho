package com.example.Matcho.messages;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import java.net.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class InfraFallbackTest {
    @Test void cacheUnavailableIsMiss() throws Exception {
        int port;
        try (var socket=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))) {
            port=socket.getLocalPort();
        }
        var cache=new LanguageCache(port);
        assertFalse(cache.contains("fr"));
        cache.remember("fr");
        assertFalse(cache.contains("fr"));
    }

    @Test void brokerFailureDoesNotBlockOrLoop() throws Exception {
        var rabbit=mock(RabbitTemplate.class);
        var metrics=new SimpleMeterRegistry();
        var inbox=mock(InboxEvents.class);
        var relay=new InboxRelay(rabbit,inbox,metrics);
        try {
            doThrow(new org.springframework.amqp.AmqpConnectException(new ConnectException()))
                .when(rabbit).send(eq(InboxRelay.EXCHANGE),eq(""),any(Message.class));
            relay.publish(1,"message");
            var dropped=metrics.counter("matcho.relay.dropped");
            long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
            while(dropped.count()==0 && System.nanoTime()<end) Thread.sleep(10);
            assertEquals(1,dropped.count());
            relay.publish(1,"message");
            assertEquals(2,dropped.count());
            verify(rabbit,times(1)).send(eq(InboxRelay.EXCHANGE),eq(""),any(Message.class));
            verifyNoInteractions(inbox);
        } finally { relay.close(); }
    }
}

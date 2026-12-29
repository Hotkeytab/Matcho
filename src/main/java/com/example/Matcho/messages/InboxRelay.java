package com.example.Matcho.messages;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import io.micrometer.core.instrument.MeterRegistry;

@Configuration(proxyBeanMethods=false)
@ConditionalOnProperty(name="matcho.relay.enabled",havingValue="true")
class RelayBindings {
    @Bean FanoutExchange inboxExchange() { return new FanoutExchange(InboxRelay.EXCHANGE); }
    @Bean org.springframework.amqp.core.Queue inboxSignals() { return new org.springframework.amqp.core.Queue("matcho."+UUID.randomUUID(),false,true,true,Map.of("x-message-ttl",15000,"x-max-length",2048)); }
    @Bean Binding inboxBinding(org.springframework.amqp.core.Queue inboxSignals,FanoutExchange inboxExchange) {
        return BindingBuilder.bind(inboxSignals).to(inboxExchange);
    }
}

/** Signaux éphémères. La base et le rafraîchissement SSE à la reconnexion restent la référence. */
@org.springframework.stereotype.Component
@ConditionalOnProperty(name="matcho.relay.enabled",havingValue="true")
class InboxRelay {
    static final String EXCHANGE="matcho.refresh.v1";
    private static final Set<String> TYPES=Set.of("message","history","capture","reaction","call","friend","match","translation","typing","pet-hug","pet-rose","pet-tease","pet-miss","pet-coffee","pet-tickle");
    private final String origin=UUID.randomUUID().toString();
    private final RabbitTemplate rabbit;
    private final InboxEvents inbox;
    private final MeterRegistry metrics;
    private volatile long retryAt;
    private final ThreadPoolExecutor sender=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(512),r -> { var t=new Thread(r,"matcho-signals"); t.setDaemon(true); return t; });

    InboxRelay(RabbitTemplate rabbit,InboxEvents inbox,MeterRegistry metrics) {
        this.rabbit=rabbit;
        this.inbox=inbox;
        this.metrics=metrics;
    }

    void publish(long recipient,String type) { publish(recipient,type,"refresh"); }

    /** Types relayés : la liste fixe et les invitations de jeu du duo (pet-play-<jeu>-<graine>). */
    private static boolean allowed(String type) {
        return TYPES.contains(type) || (type.startsWith("pet-") && com.example.Matcho.astral.PetGestures.isGame(type.substring(4)));
    }

    void publish(long recipient,String type,String data) {
        if (!allowed(type) || !("refresh".equals(data) || data.matches("[0-9]{1,19}"))) return;
        long created=System.currentTimeMillis();
        if (created<retryAt) { dropped(); return; }
        try {
            sender.execute(() -> {
                if (created<retryAt || System.currentTimeMillis()-created>15000) { dropped(); return; }
                try {
                    byte[] body=(origin+":"+recipient+":"+type+("refresh".equals(data) ? "" : ":"+data))
                        .getBytes(StandardCharsets.US_ASCII);
                    rabbit.send(EXCHANGE,"",MessageBuilder.withBody(body)
                        .setDeliveryMode(MessageDeliveryMode.NON_PERSISTENT).build());
                    metrics.counter("matcho.relay.sent").increment();
                } catch (RuntimeException unavailable) {
                    retryAt=System.currentTimeMillis()+5000;
                    dropped();
                }
            });
        } catch (RejectedExecutionException full) { dropped(); }
    }

    private void dropped() { metrics.counter("matcho.relay.dropped").increment(); }

    @RabbitListener(queues="#{inboxSignals.name}")
    void receive(Message message) {
        if (message.getBody().length>100) return;
        String[] parts=new String(message.getBody(),StandardCharsets.US_ASCII).split(":",-1);
        if (parts.length<3 || parts.length>4 || origin.equals(parts[0]) || !allowed(parts[2])) return;
        if (parts.length==4 && !parts[3].matches("[0-9]{1,19}")) return;
        try {
            long recipient=Long.parseLong(parts[1]);
            if (recipient>0) inbox.deliver(recipient,parts[2],parts.length==4 ? parts[3] : "refresh");
        } catch (NumberFormatException ignored) { }
    }

    @jakarta.annotation.PreDestroy void close() { sender.shutdownNow(); }
}

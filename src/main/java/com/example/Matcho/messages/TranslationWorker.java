package com.example.Matcho.messages;

import com.example.Matcho.social.PreferenceStore;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.util.concurrent.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

/** Traitement hors du chemin d’envoi. La file contient seulement les identifiants des messages. */
@Service
class TranslationWorker {
    record Request(long messageId) {}
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(TranslationWorker.class);
    private final ThreadPoolExecutor jobs=new ThreadPoolExecutor(1,2,30,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(128),r -> new Thread(r,"matcho-translation"));
    private final MessageRepository messages;
    private final PreferenceStore settings;
    private final LocalTranslator translator;
    private final InboxEvents inbox;

    TranslationWorker(MessageRepository messages,PreferenceStore settings,LocalTranslator translator,InboxEvents inbox) {
        this.messages=messages;
        this.settings=settings;
        this.translator=translator;
        this.inbox=inbox;
    }

    @TransactionalEventListener
    void schedule(Request request) {
        try {
            jobs.execute(() -> translate(request.messageId()));
        } catch (RejectedExecutionException full) {
            log.warn("Translation queue full");
        }
    }

    /** Revérifie les deux autorisations avant de communiquer exclusivement avec le service local. */
    private void translate(long id) {
        try {
            var message=messages.findById(id).orElse(null);
            if (message==null || message.withdrawn() || !"TEXT".equals(message.getKind())) return;
            long from=message.getSender(), to=message.getRecipient();
            var target=settings.settings(to);
            if (!target.translation() || !settings.settings(from).translation() || messages.permitted(from,to)==0) return;
            var translated=translator.translate(message.getBody(),target.language());
            if (translated!=null && target.equals(settings.settings(to)) && settings.settings(from).translation()
                    && messages.translated(id,target.language(),translated,message.getEditedAt())==1) inbox.alert(to,"translation");
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException failure) {
            log.warn("Local translation unavailable, original retained");
        }
    }

    @PreDestroy
    void stop() { jobs.shutdownNow(); }
}

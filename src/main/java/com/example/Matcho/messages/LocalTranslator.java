package com.example.Matcho.messages;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;
import org.springframework.stereotype.Component;

/** LibreTranslate local uniquement, sans proxy, sans redirection et sans identifiant de membre. */
@Component
public class LocalTranslator {
    private static final URI ENDPOINT=URI.create("http://127.0.0.1:5000/translate");
    private final ObjectMapper json;
    private final HttpClient client;
    private final boolean enabled;
    @org.springframework.beans.factory.annotation.Autowired(required=false)
    private LanguageCache cache;

    @org.springframework.beans.factory.annotation.Autowired
    LocalTranslator(ObjectMapper json, @org.springframework.beans.factory.annotation.Value("${matcho.translation.enabled:false}") boolean enabled) {
        this(json,enabled,HttpClient.newBuilder()
            .proxy(ProxySelector.of(null)).followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(2)).build());
    }

    LocalTranslator(ObjectMapper json, boolean enabled, HttpClient client) {
        this.json=json;
        this.enabled=enabled;
        this.client=client;
    }

    private boolean supports(String language) throws IOException,InterruptedException {
        if (cache!=null && cache.contains(language)) return true;
        var query=HttpRequest.newBuilder(ENDPOINT.resolve("/languages")).timeout(Duration.ofSeconds(2)).GET().build();
        var result=client.send(query,HttpResponse.BodyHandlers.ofString());
        if (result.statusCode()!=200) return false;
        var languages=json.readTree(result.body());
        if (languages==null || !languages.isArray()) return false;
        for (var entry:languages) {
            if (language.equals(entry.path("code").asText()) && entry.path("targets").isArray()) {
                if (cache!=null) cache.remember(language);
                return true;
            }
        }
        return false;
    }

    /**
     * Prépare la requête locale avec le texte autorisé et la langue cible.
     *
     * @param text texte autorisé pour le service local
     * @param language code de la langue cible
     * @return requête HTTP vers le service local
     * @throws IOException si le traitement local échoue
     */
    HttpRequest request(String text,String language) throws IOException {
        var payload=Map.of("q",text,"source","auto","target",language,"format","text");
        return HttpRequest.newBuilder(ENDPOINT).timeout(Duration.ofSeconds(8))
                .header("Content-Type","application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(payload))).build();
    }

    /**
     * Retourne la traduction ou null si le serveur local refuse ou ne reconnaît pas le texte.
     *
     * @param text texte autorisé pour le service local
     * @param language code de la langue cible
     * @return texte traduit ou null si le service est indisponible
     * @throws IOException si le traitement local échoue
     * @throws InterruptedException si le traitement est interrompu
     */
    public String translate(String text,String language) throws IOException,InterruptedException {
        if (!enabled || !supports(language)) return null;
        var response=client.send(request(text,language),HttpResponse.BodyHandlers.ofString());
        if (response.statusCode()!=200) return null;
        String result=json.readTree(response.body()).path("translatedText").asText("");
        return result.isBlank() || result.length()>8000 ? null : result;
    }
}

package com.example.Matcho;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

/**
 * Vérifie sur un vrai serveur HTTP que les statuts d’erreur arrivent intacts au client. MockMvc ne
 * reproduit pas le renvoi interne vers /error, qui transformait toute erreur en 401.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ErrorStatusTest {
    @Autowired TestRestTemplate http;

    private int post(String path, String json) {
        var headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return http.postForEntity(path, new HttpEntity<>(json, headers), String.class).getStatusCode().value();
    }

    @Test void badRequestIsNotRewrittenAsUnauthorized() {
        assertEquals(400, post("/api/authenticate", "{}"));
    }

    @Test void missingTokenStillGivesUnauthorized() {
        assertEquals(401, http.getForEntity("/api/auth/sessions", String.class).getStatusCode().value());
    }
}

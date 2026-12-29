package com.example.Matcho.Auth;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Refus 403 avec l'en-tête {@code X-Matcho-Restriction}, lu par l'application pour afficher la bonne raison. */
public class Restricted extends ResponseStatusException {
    private final String restriction;

    public Restricted(String restriction) {
        super(HttpStatus.FORBIDDEN);
        this.restriction = restriction;
    }

    @Override
    public HttpHeaders getHeaders() {
        var headers = new HttpHeaders();
        headers.set("X-Matcho-Restriction", restriction);
        return headers;
    }
}

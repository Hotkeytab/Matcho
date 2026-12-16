package com.example.Matcho.Utils.Dto;

/**
 * Identifiants de connexion. Le champ code sert à la seconde étape administrateur. Ne pas journaliser ce
 * corps.
 */
public class AuthenticationRequest {

    private String username;
    private String password;
    private String code;
    /** @return code de seconde étape administrateur, absent à la première demande */
    public String getCode() { return code; }
    /** @param code code de seconde étape administrateur, absent à la première demande */
    public void setCode(String code) { this.code = code; }

    /** Constructeur sans argument utilisé pour la désérialisation. */
    public AuthenticationRequest() {
    }

    /**
     * Initialise la demande de connexion.
     * @param username pseudonyme de connexion
     * @param password mot de passe confidentiel
     */
    public AuthenticationRequest(String username, String password) {
        this.username = username;
        this.password = password;
    }

    /** @return pseudonyme servant à la connexion */
    public String getUsername() {
        return username;
    }

    /** @param username pseudonyme servant à la connexion */
    public void setUsername(String username) {
        this.username = username;
    }

    /** @return mot de passe confidentiel fourni pour l’authentification */
    public String getPassword() {
        return password;
    }

    /** @param password mot de passe confidentiel fourni pour l’authentification */
    public void setPassword(String password) {
        this.password = password;
    }
}
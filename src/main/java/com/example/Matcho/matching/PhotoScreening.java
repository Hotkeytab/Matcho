package com.example.Matcho.matching;

/** Contrôle automatique d'une photo de galerie avant qu'elle soit montrée aux autres membres. */
public interface PhotoScreening {
    enum Verdict {
        /** Aucun contenu sexuel détecté au-dessus du seuil. */
        CLEAR,
        /** Contenu sexuel probable : la photo est refusée. */
        SENSITIVE,
        /** Analyse impossible (modèle absent, image illisible) : la photo reste en vérification. */
        UNAVAILABLE
    }

    Verdict check(byte[] jpeg);
}

package com.example.Matcho.safety;

/** Événements publiés par la messagerie, le profil et les rencontres, analysés après validation. */
public final class SafetyEvents {
    private SafetyEvents() {}

    /**
     * Texte écrit par un membre.
     *
     * @param author auteur du texte
     * @param peer destinataire, ou null pour une bio
     * @param text texte déjà nettoyé par la politique de messagerie
     * @param source origine du texte
     * @param messageId message privé enregistré, ou null hors messagerie
     */
    public record TextAuthored(long author, Long peer, String text, SafetyTicket.Source source, Long messageId) {}

    /**
     * Signalement d'un membre par un autre.
     *
     * @param reporter auteur du signalement
     * @param subject membre signalé
     * @param reason motif choisi
     */
    public record Reported(long reporter, long subject, String reason) {}

    /** Compte suspendu automatiquement : la rencontre en cours doit être quittée. */
    public record Suspended(long account) {}

    /** Vrai pour le motif « Personne mineure » de l'application, quelle que soit la langue du motif. */
    public static boolean minorReason(String reason) {
        if (reason == null) return false;
        String r = MinorSignals.fold(reason);
        return r.startsWith("personne mineure") || r.startsWith("minor") || r.startsWith("underage")
                || r.contains("قاصر") || r.startsWith("mineur");
    }
}

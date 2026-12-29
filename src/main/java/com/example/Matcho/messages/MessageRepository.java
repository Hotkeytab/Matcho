package com.example.Matcho.messages;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;

/** Requêtes limitées aux conversations auxquelles participe le compte fourni par le serveur. */
public interface MessageRepository extends JpaRepository<DirectMessage, Long> {
    /**
     * Résumé d’une paire avec l’identifiant du dernier message et le nombre de messages entrants non
     * lus.
     */
    interface Conversation {
        /** @return identifiant de l’autre compte */
        long getPeer();
        /** @return identifiant du message le plus récent */
        long getLastId();
        /** @return nombre de messages entrants non lus */
        long getUnread();
    }

    /**
     * Groupe les messages par interlocuteur, compte les entrées non lues et trie les conversations par
     * dernier identifiant décroissant.
     *
     * @param me identifiant du titulaire authentifié
     * @param page pagination appliquée aux résultats
     * @return résumés des conversations par activité décroissante
     */
    @Query("""
        select case when m.sender = :me then m.recipient else m.sender end as peer,
               max(m.id) as lastId,
               sum(case when m.recipient = :me and m.readAt is null and m.withdrawnAt is null then 1 else 0 end) as unread
        from DirectMessage m where (m.withdrawnAt is null or m.kind='WITHDRAWN') and
          ((m.sender = :me and m.senderHiddenAt is null) or (m.recipient = :me and m.recipientHiddenAt is null))
        group by peer
        order by max(m.id) desc
        """)
    List<Conversation> conversations(long me, Pageable page);

    /**
     * Lit les deux sens de la conversation avant le curseur exclusif, des messages les plus récents aux
     * plus anciens.
     * @param me identifiant du titulaire
     * @param peer identifiant de l’autre compte
     * @param before curseur exclusif
     * @param page pagination demandée
     * @return tranche de conversation privée
     */
    @Query("""
        select m from DirectMessage m where m.id < :before and
          (m.withdrawnAt is null or m.kind='WITHDRAWN') and ((m.sender = :me and m.recipient = :peer and m.senderHiddenAt is null)
           or (m.sender = :peer and m.recipient = :me and m.recipientHiddenAt is null))
        order by m.id desc
        """)
    List<DirectMessage> history(long me, long peer, long before, Pageable page);

    /**
     * Derniers messages de la paire, masqués ou non, pour l'extrait d'un ticket de sécurité.
     * @param a premier compte
     * @param b second compte
     * @param page taille de l'extrait
     * @return messages les plus récents en premier
     */
    @Query("""
        select m from DirectMessage m where (m.sender = :a and m.recipient = :b) or (m.sender = :b and m.recipient = :a)
        order by m.id desc
        """)
    List<DirectMessage> between(long a, long b, Pageable page);

    /**
     * Marque uniquement les messages entrants non lus jusqu’à la borne incluse. Retourne le nombre de
     * lignes modifiées.
     *
     * @param me identifiant du titulaire authentifié
     * @param peer identifiant de l’autre compte
     * @param through dernier identifiant de message inclus dans la lecture
     * @param now instant de référence
     * @return nombre de messages qui viennent de passer à l’état lu
     */
    @Modifying
    @Query("""
        update DirectMessage m set m.readAt = :now where m.recipient = :me and m.sender = :peer
        and m.id <= :through and m.readAt is null and m.withdrawnAt is null and m.recipientHiddenAt is null
        """)
    int read(long me, long peer, long through, Instant now);

    /**
     * Compte les contacts actifs réciproques entre les deux comptes en excluant les blocages dans
     * les deux sens.
     * @param me identifiant du titulaire
     * @param peer identifiant du destinataire
     * @return nombre de relations mutuelles autorisées
     */
    @Query("""
        select count(u) from User u join u.friends f
        where u.id = :peer and f.id = :me and lower(u.status) = 'active'
        and u member of f.friends and not exists
        (select b.pairKey from MemberBlock b where (b.ownerId = :me and b.targetId = :peer)
        or (b.ownerId = :peer and b.targetId = :me))
        """)
    long permitted(long me, long peer);

    /**
     * Recherche une remise de cadeau par clé idempotente.
     *
     * @param reference référence idempotente du cadeau
     * @return message existant si la référence a déjà été utilisée
     */
    java.util.Optional<DirectMessage> findByGiftReference(String reference);

    /**
     * Écriture ciblée pour préserver une confirmation de lecture concurrente.
     *
     * @param id identifiant du message
     * @param language code de la langue cible
     * @param translated traduction du texte d’origine
     * @return nombre de messages mis à jour
     */
    @org.springframework.transaction.annotation.Transactional(propagation=org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    @Modifying
    @Query("update DirectMessage m set m.translatedBody=?3, m.targetLanguage=?2 where m.id=?1 "
            + "and m.withdrawnAt is null and ((?4 is null and m.editedAt is null) or m.editedAt=?4)")
    int translated(long id,String language,String translated,Instant expectedEdit);

    /** Photos à vue unique dont le contenu doit être effacé : ouvertes depuis la reprise, ou jamais ouvertes et expirées. */
    @Query("""
        select m from DirectMessage m where m.kind='ONCE' and m.body like '/api/media/%'
          and ((m.openedAt is not null and m.openedAt < :opened) or (m.openedAt is null and m.sentAt < :sent))
        """)
    List<DirectMessage> spentOnce(Instant opened, Instant sent);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from DirectMessage m where m.id=:id and ((m.sender=:me and m.recipient=:peer) "
            + "or (m.recipient=:me and m.sender=:peer))")
    java.util.Optional<DirectMessage> lockPair(long me, long peer, long id);

    @Query("""
        select m from DirectMessage m where m.id in :ids and (m.withdrawnAt is null or m.kind='WITHDRAWN') and
          ((m.sender=:me and m.recipient=:peer and m.senderHiddenAt is null)
          or (m.sender=:peer and m.recipient=:me and m.recipientHiddenAt is null))
        """)
    List<DirectMessage> visible(long me, long peer, List<Long> ids);

    @Query("""
        select count(m) from DirectMessage m where m.kind in ('PHOTO','GIF','VOICE')
          and m.body=:path and m.withdrawnAt is null and
          ((m.sender=:me and m.recipient=:peer and m.senderHiddenAt is null)
          or (m.sender=:peer and m.recipient=:me and m.recipientHiddenAt is null))
        """)
    long visibleMedia(long me, long peer, String path);

    @Modifying
    @Query("update DirectMessage m set m.senderHiddenAt=:now where m.sender=:me and m.recipient=:peer "
            + "and m.id<=:through and m.senderHiddenAt is null")
    int clearSent(long me, long peer, long through, Instant now);

    @Modifying
    @Query("update DirectMessage m set m.recipientHiddenAt=:now where m.sender=:peer and m.recipient=:me "
            + "and m.id<=:through and m.recipientHiddenAt is null")
    int clearReceived(long me, long peer, long through, Instant now);
}

package com.example.Matcho.wallet;

import com.example.Matcho.User.model.User;
import jakarta.persistence.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;
import java.util.*;

/** Met à jour les soldes et les écritures correspondantes dans une même transaction. */
@Service
public class WalletService {
    private final EntityManager db;
    private final Movements entries;
    private final com.example.Matcho.social.Blocks blocks;

    WalletService(EntityManager db, Movements entries, com.example.Matcho.social.Blocks blocks) {
        this.blocks = blocks;
        this.db = db;
        this.entries = entries;
    }

    /** Solde courant et 50 dernières écritures au maximum. */
    public record Statement(int balance, List<Movement> history) {}

    /**
     * Retourne le solde courant et au plus 50 mouvements récents du compte authentifié.
     *
     * @param id identifiant du compte concerné
     * @return solde et historique récent
     */
    @Transactional(readOnly = true)
    public Statement statement(long id) {
        var account = db.find(User.class, id);
        return new Statement(account.getCoins(), entries.findTop50ByAccountIdOrderByCreatedAtDesc(id));
    }

    /**
     * Crédite une quantité positive une seule fois par empreinte de reçu. L’appelant interne doit avoir
     * vérifié l’achat, le titulaire et la quantité avant cet appel.
     *
     * @param id identifiant du compte concerné
     * @param receiptHash empreinte unique du reçu déjà vérifié
     * @param product référence du produit vérifié
     * @param quantity nombre de jetons autorisé par le serveur
     */
    @Transactional
    public void creditVerifiedPurchase(long id, String receiptHash, String product, int quantity) {
        if (quantity <= 0 || receiptHash == null || receiptHash.isBlank() || product == null || product.isBlank())
            throw new IllegalArgumentException("Invalid purchase");
        apply(lock(id), "purchase:" + receiptHash, product, quantity);
    }

    /**
     * Transfère un montant positif entre comptes distincts. La clé de requête est propre à l’expéditeur.
     * Une répétition identique reste sans effet et un contenu différent produit un conflit.
     *
     * @param sender identifiant du compte débité
     * @param recipient identifiant du bénéficiaire
     * @param request clé UUID à réutiliser seulement pour une reprise du même transfert
     * @param amount nombre strictement positif de jetons
     */
    @Transactional
    public void gift(long sender, long recipient, UUID request, int amount) {
        transfer(sender, recipient, amount, "gift:" + sender + ":" + request);
    }

    /**
     * Utilise une référence distincte pour éviter une collision avec les transferts libres.
     *
     * @param sender identifiant du compte débité
     * @param recipient identifiant du destinataire
     * @param amount montant en jetons
     * @param request clé de requête de l’expéditeur
     * @param animation identifiant du cadeau du catalogue
     */
    @Transactional
    public void animated(long sender, long recipient, int amount, UUID request, String animation) {
        transfer(sender, recipient, amount, "animation:" + sender + ":" + request + ":" + animation);
    }

    private void transfer(long sender, long recipient, int amount, String key) {
        if (sender == recipient || amount <= 0) throw new ResponseStatusException(BAD_REQUEST);
        // Ordre stable même pour deux transferts simultanés de sens opposés.
        User first = lock(Math.min(sender, recipient));
        User second = lock(Math.max(sender, recipient));
        if (blocks.excluded(sender).contains(recipient)) throw new ResponseStatusException(FORBIDDEN);
        String product = "gift:" + recipient + ":" + amount;
        apply(sender < recipient ? first : second, key, product, -amount);
        apply(sender < recipient ? second : first, key + ":received", product, amount);
    }

    /**
     * Verrouille le compte en écriture et recharge son solde courant. Un identifiant inconnu entraîne
     * 404.
     */
    private User lock(long id) {
        User user = db.find(User.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (user == null) throw new ResponseStatusException(NOT_FOUND);
        db.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        return user;
    }

    /**
     * Applique un montant signé au compte verrouillé. Refuse une référence incompatible, un solde
     * négatif ou un dépassement de capacité avant de créer l’écriture.
     */
    private void apply(User user, String key, String product, int amount) {
        long id = user.getId();
        var existing = entries.findById(key);
        if (existing.isPresent()) {
            if (!existing.get().matches(id, product) || existing.get().getAmount() != amount)
                throw new ResponseStatusException(CONFLICT);
            return;
        }
        long balance = (long) user.getCoins() + amount;
        if (balance < 0 || balance > Integer.MAX_VALUE) throw new ResponseStatusException(CONFLICT);
        user.setCoins((int) balance);
        db.persist(new Movement(key, id, amount, product));
    }
}

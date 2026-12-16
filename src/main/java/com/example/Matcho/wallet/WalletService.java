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

    WalletService(EntityManager db, Movements entries) {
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
        if (sender == recipient || amount <= 0) throw new ResponseStatusException(BAD_REQUEST);
        // Un ordre de verrouillage commun évite que deux cadeaux réciproques attendent chacun le verrou de l’autre.
        User first = lock(Math.min(sender, recipient));
        User second = lock(Math.max(sender, recipient));
        String key = "gift:" + sender + ":" + request;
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

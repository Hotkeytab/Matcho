package com.example.Matcho.wallet;

import jakarta.persistence.*;
import java.time.Instant;

/** Écriture de portefeuille. Le montant signé représente un crédit positif ou un débit négatif. */
@Entity
public class Movement {
    @Id
    private String reference;
    private long accountId;
    private int amount;
    private Instant createdAt;
    private String product;

    /** Constructeur réservé au chargement par JPA. */
    protected Movement() {}

    Movement(String reference, long accountId, int amount, String product) {
        this.reference = reference;
        this.accountId = accountId;
        this.amount = amount;
        this.product = product;
        this.createdAt = Instant.now();
    }

    /** @return variation signée du solde en jetons */
    public int getAmount() { return amount; }
    /** @return date de création enregistrée par le serveur */
    public Instant getCreatedAt() { return createdAt; }
    /** @return référence métier de l’achat ou du cadeau */
    public String getProduct() { return product; }

    /**
     * Compare le compte et le produit pour une référence existante. Le service vérifie séparément le
     * montant signé.
     *
     * @param account identifiant du compte
     * @param item produit à comparer avec l’écriture
     * @return vrai si le compte et le produit correspondent
     */
    boolean matches(long account, String item) {
        return accountId == account && product.equals(item);
    }
}

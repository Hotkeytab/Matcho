package com.example.Matcho.wallet;

import com.example.Matcho.User.CurrentUser;
import java.security.Principal;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

/** Expose la consultation et les cadeaux du titulaire du JWT. Aucun crédit d’achat direct n’est exposé. */
@RestController
@RequestMapping("/api/wallet")
class WalletController {
    private final CurrentUser users;
    private final WalletService wallet;

    WalletController(CurrentUser users, WalletService wallet) {
        this.users = users;
        this.wallet = wallet;
    }

    /**
     * JWT en entrée. Retourne le solde et les 50 derniers mouvements du titulaire.
     *
     * @param principal identité authentifiée par Spring Security
     * @return solde et historique récent
     */
    @GetMapping
    WalletService.Statement statement(Principal principal) {
        return wallet.statement(users.id(principal));
    }

    /**
     * ID destinataire, amount positif et en-tête Idempotency-Key UUID. Transfère les jetons, retourne 200 ou 409.
     *
     * @param principal identité authentifiée par Spring Security
     * @param recipient identifiant du bénéficiaire
     * @param request clé UUID à réutiliser seulement pour une reprise du même transfert
     * @param amount nombre strictement positif de jetons
     */
    @PostMapping("/gifts/{recipient}")
    void gift(Principal principal, @PathVariable long recipient,
              @RequestHeader("Idempotency-Key") UUID request, @RequestParam int amount) {
        wallet.gift(users.id(principal), recipient, request, amount);
    }
}

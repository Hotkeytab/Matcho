package com.example.Matcho.messages;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.social.Contacts;
import com.example.Matcho.wallet.WalletService;
import java.security.Principal;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Cadeaux animés originaux. Le prix est défini par le serveur et transféré au destinataire. */
@RestController
@RequestMapping("/api")
public class GiftController {
    /** Identifiant stable de l’animation, coût en jetons et ressource protégée. */
    public record Gift(String id,int coins,String url) {}
    private final Map<String,Gift> catalog;
    private final WalletService wallet;
    private final MessageRepository messages;
    private final CurrentUser users;
    private final Outbox outbox;
    private final Contacts contacts;

    GiftController(WalletService wallet,MessageRepository messages,CurrentUser users,Outbox outbox,Contacts contacts,
                   @Value("${matcho.gift.star:10}") int star,@Value("${matcho.gift.heart:25}") int heart) {
        this.wallet=wallet;
        this.messages=messages;
        this.users=users;
        this.outbox=outbox;
        this.contacts=contacts;
        if (star<1 || heart<1) throw new IllegalArgumentException("Invalid gift prices");
        // Ordre d’affichage : du moins cher au plus cher. Chaque identifiant a son SVG dans resources/gifts.
        var items=new ArrayList<Gift>();
        for (var entry : List.of(Map.entry("rose",5),Map.entry("star",star),Map.entry("kiss",15),Map.entry("fire",20),
                Map.entry("heart",heart),Map.entry("diamond",50),Map.entry("crown",100),Map.entry("rocket",200)))
            items.add(new Gift(entry.getKey(),entry.getValue(),"/api/gifts/"+entry.getKey()+".svg"));
        items.sort(Comparator.comparingInt(Gift::coins));
        var ordered=new LinkedHashMap<String,Gift>();
        items.forEach(g -> ordered.put(g.id(),g));
        catalog=Collections.unmodifiableMap(ordered);
    }

    /**
     * Catalogue des identifiants, montants en jetons et fichiers SVG animés.
     *
     * @return liste des cadeaux et de leurs tarifs
     */
    @GetMapping("/gifts")
    public Collection<Gift> catalog() { return catalog.values(); }

    /**
     * Sert uniquement les animations inscrites au catalogue, sans script ni source externe.
     *
     * @param id identifiant du cadeau
     * @return contenu SVG de l’animation
     */
    @GetMapping(value="/gifts/{id}.svg",produces="image/svg+xml")
    public ResponseEntity<ClassPathResource> animation(@PathVariable String id) {
        if (!catalog.containsKey(id)) throw new ResponseStatusException(NOT_FOUND);
        return ResponseEntity.ok().header("Content-Security-Policy","default-src 'none'; sandbox")
                .body(new ClassPathResource("gifts/"+id+".svg"));
    }

    /**
     * Clé UUID obligatoire. Le transfert et le message GIFT réussissent ou échouent ensemble.
     *
     * @param principal titulaire authentifié
     * @param peer identifiant de l’autre membre
     * @param gift identifiant du catalogue
     * @param key clé d’idempotence fournie par le client
     * @return message privé enregistré
     */
    @PostMapping("/messages/{peer}/gifts")
    @Transactional
    public DirectMessage send(Principal principal,@PathVariable long peer,@RequestParam String gift,
                              @RequestHeader("Idempotency-Key") UUID key) {
        var item=catalog.get(gift);
        if (item==null) throw new ResponseStatusException(BAD_REQUEST);
        long me=users.id(principal);
        contacts.requireFriends(me,peer);
        String ref=me+":"+key;
        var prior=messages.findByGiftReference(ref);
        if (prior.isPresent()) {
            var sent=prior.get();
            if (!sent.visibleTo(me) || sent.getRecipient()!=peer || !sent.getBody().equals(gift)) throw new ResponseStatusException(CONFLICT);
            return sent;
        }
        wallet.animated(me,peer,item.coins(),key,gift);
        return outbox.publish(me,peer,"GIFT",gift,ref);
    }
}

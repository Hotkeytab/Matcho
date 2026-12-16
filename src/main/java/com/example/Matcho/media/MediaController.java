package com.example.Matcho.media;

import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.matching.MatchingService;
import com.example.Matcho.messages.*;
import com.example.Matcho.social.Contacts;
import java.security.Principal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** Photos de profil et pièces jointes. Les liens ne sont jamais publics. */
@RestController
@RequestMapping("/api")
public class MediaController {
    private final com.example.Matcho.Profile.repository.ProfileRepository profiles;
    private final MediaStore media;
    private final MediaCodec codec;
    private final CurrentUser users;
    private final Contacts contacts;
    private final MatchingService matches;
    private final Outbox outbox;

    MediaController(com.example.Matcho.Profile.repository.ProfileRepository profiles,
                    MediaStore media, MediaCodec codec, CurrentUser users, Contacts contacts,
                    MatchingService matches, Outbox outbox) {
        this.profiles=profiles;
        this.media=media;
        this.codec=codec;
        this.users=users;
        this.contacts=contacts;
        this.matches=matches;
        this.outbox=outbox;
    }

    /**
     * Remplace la photo du titulaire. Le champ multipart file reçoit un JPEG ou un PNG.
     *
     * @param principal titulaire authentifié
     * @param file pièce multipart de six Mio au maximum
     * @return adresse de la photo personnelle
     */
    @PutMapping("/photo")
    @Transactional
    public Map<String,String> replace(Principal principal,@RequestParam MultipartFile file) {
        long id=users.id(principal);
        media.save(new MediaAsset("avatar:"+id,id,null,codec.decode(file,false)));
        String url="/api/photo/"+id;
        profiles.findByUserId(id).ifPresent(profile -> profile.setPhoto(url));
        return Map.of("url",url);
    }

    /**
     * Retourne le JPEG au titulaire, à ses amis ou au partenaire de la rencontre active.
     *
     * @param principal titulaire authentifié
     * @param owner identifiant du propriétaire de la photo
     * @return photo JPEG sans mise en cache
     */
    @GetMapping("/photo/{owner}")
    public ResponseEntity<byte[]> photo(Principal principal,@PathVariable long owner) {
        long id=users.id(principal);
        if (owner!=id && !matches.paired(id,owner)) contacts.requireFriends(id,owner);
        return response(asset("avatar:"+owner));
    }

    /**
     * Efface la photo personnelle. Une suppression répétée est sans effet.
     *
     * @param principal titulaire authentifié
     */
    @DeleteMapping("/photo")
    @Transactional
    @ResponseStatus(NO_CONTENT)
    public void delete(Principal principal) {
        long id=users.id(principal);
        media.deleteById("avatar:"+id);
        profiles.findByUserId(id).ifPresent(profile -> profile.setPhoto(null));
    }

    /**
     * Enregistre une image ou un vocal et son message dans une seule transaction.
     *
     * @param principal titulaire authentifié
     * @param peer identifiant de l’autre membre
     * @param kind PHOTO ou VOICE
     * @param file pièce multipart de six Mio au maximum
     * @return message privé enregistré
     */
    @PostMapping("/messages/{peer}/media")
    @ResponseStatus(CREATED)
    @Transactional
    public DirectMessage send(Principal principal,@PathVariable long peer,@RequestParam String kind,
                              @RequestParam MultipartFile file) {
        long me=users.id(principal);
        contacts.requireFriends(me,peer);
        if (!Set.of("PHOTO","VOICE").contains(kind)) throw new ResponseStatusException(BAD_REQUEST);
        String id=UUID.randomUUID().toString();
        media.save(new MediaAsset(id,me,peer,codec.decode(file,kind.equals("VOICE"))));
        return outbox.publish(me,peer,kind,"/api/media/"+id,null);
    }

    /**
     * Restitue le contenu uniquement aux participants de la conversation, sinon 404.
     *
     * @param principal titulaire authentifié
     * @param id identifiant de la pièce jointe
     * @return contenu de la pièce jointe autorisée
     */
    @GetMapping("/media/{id}")
    public ResponseEntity<byte[]> download(Principal principal,@PathVariable UUID id) {
        long me=users.id(principal);
        var item=asset(id.toString());
        if (item.ownerId!=me && !Objects.equals(item.recipientId,me)) throw new ResponseStatusException(NOT_FOUND);
        return response(item);
    }

    private MediaAsset asset(String key) {
        return media.findById(key).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
    }

    private ResponseEntity<byte[]> response(MediaAsset asset) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(asset.mime)).body(asset.payload);
    }
}

package com.example.Matcho.matching;

import com.example.Matcho.Profile.repository.ProfileRepository;
import com.example.Matcho.User.CurrentUser;
import com.example.Matcho.User.model.User;
import com.example.Matcho.media.MediaCodec;
import com.example.Matcho.social.*;
import jakarta.persistence.*;
import java.security.Principal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
@RequestMapping("/api/cards")
public class CardsController {
    /** status : état de modération, renseigné seulement pour son propriétaire (PENDING, APPROVED, REJECTED, HIDDEN). */
    public record Photo(String id, long likes, boolean liked, String status) {}
    public record Card(long id, String username, Integer age, String country, String bio, boolean published,
                       List<Photo> photos, long likes, long favorites, boolean saved, boolean liked, boolean friend, String intent, Integer pet, String badge, Integer frame,
                       Integer distance) {}
    public record Page(List<Card> items, Long next) {}
    /** located : une position récente est connue ; radius : rayon de recherche en km. */
    public record Place(boolean located, int radius) {}
    public record Decision(boolean matched, Card card) {}

    private final EntityManager db;
    private final CurrentUser users;
    private final Contacts contacts;
    private final Incidents incidents;
    private final PreferenceStore preferences;
    private final ProfileRepository profiles;
    private final MediaCodec codec;
    private final PhotoScreening screening;
    @org.springframework.beans.factory.annotation.Autowired private com.example.Matcho.media.MediaBudget budget;
    private final long reportsToHide;
    private static final org.slf4j.Logger audit = org.slf4j.LoggerFactory.getLogger("matcho.audit");

    CardsController(EntityManager db, CurrentUser users, Contacts contacts, Incidents incidents,
                    PreferenceStore preferences, ProfileRepository profiles, MediaCodec codec,
                    PhotoScreening screening,
                    @org.springframework.beans.factory.annotation.Value("${matcho.moderation.reports-to-hide:3}") long reportsToHide) {
        this.screening=screening;
        this.reportsToHide=Math.max(1,reportsToHide);
        this.db=db;
        this.users=users;
        this.contacts=contacts;
        this.incidents=incidents;
        this.preferences=preferences;
        this.profiles=profiles;
        this.codec=codec;
    }

    private User lock(long id) {
        User user = db.find(User.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (user == null) throw new ResponseStatusException(NOT_FOUND);
        db.refresh(user, LockModeType.PESSIMISTIC_WRITE);
        return user;
    }

    private List<String> photos(long owner) {
        return db.createQuery("select p.id from GalleryPhoto p where p.owner=?1 order by p.created,p.id",String.class)
            .setParameter(1,owner).getResultList();
    }

    /** Photos montrées à [viewer] : validées par le filtre, non masquées, et qu'il n'a pas signalées. */
    private List<String> shown(long owner, long viewer) {
        return db.createQuery("select p.id from GalleryPhoto p where p.owner=?1 and p.status='APPROVED' and not exists "
                + "(select r.id from PhotoReport r where r.photo=p.id and r.reporter=?2) order by p.created,p.id",String.class)
            .setParameter(1,owner).setParameter(2,viewer).getResultList();
    }

    private List<String> approved(long owner) { return shown(owner,Long.MIN_VALUE); }

    private boolean eligible(User user) {
        return user != null && user.cardPublished() && "active".equalsIgnoreCase(user.getStatus())
            && user.selfiePassed() && user.isEmailVerified() && user.getDateOfBirth()!=null
            && Members.age(user.getDateOfBirth()) >= 18;
    }

    private SearchProfile filter(User user) {
        return new SearchProfile(user.getCountry(), user.getGender(), Members.age(user.getDateOfBirth()),
            preferences.settings(user.getId()), Set.of());
    }

    private boolean compatible(User me, SearchProfile mine, User peer) {
        if (!eligible(peer)) return false;
        var theirs = filter(peer);
        return mine.accepts(peer.getId(), theirs) && theirs.accepts(me.getId(), mine);
    }

    private void visible(User me, User peer) {
        if (!eligible(me) || !compatible(me,filter(me),peer) || contacts.excluded(me.getId(),peer.getId())
            || incidents.excludedFromCards(me.getId()).contains(peer.getId())) throw new ResponseStatusException(NOT_FOUND);
    }

    private String key(long me, long peer, String kind) { return me+":"+peer+":"+kind; }
    private boolean marked(long me,long peer,String kind) {
        return db.find(CardAction.class,key(me,peer,kind))!=null;
    }
    private void mark(long me,long peer,String kind,boolean value) {
        String id = key(me,peer,kind);
        var previous = db.find(CardAction.class,id);
        if (!value && previous!=null) db.remove(previous);
        if (value && previous==null) db.persist(new CardAction(id,me,peer,kind));
    }

    private long publicLikes(long count) {
        for (long step : new long[]{100,50,25,10}) if (count >= step) return step;
        return 0;
    }

    private Card card(long viewer, User user, boolean friend) {
        long id = user.getId();
        Map<String,Long> totals = new HashMap<>();
        for (Object[] row : db.createQuery("select a.kind,count(a) from CardAction a where a.peer=?1 group by a.kind",Object[].class)
                .setParameter(1,id).getResultList()) totals.put((String)row[0],(Long)row[1]);
        var mine = db.createQuery("select a.kind from CardAction a where a.actor=?1 and a.peer=?2",String.class)
            .setParameter(1,viewer).setParameter(2,id).getResultList();
        var images = viewer == id
            ? db.createQuery("select p.id,p.status from GalleryPhoto p where p.owner=?1 order by p.created,p.id",Object[].class)
                .setParameter(1,id).getResultList().stream().map(r -> new Photo((String)r[0],totals.getOrDefault((String)r[0],0L),
                    mine.contains((String)r[0]),r[1]==null ? GalleryPhoto.PENDING : (String)r[1])).toList()
            : shown(id,viewer).stream().map(p -> new Photo(p,totals.getOrDefault(p,0L),mine.contains(p),null)).toList();
        var profile = profiles.findByUserId(id).orElse(null);
        var style = com.example.Matcho.astral.PublicStyle.forUser(db,id);
        Integer distance = null;
        if (viewer != id) {
            var now = java.time.Instant.now();
            var from = db.find(MemberPlace.class, viewer);
            var to = db.find(MemberPlace.class, id);
            if (from != null && to != null && from.located(now) && to.located(now))
                distance = MemberPlace.shown(MemberPlace.km(from.lat, from.lon, to.lat, to.lon));
        }
        return new Card(id,user.getUsername(),Members.age(user.getDateOfBirth()),user.getCountry(),
            profile==null ? null : profile.getBio(),user.cardPublished(),images,
            viewer == id ? totals.getOrDefault("LIKE",0L) : style.privateLikes() ? 0L : publicLikes(totals.getOrDefault("LIKE",0L)),
            viewer == id ? totals.getOrDefault("SAVE",0L) : 0L,mine.contains("SAVE"),mine.contains("LIKE"),friend,style.intent(),style.pet(),style.badge(),style.frame(),
            distance);
    }

    // --- Distance -----------------------------------------------------------------------------------

    private Place place(long id) {
        var place = db.find(MemberPlace.class, id);
        return place == null ? new Place(false, MemberPlace.DEFAULT_RADIUS)
            : new Place(place.located(java.time.Instant.now()), place.radius());
    }

    private MemberPlace own(long id) {
        var place = db.find(MemberPlace.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (place == null) {
            place = new MemberPlace(id);
            db.persist(place);
        }
        return place;
    }

    @GetMapping("/place")
    public Place location(Principal principal) { return place(users.id(principal)); }

    /** Position du téléphone, arrondie à 0,01° dès réception. Seule la distance arrondie est publiée. */
    @PutMapping("/place")
    public Place locate(Principal principal, @RequestParam double lat, @RequestParam double lon) {
        if (!Double.isFinite(lat) || !Double.isFinite(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180)
            throw new ResponseStatusException(BAD_REQUEST);
        long id = users.id(principal);
        own(id).locate(lat, lon, java.time.Instant.now());
        return place(id);
    }

    /** Oublie la position (permission retirée) : retour au seul filtre par pays. Le rayon est conservé. */
    @DeleteMapping("/place")
    public Place forget(Principal principal) {
        long id = users.id(principal);
        var place = db.find(MemberPlace.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (place != null) place.forget();
        return place(id);
    }

    @PutMapping("/radius")
    public Place radius(Principal principal, @RequestParam int km) {
        if (km < MemberPlace.MIN_RADIUS || km > MemberPlace.MAX_RADIUS) throw new ResponseStatusException(BAD_REQUEST);
        long id = users.id(principal);
        own(id).radius = km;
        return place(id);
    }

    @GetMapping("/me")
    public Card mine(Principal principal) {
        long me=users.id(principal);
        return card(me,db.find(User.class,me),false);
    }

    @PutMapping("/visibility")
    public Card publish(Principal principal,@RequestParam boolean enabled) {
        long id=users.id(principal);
        var me=lock(id);
        if (enabled) {
            CurrentUser.requireEligible(me);
            if (approved(id).isEmpty()) throw new ResponseStatusException(CONFLICT);
        }
        me.publishCard(enabled);
        return card(id,me,false);
    }

    @PutMapping("/photos/{id}")
    public Card upload(Principal principal,@PathVariable UUID id,@RequestParam MultipartFile file) {
        long owner=users.id(principal);
        var content=codec.decode(file,false);
        // Filtre exécuté dans le serveur avant tout enregistrement : une appli modifiée ne le contourne pas.
        var verdict=screening.check(content.bytes());
        if (verdict==PhotoScreening.Verdict.SENSITIVE) {
            audit.info("gallery refused account={} reason=sensitive",owner);
            throw new ResponseStatusException(UNPROCESSABLE_ENTITY,"sensitive");
        }
        var me=lock(owner);
        var ids=photos(owner);
        if (!ids.contains(id.toString())) {
            if (ids.size()>=6 || db.find(GalleryPhoto.class,id.toString())!=null)
                throw new ResponseStatusException(CONFLICT);
            budget.gallery(owner,content.bytes().length);
            db.persist(new GalleryPhoto(id.toString(),owner,content.bytes(),
                verdict==PhotoScreening.Verdict.CLEAR ? GalleryPhoto.APPROVED : GalleryPhoto.PENDING));
        }
        return card(owner,me,false);
    }

    @DeleteMapping("/photos/{id}")
    public Card delete(Principal principal,@PathVariable UUID id) {
        long owner=users.id(principal);
        var me=lock(owner);
        int deleted=db.createQuery("delete from GalleryPhoto p where p.id=?1 and p.owner=?2")
            .setParameter(1,id.toString()).setParameter(2,owner).executeUpdate();
        if (deleted>0) {
            budget.removed(owner);
            db.createQuery("delete from CardAction a where a.peer=?1 and a.kind=?2")
                .setParameter(1,owner).setParameter(2,id.toString()).executeUpdate();
            db.createQuery("delete from PhotoReport r where r.photo=?1").setParameter(1,id.toString()).executeUpdate();
        }
        if (approved(owner).isEmpty()) me.publishCard(false);
        return card(owner,me,false);
    }

    @GetMapping("/photos/{id}")
    public ResponseEntity<byte[]> image(Principal principal,@PathVariable UUID id) {
        long viewer=users.id(principal);
        var photo=db.find(GalleryPhoto.class,id.toString());
        if (photo==null) throw new ResponseStatusException(NOT_FOUND);
        if (viewer!=photo.owner) {
            visible(db.find(User.class,viewer),db.find(User.class,photo.owner));
            if (!GalleryPhoto.APPROVED.equals(photo.status) || reported(id.toString(),viewer)) throw new ResponseStatusException(NOT_FOUND);
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_JPEG).body(photo.jpeg);
    }

    private boolean reported(String photo, long viewer) {
        return !db.createQuery("select r.id from PhotoReport r where r.photo=?1 and r.reporter=?2",Long.class)
            .setParameter(1,photo).setParameter(2,viewer).setMaxResults(1).getResultList().isEmpty();
    }

    /**
     * Signale une photo précise (NUDITY, VIOLENCE, HATE, SHOCKING, OTHER). Retourne 204, aussi en cas de répétition.
     * La photo disparaît aussitôt pour l'auteur du signalement ; après plusieurs membres distincts, elle est
     * masquée pour tous jusqu'à la décision d'un administrateur.
     */
    @PostMapping("/photos/{id}/reports")
    @ResponseStatus(NO_CONTENT)
    public void reportPhoto(Principal principal,@PathVariable UUID id,@RequestBody ModerationController.Reason body) {
        long viewer=users.id(principal);
        String reason=body==null ? null : body.reason();
        if (reason==null || !PhotoReport.REASONS.contains(reason)) throw new ResponseStatusException(BAD_REQUEST);
        var photo=db.find(GalleryPhoto.class,id.toString(),LockModeType.PESSIMISTIC_WRITE);
        if (photo==null || photo.owner==viewer) throw new ResponseStatusException(NOT_FOUND);
        if (reported(photo.id,viewer)) return;
        if (!GalleryPhoto.APPROVED.equals(photo.status)) throw new ResponseStatusException(NOT_FOUND);
        visible(db.find(User.class,viewer),db.find(User.class,photo.owner));
        db.persist(new PhotoReport(photo.id,photo.owner,viewer,reason));
        audit.info("gallery report account={} photo={} reason={}",viewer,photo.id,reason);
        var since=photo.reviewedAt==null ? java.time.Instant.EPOCH : photo.reviewedAt;
        long distinct=db.createQuery("select count(distinct r.reporter) from PhotoReport r where r.photo=?1 and r.createdAt>?2",Long.class)
            .setParameter(1,photo.id).setParameter(2,since).getSingleResult();
        if (distinct>=reportsToHide) {
            photo.status=GalleryPhoto.HIDDEN;
            audit.info("gallery hidden photo={} reports={}",photo.id,distinct);
        }
    }

    private record Candidate(Long id, String username, String country, String gender, java.time.LocalDate birth,
                             String status, Boolean verified, java.time.Instant selfie, Preferences settings) {
        boolean matches(long viewer, SearchProfile mine) {
            var age=Members.age(birth);
            if (!"active".equalsIgnoreCase(status) || selfie==null || !Boolean.TRUE.equals(verified)
                    || age==null || age<18) return false;
            var theirs=new SearchProfile(country,gender,age,
                settings==null ? Preferences.defaults() : settings.settings(),Set.of());
            return mine.accepts(id,theirs) && theirs.accepts(viewer,mine);
        }
    }

    private record Picture(Long owner, String id) {}
    private record Reaction(Long peer, String kind, Long total, Integer mine) {}
    private record Details(Long id, String bio, Boolean privateLikes, String intent,
                           Integer pet, Boolean showBadge, Integer frame) {}
    private record Badge(Long recipient, String kind) {}
    private record Spot(Long id, Double lat, Double lon) {}

    // La page publique ne charge ni JPEG, ni profil privé, ni inventaire Astral.
    private List<Card> publicCards(long viewer, List<Candidate> selected, Map<Long,List<String>> pictures, Set<Long> friends,
                                   Map<Long,Integer> distances) {
        if (selected.isEmpty()) return List.of();
        var ids=selected.stream().map(Candidate::id).toList();
        var reactions=new HashMap<Long,Map<String,Reaction>>();
        for (var r:db.createQuery("""
                select a.peer,a.kind,count(a),max(case when a.actor=:viewer then 1 else 0 end)
                from CardAction a where a.peer in :ids and a.kind<>'PASS' group by a.peer,a.kind
                """,Reaction.class).setParameter("viewer",viewer).setParameter("ids",ids).getResultList()) {
            reactions.computeIfAbsent(r.peer(),ignored -> new HashMap<>()).put(r.kind(),r);
        }
        var details=new HashMap<Long,Details>();
        var badges=new HashMap<Long,String>();
        var enabled=new ArrayList<Long>();
        for (var d:db.createQuery("""
                select u.id,p.bio,a.privateLikes,a.intent,a.publicPet,a.showBadge,a.chosenFrame
                from User u left join u.profile p left join AstralAccount a on a.owner=u.id
                where u.id in :ids
                """,Details.class).setParameter("ids",ids).getResultList()) {
            details.put(d.id(),d);
            if (Boolean.TRUE.equals(d.showBadge())) enabled.add(d.id());
        }
        if (!enabled.isEmpty()) {
            for (var badge:db.createQuery("""
                    select c.recipient,c.kind from Compliment c where c.recipient in :ids
                    group by c.recipient,c.kind having count(c.sender)>=3
                    order by c.recipient,count(c.sender) desc,c.kind
                    """,Badge.class).setParameter("ids",enabled).getResultList())
                badges.putIfAbsent(badge.recipient(),badge.kind());
        }
        var result=new ArrayList<Card>();
        for (var peer:selected) {
            long id=peer.id();
            var d=details.get(id);
            if (d==null) continue;
            var actions=reactions.getOrDefault(id,Map.of());
            var photos=pictures.get(id).stream().map(photo -> {
                var r=actions.get(photo);
                return new Photo(photo,r==null ? 0 : r.total(),r!=null && r.mine()==1,null);
            }).toList();
            var likes=actions.get("LIKE");
            var saves=actions.get("SAVE");
            result.add(new Card(id,peer.username(),Members.age(peer.birth()),peer.country(),d.bio(),true,photos,
                likes==null || Boolean.TRUE.equals(d.privateLikes()) ? 0 : publicLikes(likes.total()),0,
                saves!=null && saves.mine()==1,likes!=null && likes.mine()==1,friends.contains(id),
                Objects.toString(d.intent(),""),d.pet(),badges.getOrDefault(id,""),d.frame(),distances.get(id)));
        }
        return result;
    }

    @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    @GetMapping
    public Page browse(Principal principal,@RequestParam(defaultValue="false") boolean saved,
                       @RequestParam(defaultValue="0") long after) {
        long id=users.id(principal);
        var me=db.find(User.class,id);
        if (!eligible(me)) throw new ResponseStatusException(FORBIDDEN);
        var friends=contacts.mutualIds(id);
        var hidden=new HashSet<>(incidents.excludedFromCards(id));
        hidden.addAll(db.createQuery("select case when b.ownerId=?1 then b.targetId else b.ownerId end from MemberBlock b where b.ownerId=?1 or b.targetId=?1",Long.class).setParameter(1,id).getResultList());
        if (!saved) hidden.addAll(friends);
        String condition=saved ? "exists (select a.id from CardAction a where a.actor=?1 and a.peer=u.id and a.kind='SAVE')"
            : "not exists (select a.id from CardAction a where a.actor=?1 and a.peer=u.id and a.kind in ('LIKE','PASS'))";
        var now=java.time.Instant.now();
        var here=db.find(MemberPlace.class,id);
        boolean located=here!=null && here.located(now);
        // Rayon : seulement pour la découverte (les favoris restent accessibles). Boîte englobante en base,
        // distance exacte ensuite. Sans position connue, le filtre par pays reste le seul critère.
        boolean ranged=located && !saved;
        double dLat=0,dLon=0;
        if (ranged) {
            dLat=here.radius()/111.0;
            double cos=Math.cos(Math.toRadians(here.lat));
            dLon=cos<0.01 ? 180 : here.radius()/(111.0*cos);
            condition+=" and exists (select m.memberId from MemberPlace m where m.memberId=u.id and m.updatedAt>?3"
                +" and m.lat between ?4 and ?5"+(here.lon-dLon<-180 || here.lon+dLon>180 ? "" : " and m.lon between ?6 and ?7")+")";
        }
        var query=db.createQuery("""
            select u.id,u.username,u.country,u.gender,u.dateOfBirth,u.status,u.emailVerified,u.selfiePassedAt,p
            from User u left join Preferences p on p.memberId=u.id
            where u.cardPublished=true and u.id<>?1 and u.id>?2 and
            """+condition+" order by u.id",Candidate.class)
            .setParameter(1,id).setParameter(2,after);
        if (ranged) {
            query.setParameter(3,now.minusSeconds(MemberPlace.MAX_AGE_SECONDS))
                .setParameter(4,here.lat-dLat).setParameter(5,here.lat+dLat);
            if (condition.contains("?6")) query.setParameter(6,here.lon-dLon).setParameter(7,here.lon+dLon);
        }
        var candidates=query.setMaxResults(60).getResultList();
        var mine=filter(me);
        var distances=new HashMap<Long,Integer>();
        var nearby=new HashSet<Long>();
        if (located && !candidates.isEmpty()) {
            for (var spot:db.createQuery("select m.memberId,m.lat,m.lon from MemberPlace m where m.memberId in :ids"
                    +" and m.lat is not null and m.updatedAt>:since",Spot.class)
                    .setParameter("ids",candidates.stream().map(Candidate::id).toList())
                    .setParameter("since",now.minusSeconds(MemberPlace.MAX_AGE_SECONDS)).getResultList()) {
                double km=MemberPlace.km(here.lat,here.lon,spot.lat(),spot.lon());
                if (km<=here.radius()) nearby.add(spot.id());
                distances.put(spot.id(),MemberPlace.shown(km));
            }
        }
        var compatible=candidates.stream().filter(c -> !hidden.contains(c.id()) && c.matches(id,mine)
            && (!ranged || nearby.contains(c.id()))).toList();
        var pictures=new HashMap<Long,List<String>>();
        if (!compatible.isEmpty()) {
            var ids=compatible.stream().map(Candidate::id).toList();
            for (var photo:db.createQuery("""
                    select p.owner,p.id from GalleryPhoto p where p.owner in :ids and p.status='APPROVED'
                    and not exists (select r.id from PhotoReport r where r.photo=p.id and r.reporter=:viewer)
                    order by p.owner,p.created,p.id
                    """,Picture.class).setParameter("ids",ids).setParameter("viewer",id).getResultList())
                pictures.computeIfAbsent(photo.owner(),ignored -> new ArrayList<>()).add(photo.id());
        }
        var selected=compatible.stream().filter(c -> pictures.containsKey(c.id())).limit(10).toList();
        // En cas de filtrage complet, avancer au dernier candidat examiné.
        Long next=null;
        if (selected.size()==10) next=selected.get(9).id();
        else if (candidates.size()==60) next=candidates.get(59).id();
        return new Page(publicCards(id,selected,pictures,friends,distances),next);
    }

    @PutMapping("/{peer}/choice")
    public Decision choose(Principal principal,@PathVariable long peer,@RequestParam String action,
                            @RequestParam boolean enabled,@RequestParam(required=false) UUID photo) {
        long id=users.id(principal);
        if (id==peer) throw new ResponseStatusException(BAD_REQUEST);
        lock(Math.min(id,peer));
        lock(Math.max(id,peer));
        var target=db.find(User.class,peer);
        visible(db.find(User.class,id),target);
        boolean friend=contacts.lists(id).friends().contains(peer);
        switch (action) {
            case "PHOTO" -> {
                if (photo==null || !shown(peer,id).contains(photo.toString())) throw new ResponseStatusException(NOT_FOUND);
                mark(id,peer,photo.toString(),enabled);
            }
            case "SAVE" -> mark(id,peer,"SAVE",enabled);
            case "PASS" -> {
                if (!enabled || friend) throw new ResponseStatusException(CONFLICT);
                mark(id,peer,"LIKE",false);
                mark(id,peer,"PASS",true);
            }
            case "LIKE" -> {
                if (!enabled) throw new ResponseStatusException(BAD_REQUEST);
                mark(id,peer,"PASS",false);
                mark(id,peer,"LIKE",true);
                if (!friend && marked(peer,id,"LIKE")) friend=contacts.match(id,peer);
            }
            default -> throw new ResponseStatusException(BAD_REQUEST);
        }
        return new Decision(action.equals("LIKE") && friend,card(id,target,friend));
    }
}

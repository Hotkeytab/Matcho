# Passation — backend Matcho

Document destiné au prochain agent ou développeur. Il décrit l'état dans lequel le backend a été
trouvé, tout ce que la session « Backend Matcho inspiré d'Azar » a ajouté ou corrigé (16-17 décembre
2026), et ce qui reste à faire. La référence de l'API reste [MATCHO-API.md](MATCHO-API.md).

L'utilisateur parle français. Il crée lui-même ses nouveaux projets : ne pas générer de projet ni
installer de SDK sans son accord. Ne jamais lui demander de jeton GitHub ni en enregistrer.

---

## 27 décembre 2026 — Fréquence des compliments

- Décision confirmée. 20 messages chacun avant le premier envoi. Pour chaque expéditeur d’une conversation, il faut ensuite 60 minutes et 20 nouveaux messages de chacun depuis son propre dernier compliment. Le retrait ne débloque pas un nouvel envoi.
- Compliments, ComplimentProgress, Outbox et Contacts. Table compliment_progress créée via Hibernate, compteurs plafonnés à 20, suppression à la clôture du compte. Initialisation au premier usage avec les messages encore disponibles, sans récupération des messages déjà expirés. Les envois ordinaires validés restent comptés après expiration. Voir MATCHO-API.md.
- Tests Gradle hors ligne sur base de test, 243 réussis et 2 ignorés, dont BackendTest pour les deux sens, 19/20, retrait et délai simulé. Redémarrage local autorisé effectué, démarrage confirmé sans erreur de schéma. Reste à vérifier un échange réel de bout en bout entre deux appareils.

## 1. Contexte

Matcho est une application de rencontre vidéo aléatoire inspirée d'Azar : on tombe sur un inconnu en
vidéo, on swipe pour passer au suivant, on like, et un like réciproque crée un match.

- Backend : Spring Boot 3.3.2, Java 17, Gradle, MySQL 8.4 (H2 pour les tests), JWT (jjwt 0.11.5),
  WebSocket native pour la signalisation WebRTC, SSE pour les événements temps réel.
- Front prévu : application Android native (Kotlin + Jetpack Compose + WebRTC), dans un projet séparé
  que l'utilisateur crée lui-même. Première version : authentification + vidéo aléatoire.
- Aucun flux audio ou vidéo ne passe par Spring : le serveur ne fait que la signalisation.

## 2. État trouvé au départ (16 décembre 2026)

Le backend avait été largement écrit par un agent précédent (Codex) :

- Commits existants : `9b1053b` (premier test d'appel vidéo, sur `origin/main`) et `2586367`
  (sécurisation, rencontres vidéo, messagerie, poussé sur `origin/feat/matcho-backend`).
- Une grande partie du travail de Codex n'était **pas commitée** : 47 fichiers (appels entre amis,
  historique des rencontres, médias, cadeaux, notifications, social, traduction…).
- Fonctionnalités déjà présentes : inscription et connexion JWT avec refresh token à rotation, sessions
  par appareil, mot de passe oublié par code e-mail, code e-mail obligatoire pour les admins, file
  d'attente de rencontre (WebSocket `/ws/video` et version REST par polling), filtres pays, genre, âge
  et langue, accès vidéo réservé aux 18 ans et plus avec adresse confirmée, amis et blocages,
  présence, historique avec like et favori, appels entre amis, messagerie privée (texte, photo,
  vocal), cadeaux payés en jetons, portefeuille, notifications persistées et SSE (sans Firebase),
  signalements et suspension, traduction locale facultative (LibreTranslate).
- Une documentation API détaillée existait déjà (`MATCHO-API.md`) et correspondait au code.
- Les tests passaient (146).

**Problèmes trouvés :**

1. **Hibernate** : impossible de supprimer un compte. Le lien compte/profil était enregistré deux fois,
   avec des clés étrangères croisées (`users.profile_id → profiles` et `profiles.user_id → users`).
   Erreur : `PropertyValueException: not-null property references a null or transient value :
   Profile.user` dans `UserService.deleteUser`. Codex avait testé le démarrage sur MySQL (log
   `.matcho-local/boot-check.log`) sans corriger ce problème. Les tables de jointure `friendships`
   (dans les deux sens) et `room_users` bloquaient aussi la suppression.
2. **Sécurité / HTTP** : toutes les erreurs (400, 404, 409, 429, 503) arrivaient au client en **401**.
   Spring renvoie les erreurs vers `/error`, et `SecurityConfig` bloquait ce renvoi
   (`anyRequest().denyAll()`). Les tests MockMvc ne pouvaient pas le voir. Pour un client mobile,
   c'était grave : un 401 déclenche renouvellement du jeton puis déconnexion.
3. **Manques pour un front** : le client ne pouvait pas connaître l'id de son propre compte (ni dans
   la réponse du login, ni dans le JWT, et pas de `/api/me`). Les rencontres, amis et conversations ne
   renvoyaient que des ids numériques, sans aucune fiche publique à afficher.
4. **Confirmation d'e-mail impossible en local** : aucun SMTP configuré, donc l'envoi du code
   répondait 503 et personne ne pouvait obtenir l'accès vidéo.

## 3. Ce qui a été fait

### Commit `48b1f5f` — poussé sur `origin/feat/matcho-backend`

Ce commit contient aussi tout le travail non commité de Codex trouvé au départ (59 fichiers au total).

**Correction Hibernate (suppression de compte)**
- `Profile/model/Profile.java` : `@OneToOne(optional=false) @JoinColumn(name="user_id", unique=true)`.
  Le profil est le seul propriétaire du lien.
- `User/model/User.java` : `@OneToOne(mappedBy="user", cascade=ALL, orphanRemoval=true)`.
- `social/Contacts.java` : nouvelle méthode `forget(id)`, qui efface `friendships` dans les deux sens et
  `room_users` avant la suppression.
- `User/service/UserService.java` : `deleteUser` appelle `contacts.forget` puis `delete(user)`.
- **Migration** `db/2026-12-16-profile-owner.sql` : supprime `users.profile_id` (clé et colonne) et rend
  `profiles.user_id` unique. `ddl-auto=update` ne supprime jamais de colonne, d'où ce script.
  **Déjà appliquée sur la base locale** (sauvegarde dans `.matcho-local/backups/`). **À appliquer une
  fois en production**, après sauvegarde.

**Correction des codes d'erreur**
- `Config/Security/SecurityConfig.java` : `.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()`.
  Le corps d'erreur ne contient aucun détail interne (`server.error.include-message=never`).

**Logique de rencontre façon Azar**
- `Auth/Sessions.java` : `Tokens` contient `userId`, obtenu via `CurrentUser`.
- `matching/MemberController.java` (nouveau) :
  - `GET /api/me` : compte complet, avec `videoAllowed` et `profileId`.
  - `GET /api/members/{id}` et `GET /api/members?ids=` (50 au maximum) : fiches publiques.
- `matching/Members.java` (nouveau) : fiche publique (pseudo, âge, genre, pays, bio, photoUrl, friend,
  online), sans nom réel, e-mail, téléphone ni date de naissance. Visible seulement par une personne en
  relation : appel en cours, déjà rencontrée, ami, invitation, conversation. Un blocage ou un
  signalement la masque dans les deux sens. Sinon 404.
- `matching/VideoSocket.java` : l'événement `MATCHED` contient `peer`, la fiche du partenaire, calculée
  hors du verrou de rencontre. `null` si la lecture échoue.
- Like mutuel = match :
  - `matching/EncounterController.java` et `Encounter.java` : champ `friend` ajouté aux entrées.
  - `matching/Encounters.java` : nouvelles requêtes `existsBy…`.
  - `Contacts.match()` crée l'amitié dans les deux sens.
  - Événement `Contacts.Matched` : alerte `MATCH` dans `NotificationController` et SSE `match` dans
    `InboxEvents`.

**Tests**
- Nouveaux : `ErrorStatusTest` (vrai serveur HTTP sur port aléatoire),
  `BackendTest.accountWithProfileAndContactsCanBeDeleted`, `loginAndMeExposeOwnIdentity`,
  `memberCardsFollowRelationships`, `mutualLikeCreatesMatch`.
- Rendus robustes :
  - `privateSignalsAndRoomClosure` crée ses propres comptes au lieu des ids fixes 1 et 2.
  - `UserServiceTest.testDeleteUser` reflète le nouveau `deleteUser`.

### Changement suivant — NON commité au moment de l'écriture

**Mode dev pour les codes e-mail**
- `Auth/EmailProof.java` : option `matcho.mail.dev-log` (défaut `false`). Sans SMTP et avec l'option
  activée, le code est écrit dans la console du serveur :
  `[DEV] Code VERIFY pour le compte <id> (<pseudo>) : <code>`. Si SMTP est configuré, il est
  toujours utilisé. Un avertissement s'affiche au démarrage tant que l'option est active.
- Activée **uniquement** dans `.matcho-local/matcho.properties` (exclu de git). Ne jamais l'activer en
  production.
- Test : `DevMailTest` (le code apparaît dans la console, se confirme, puis est refusé la seconde fois).
- `MATCHO-API.md` : paragraphe ajouté dans « Configuration de sécurité ».

### Documentation
- `MATCHO-API.md` mis à jour : `userId` au login, `/api/me`, nouvelle section « Fiches des membres »,
  `peer` dans `MATCHED`, like mutuel, événement SSE `match`, migration, codes d'erreur, POST
  `/api/profiles` qui répond 409 (l'inscription crée déjà le profil, utiliser PUT).

## 4. Vérifications faites

- `./gradlew test` : 155 tests, 0 échec, avant les modifications de l'autre session. La version à 154
  tests avait été lancée deux fois de suite pour vérifier qu'elle restait stable.
- Scénarios de bout en bout sur le vrai serveur avec la base MySQL locale (port 18080) :
  - inscription, connexion avec `userId`, `/api/me` ;
  - rencontre REST, fiche visible pendant et après l'appel, 404 pour un inconnu ;
  - like d'un seul côté (`friend:false`, aucune alerte), puis like réciproque (`friend:true`, amis,
    alerte `MATCH`), puis message privé (201) ;
  - codes d'erreur réels (409, 404, 400, 503, 401) ;
  - suppression d'un compte avec profil et amis (204, plus rien en base) ;
  - code e-mail en mode dev : `videoAllowed` passe de false à true.
- Les comptes de test (`e2e_*`) ont été supprimés de la base locale.
- **Non vérifié en conditions réelles** : la fiche `peer` dans `MATCHED` sur une vraie WebSocket.
  `VideoSocketTest` simule les comptes, donc `peer` y vaut `null`. Le code a été relu, mais aucun test
  ne voit la fiche passer.

## 5. État git au moment de l'écriture (17 décembre 2026)

- `main` local = `48b1f5f`, identique à `origin/feat/matcho-backend`. `origin/main` est resté au
  premier commit `9b1053b`. Les commits backend vont sur `feat/matcho-backend` :
  `git push origin main:feat/matcho-backend`.
- Le push HTTPS demande des identifiants GitHub. L'utilisateur pousse depuis Android Studio
  (Git → Push, branche de destination `feat/matcho-backend`).
- **Modifications non commitées** dans le dossier :
  - celles de cette session : `EmailProof.java`, `DevMailTest.java`, une partie de `MATCHO-API.md` ;
  - **celles d'une autre session qui travaille en parallèle sur le même backend** (probablement
    « Backend de chat Matcho »). Elles ne viennent pas de cette session et n'ont **pas été relues ni
    testées** par elle :
    - GIF dans les messages (`MediaCodec.java`, `MediaController.java`) ;
    - six nouveaux cadeaux (`resources/gifts/*.svg`, `GiftController.java`, triés par prix) ;
    - `SecurityConfig` : `DispatcherType.ASYNC` autorisé pour la fin des flux SSE ;
    - `UserController` : 409 au lieu de 500 sur pseudo, e-mail ou téléphone déjà utilisé ;
    - `MatchDirectory` : deux amis ne sont plus appariés au hasard ;
    - `InboxEvents` : les signaux SSE sont envoyés même avec `notifications=false` ;
    - `BackendTest` modifié en conséquence.
  - Relancer `./gradlew test` avant de commiter l'ensemble, et vérifier avec l'utilisateur qui commite
    quoi.

## 6. Lancer le backend en local

```bash
./.matcho-local/mysql start      # MySQL 8.4 local (status | stop | console | backup)
./gradlew bootRun                # charge .matcho-local/matcho.properties automatiquement
./gradlew test                   # H2, aucune base nécessaire
```

- Variables injectées par la config locale : `MATCHO_DB_URL`, `MATCHO_DB_USER`, `MATCHO_DB_PASSWORD`,
  `MATCHO_JWT_SECRET`, `matcho.mail.dev-log=true`. Ne jamais commiter `.matcho-local/`.
- Depuis l'émulateur Android, le backend est à `http://10.0.2.2:8080` (`ws://10.0.2.2:8080/ws/video`).
  Autoriser http/ws sans TLS en debug.

## 6 bis. Météo partagée par zone (25 décembre 2026)

- **Demande de l'utilisateur** (accord explicite pour modifier le backend) : que le serveur garde la météo par ville, pour que chaque application n'ait pas à interroger MET Norway.
- **Ajouté** : paquet `weather` (`WeatherController`, `WeatherService`, `WeatherZone`, `WeatherFetcher`, `MetNorway`), route `GET /api/weather` (voir MATCHO-API.md). Table `weather_zones` créée par `ddl-auto=update`, sans donnée de membre. Aucune dépendance ajoutée (client HTTP du JDK).
- **Vérifié** : `WeatherTest` (5 tests : partage par zone, compte obligatoire et coordonnées valides, expiration et 304, panne et pause 429, relecture après redémarrage, requêtes simultanées sans doublon) ; suite complète 209 tests, 0 échec. Appel réel à MET Norway depuis `MetNorway` (test temporaire supprimé) : 200 puis 304 à la revalidation.
- **Non vérifié** : démarrage sur MySQL local (création de la table) et appel depuis l'application connectée. Rien n'est commité.
- **Avant production** : ajouter un contact d'équipe (jamais personnel) dans `matcho.weather.agent`, mentionner dans la politique de confidentialité la position approximative transmise au serveur.

## 6 ter. Photo à vue unique (25 décembre 2026)

- **Demande de l'utilisateur** (« fait le », sur la recommandation qui annonçait une modification du backend) : photo visible une seule fois puis effacée, expirée si jamais ouverte, captures bloquées côté appli.
- **Ajouté** : type de message `ONCE`, colonne `opened_at` sur les messages (`ddl-auto=update`), champ `once` de la vue, route `POST /api/messages/{peer}/{id}/open` dans `MediaController` (transaction programmée : un refus 410 efface quand même le média), purge planifiée `purgeOnce()` (60 s), requête `MessageRepository.spentOnce`, effacement du média au retrait pour tous (`MessageActions`). Aucune dépendance ajoutée.
- **Vérifié** : `BackendTest.viewOncePhotoOpensOnceThenDisappears` (état READY, 404 sur /api/media des deux côtés, 404 expéditeur, 403 inconnu, 200 JPEG no-store, nouvel essai, OPENED, 410 et média effacé après 120 s, expiration à 8 jours, retrait pour tous) ; suite complète 211 tests, 0 échec.
- **Non vérifié** : démarrage sur MySQL local (ajout de la colonne) et parcours réel entre deux téléphones. Rien n'est commité.

## 7. Ce qui reste à faire

**Front (projet Android séparé)** : la session « Reprise de MainActivity.kt » a reçu le contexte.
Auth, vidéo aléatoire, like, puis amis, messagerie, notifications et cadeaux.

**Avant la production (backend)**
- Serveur TURN (coturn) et `MATCHO_ICE_*` : sans lui, pas de vidéo entre deux réseaux différents.
- HTTPS/WSS, vrai serveur, SMTP réel, `matcho.mail.dev-log` désactivé.
- Appliquer `db/2026-12-16-profile-owner.sql` en production. À terme, Flyway au lieu de
  `ddl-auto=update`.
- Notifications push (rien ne prévient l'utilisateur quand l'app est fermée).
- Google Play Billing pour l'achat de jetons (aucun crédit public aujourd'hui).
- Politique de conservation des médias (stockés en BLOB sans limite de durée).
- Une seule instance possible : file d'attente, appels, quotas et SSE sont gardés en mémoire.

**Limites connues**
- Deux likes envoyés à la même milliseconde peuvent rater le match (il suffit de re-liker).
- `POST /api/matches` (mode REST) ne renvoie pas la fiche : appeler `GET /api/members/{peer}`.
- Le code e-mail est un UUID de 36 caractères, peu pratique sur mobile. Un code à 6 chiffres a été
  proposé, pas encore décidé.

**Nettoyage facultatif** : dépendance `oauth2-client` inutilisée, ancien module `videochat`
(réservé aux admins), pull request de `feat/matcho-backend` vers `main`.

## 25/12/2026 — Photos de galerie
Contrôle local ONNX et signalement par photo confirmés. CardsController, GalleryPhoto, PhotoReport, GalleryModeration et Contacts assurent filtrage, reprise et traitement ADMIN. Voir MATCHO-API.md. Par défaut trois auteurs distincts déclenchent le masquage général. Les anciennes photos sont privées pendant la reprise. Vérifier la migration Hibernate sur copie de la base avant déploiement. Tests hors ligne et bootJar réussis (218 tests, images synthétiques, reprise après image illisible, répétitions et décision administrative). Aucun déploiement ni calibration réelle. Violence et haine sur signalement seulement.

## 25/12/2026 — Charge HTTP locale du Matching
Test demandé par l’utilisateur, isolé sur 127.0.0.1 et H2 mémoire. Relance volontaire avec MATCHO_LOCAL_LOAD=yes ./gradlew --offline test --tests '*LocalCardsLoadTest' --info --rerun-tasks. 80 comptes fictifs, GET /api/cards avec session et contrôle de 10 profils, sans JPEG. Six paliers de 4 s à 1/4/8/16/32/64 clients en boucle. 4 882 succès, aucune erreur. À 64 clients, 324,4 requêtes/s et p95 de 451,8 ms. Débit variable, à répéter sur environnement dédié avec base réaliste, parcours mixtes et charge soutenue avant toute estimation de capacité.

## 25/12/2026 — 100 000 profils, charge locale
LocalCardsLoadTest et build.gradle. Relance avec MATCHO_LOCAL_LOAD=yes MATCHO_LARGE_DATASET=yes ./gradlew --offline test --tests '*LocalCardsLoadTest' --info. JVM de test limitée à 1536 Mio. 100 000 profils publiés avec métadonnées de galerie vérifiés sur H2 en mémoire. Client et serveur sur la même machine (8 CPU logiques, 16 Gio). Requêtes authentifiées GET /api/cards avec curseur aléatoire et contrôle de 10 cartes, sans pause. Paliers de 10 s maximum à 8/32/64/128/256 clients. Débits 216,1/358,1/358,6/409,9/410,0 req/s. P95 des succès 70,7/197,9/399,9/713,8/1521,2 ms. 16 724 succès mesurés. Dernier palier interrompu sur deux dépassements du délai de 3 s. Gradle valide la collecte même en cas d’arrêt, vérifier les lignes LOAD. Pas de validation à 100 000 connexions. Prévoir générateurs séparés, environnement de préproduction et scénarios mixtes prolongés.

## 25/12/2026 — Optimisation de la liste Matching
Demande de diagnostic, de réduction du SQL et de l’attente des connexions. CardsController.browse lit une projection des candidats et leurs préférences, puis groupe les photos approuvées non signalées et les actions, profils et styles. Les badges restent conditionnés par le consentement. Contacts.mutualIds lit les relations réciproques en une requête. Maintenir les exclusions bidirectionnelles dans browse. Transaction de lecture seule READ_COMMITTED, capacité Hikari inchangée à dix dans les essais. Aucun cache de données privées ou changement de règles. BackendTest.publicPageKeepsPerViewerPrivacyAndPagination couvre les réactions, les compteurs privés, le badge, la pagination, les amis et le signalement. Suite hors ligne et bootJar réussis, 219 tests exécutés et un test de charge optionnel ignoré puis lancé séparément.

LocalCardsLoadTest mesure le CPU du processus (client, serveur et H2 ensemble), le tas JVM utilisé et les attentes Hikari échantillonnées toutes les 100 ms. Le compteur Hibernate mesure les préparations sur une requête de chauffe, hors JDBC direct. Sur le jeu de 100 000 profils, passage de 132 à 14. Après deux réponses 429 à huit travailleurs lors du premier essai optimisé, rotation des 256 sessions entre requêtes aux paliers inférieurs à 256. Aucun quota serveur modifié. À 256, un compte par travailleur dans les deux versions. Référence instrumentée interrompue sur deux délais dépassés (355,7 req/s, p95 1610 ms, 171,9 attentes moyennes). Premier parcours optimisé complet, 157 514 réponses valides. À 256, 5081,3 req/s, p95 88,2 ms, 14 attentes moyennes. Pic échantillonné du tas sur les paliers de 473 à 1279 Mio. Comparaison indicative, durées différentes au dernier palier. Mesurer aussi sur base de préproduction avec historique dense, médias et charge prolongée avant tout dimensionnement.

Seconde exécution complète, 90 322 réponses valides sans erreur. À 256 clients, 2426,7 req/s, p95 370,4 ms, 143 attentes moyennes et 1275 Mio de tas au pic. Forte variabilité à confirmer sur banc dédié. Aucune mise en production.

## 25/12/2026 — Services locaux facultatifs
Demande d’intégration de la supervision, du cache, du relais asynchrone et de NGINX. Voir ops/README.md. Installés par Homebrew avec dépendances, sans démarrage automatique. Nouveau profil localinfra, InboxRelay et InboxEvents, LanguageCache et LocalTranslator, SecurityConfig, Actuator/Micrometer et Jedis dans Gradle. Seule la machine locale peut utiliser ce profil. Les signaux SSE restent éphémères, avec secours local. Cache limité au catalogue des langues. Tests hors ligne et bootJar réussis, 221 tests exécutés et deux scénarios optionnels ignorés lors de la suite. InfraFallbackTest couvre la panne simulée du broker et la connexion de cache refusée. InfraSmokeTest lancé séparément avec RabbitMQ, Valkey, NGINX, Prometheus et Grafana réels sur H2, succès à deux reprises après correction de la file exclusive. Six panneaux Grafana vérifiés. Sauvegarde des 107 bibliothèques du JAR dans .matcho-local/backups/infra-20261225 avec contrôle SHA-256. Services arrêtés après les essais. L'instance habituelle 8081 n'a pas été redémarrée. Restent la bascule MySQL, les appels réels, la gestion multi-instance et les tests de charge mixtes.

## 25/12/2026 — Budget, éphémère et réponses
Accord utilisateur sur la réduction des coûts, les nouveaux messages de 24 h et les réponses. Cf. MATCHO-API.md. Changements dans DirectMessage, MessageController, Outbox, Expiry, MediaController, MediaCodec, MediaBudget, CardsController, Members, Contacts, ApiLimits et BackendTest. Plafond technique initial 5 Go de médias, réserve 2 Go, à ajuster. Les anciens messages restent intacts. Compilation bootJar et tests hors ligne réussis sur H2, 226 exécutés, deux scénarios optionnels ignorés. Essais de quota simultané, refus puis reprise, plafond global, texte autorisé, image bruitée recompressée, expiration forcée et citation hors conversation. Prévoir migration MySQL, vérification de la volumétrie et essai réel Android. Aucune mise en production.

## 27/12/2026 — Appel vocal entre amis

- **Décision avec l'utilisateur.** Bouton « Appel vocal » prévu par la maquette de discussion validée ; accord pour modifier le serveur.
- **Modifié.** `CallController` : paramètre `voice` (défaut faux) et champ `Ring.voice`, conservé à la confirmation de sonnerie et transmis à `MatchingService.direct`. `MatchingService.Match` : champ `voice` (constructeur à 3 arguments conservé pour la rencontre aléatoire) ; nouveau `Kind.CAMERA` (« on »/« off » seulement). `VideoSocket` : CAMERA limité comme CAPTURE et TEXT. MATCHO-API.md §Appel vidéo entre amis, point 6.
- **Tests.** `MatchingServiceTest.voiceCallIsSharedByBothSidesAndCameraSignalsAreChecked`, `BackendTest.voiceCallKeepsItsTypeFromInvitationToRoom` ; suite complète : 245 tests, 0 échec, 2 ignorés (27/12/2026).

## 27/12/2026 — Connexion avec Google

Accord explicite de l'utilisateur pour modifier le serveur (rien n'est commité ni déployé). Nouveaux `Auth/GoogleIdTokens.java`, `Auth/GoogleKeys.java`, `Auth/GoogleAuthController.java` ; `User.googleSubject` (colonne `google_subject`, créée par `ddl-auto=update`), `UserRepository.findByGoogleSubject` et `findFirstByEmailIgnoreCase`, route publique dans `SecurityConfig`. Aucune nouvelle dépendance (jjwt 0.11.5 et HttpClient du JDK). Config locale : `matcho.google.client-id` dans `.matcho-local/matcho.properties` (identifiant public du client Web, pas un secret), à renseigner après activation de Google dans Firebase Authentication. Vérifié : `GoogleAuthTest` 4/4, suite complète 243 tests, 0 échec, 2 ignorés. Non vérifié : jeton Google réel. Détails dans MATCHO-API.md, section du 27/12/2026.

## 26/12/2026 — Distance Matching, « en train d'écrire », réveil FCM

Accord explicite de l'utilisateur pour modifier le serveur (rien n'est commité ni déployé). Détails dans MATCHO-API.md, section du 26/12/2026.
- **Distance** : `matching/MemberPlace.java` (table `member_places`, position arrondie à 0,01°, rayon 5–200 km, 50 par défaut, péremption 30 jours) ; `CardsController` : routes `/api/cards/place` et `/api/cards/radius`, filtre de rayon dans `browse` (boîte englobante puis distance exacte), champ `distance` sur les cartes (minimum 2, pas de 5 au-delà de 20 km).
- **Frappe** : `messages/TypingController.java` (`POST /api/messages/{peer}/typing`, suit `showPresence`, 1 signal / 2 s) ; `InboxEvents.alert(recipient,event,data)` et relais RabbitMQ acceptant une donnée numérique.
- **FCM** : `notifications/PushToken`, `PushTokens`, `PushController`, `PushSender` (file bornée, purge des jetons morts), `FcmTransport` (HTTP v1, OAuth signé avec jjwt, client HTTP du JDK, aucune nouvelle dépendance). Actif seulement avec `matcho.push.credentials` (clé de compte de service, hors Git, dans `.matcho-local/`). Message sans contenu : `data.t=<type>`.
- **Vérifications** : nouveau `messages/ProximityTypingPushTest` (3 tests, transport FCM simulé, aucun appel à Google) ; suite complète hors ligne sur H2 : 238 tests, 0 échec, 2 ignorés (habituels). Non fait : démarrage sur MySQL local (Hibernate `update` créera `member_places` et `push_tokens`), envoi FCM réel (projet Firebase pas encore créé), charge avec rayon sur 100 000 profils.
- **À examiner** : index MySQL effectif pour la boîte englobante ; jetons d'un appareil dont la session est révoquée à distance (réveil sans contenu possible jusqu'à la déconnexion locale) ; triangulation par fausses positions (atténuée par l'arrondi, pas empêchée).

## 28 décembre 2026 — Instants animés

Le serveur local a été adapté et redémarré avec accord. Le champ joinedOn de /api/me donne la date de création du compte au seul titulaire. Une fiche membre peut inclure pet (0 à 11) si le lecteur est ami et si le propriétaire a activé shareWithFriends avec /api/astral. Ce choix vaut faux par défaut et reste indépendant de publicPet et de la carte de rencontre. La désactivation remet friend_pet à null.

Les messages directs confirmés exposent moment, masque facultatif combinant 1 pour le premier échange, 2 pour le centième et 4 pour le premier vocal. Un retrait masque ce champ. Outbox renseigne le compteur après dédoublonnage dans la transaction commune aux deux sens. ComplimentProgress utilise la ligne de la paire triée. exchanges plafonne à 100 et voice_seen demeure indépendant des compliments. La reprise utilise les messages encore disponibles et le minimum connu du compteur de compliments. Les anciens échanges déjà effacés ne sont pas tous récupérables.

Changements dans Journey, AstralController, MemberController, Members, DirectMessage, Outbox, ComplimentProgress et BackendTest. Tests Gradle hors ligne réussis (246 réussites, 2 ignorés). Vérifications synthétiques de lecture des deux côtés, de la visibilité de la mascotte, du premier vocal et du seuil de 100 préparé en base. Démarrage sur le port 8081, réponse 401 hors connexion, sans erreur de schéma relevée. Reste à valider sur deux comptes réels.

## 28 décembre 2026 — Compagnons entre amis

Le choix shareWithFriends est activé à la première visite pour les nouveaux comptes uniquement grâce au marqueur nullable companionDefault de User. Un ancien compte sans état conserve le défaut privé. Le premier choix explicite ferme explainSharing. Le réglage petGestures est indépendant du partage. La désactivation des gestes ne retire pas le compagnon.

POST /api/astral/gestures/{peer}/{action} accepte hug, rose, tease, miss, coffee et tickle. La route exige deux amis autorisés qui partagent leur compagnon et acceptent les gestes. Retour 204 après acceptation, 400 pour une action inconnue, 403 sans accès, 429 pendant les 15 secondes qui suivent un geste du même expéditeur. Aucun débit, aucun message direct, aucune notification mobile. Le signal SSE pet-{action} contient uniquement le numéro de l’expéditeur. Le signal est émis après validation de la transaction et ne fournit aucun accusé de présence. Seule la date du dernier envoi est conservée pour la limite. Le relais optionnel accepte les six noms.

User, AstralController, Journey, PetGestures, InboxEvents, InboxRelay et BackendTest modifiés. Redémarrage local sur 8081. Gradle hors ligne avec H2 et MockMvc, 249 tests réussis, deux ignorés. Vérification du refus, de la limitation et de la remise de rose et câlin sur deux flux distincts. Aucune session de production utilisée. Reste à tester sur deux appareils connectés et avec plusieurs instances.

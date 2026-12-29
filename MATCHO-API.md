# Matcho — API de développement

Utiliser un compte actif et le jeton Bearer de POST /api/authenticate.
Pour les tests locaux, lancer bash gradlew clean build. H2 est réservé aux tests.
En production, prévoir la migration MySQL des tables incident et movement et vérifier
l’unicité des noms d’utilisateur existants. Le rôle USER doit exister avant inscription.

## Configuration de sécurité

Injecter MATCHO_DB_URL, MATCHO_DB_USER, MATCHO_DB_PASSWORD et MATCHO_JWT_SECRET
dans l’environnement de lancement. Utiliser une nouvelle clé aléatoire forte, par
exemple la sortie de openssl rand -hex 32. Ne pas réutiliser les anciennes valeurs
du dépôt. Changer séparément le mot de passe MySQL sur le serveur. Le changement
invalide les JWT historiques. Configurer HTTPS et WSS au niveau du frontal.
Les identifiants sont portés par Authorization Bearer, jamais par cookie.

Pour l’envoi SMTP avec STARTTLS, renseigner SPRING_MAIL_HOST, SPRING_MAIL_PORT,
SPRING_MAIL_USERNAME, SPRING_MAIL_PASSWORD et MATCHO_MAIL_FROM. Sans SMTP,
les demandes de code retournent 503. En développement local uniquement,
matcho.mail.dev-log=true (dans .matcho-local/matcho.properties) écrit le code dans
la console du serveur, ligne « [DEV] Code VERIFY pour le compte <id> », au lieu de
répondre 503. SMTP reste prioritaire s’il est configuré. Ne jamais l’activer en production. Configurer la base avant déploiement avec
login_sessions, users.email_verified, le rôle USER et les index métier.
Vérifier sur une copie de MySQL avant de migrer. L’environnement de test utilise H2.

## Authentification et sessions

- POST /api/users/register reçoit username, password (12 caractères minimum,
  72 octets maximum), email, gender, firstName, lastName, phoneNumber et
  dateOfBirth ISO obligatoire. Aucun rôle ni solde fourni n’est accepté.
  Réservé aux 18 ans révolus (UTC) : date absente, future, de moins de 18 ans
  ou de plus de 120 ans → 400 {"errors":["Adults only"]}. Même règle pour la
  création d’un compte Google.
- Accès réservé aux adultes (28/12/2026). Sans date déclarée de 18 ans révolus,
  ces préfixes répondent 403 avec l’en-tête X-Matcho-Restriction: adult :
  /api/messages (dont le flux SSE), /api/friends, /api/contact-code, /api/gifts,
  /api/astral/gestures, /api/astral/compliments, /api/calls, /api/matches,
  /api/cards, /api/encounters, /api/video-chat, /api/presence, /api/members et
  PUT /api/users/{userId}/addFriend. Le même 403 s’applique quand l’autre membre
  visé par la route (peer, recipient, friendId, id de /api/members/{id}) n’est
  pas adulte. Restent ouverts : /api/me, compte, profil, réglages, blocages,
  signalements, selfie, photo, état du compagnon, notifications et
  DELETE /api/users/{id} (suppression de son compte, 204, sessions révoquées).
  Une date déjà déclarée reste définitive. Ceci ne vérifie pas l’âge réel.
- POST /api/authenticate reçoit username et password. Un administrateur reçoit
  202 et répète la requête avec code reçu par courriel. Une réussite renvoie
  jwt, refreshToken, sessionId, expiresAt, userName, rolename et userId.
- GET /api/me retourne le compte connecté : id, username, email, emailVerified,
  firstName, lastName, gender, country, dateOfBirth, age, phoneNumber, coins, role,
  videoAllowed (adresse confirmée et 18 ans déclarés), profileId, bio et photoUrl.
  À charger au démarrage. Utiliser id pour PUT /api/users/{id} et profileId pour
  PUT /api/profiles/{id}.
- POST /api/auth/refresh reçoit refreshToken. Conserver atomiquement la nouvelle
  paire côté client, un seul renouvellement simultané. JWT_SECONDS vaut 900
  par défaut. MATCHO_REFRESH_DAYS vaut 30 à partir de la connexion initiale.
  La rotation HTTP ferme les flux associés à l’ancienne génération. Pendant un
  appel, utiliser la commande WebSocket REFRESH décrite ci-dessous à la place.
  Rouvrir le flux SSE après toute rotation.
- GET /api/auth/sessions retourne les appareils (User-Agent déclaré), id,
  createdAt et expiresAt. DELETE /api/auth/sessions/{id} révoque un appareil.
  DELETE /api/auth/sessions les révoque tous. POST /api/auth/logout ferme la session.
- POST /api/auth/password reçoit currentPassword et newPassword, puis révoque
  toutes les sessions. Ces mutations renvoient 204.
- POST /api/auth/email/send avec JWT envoie le code de confirmation (202).
  POST /api/auth/email/confirm reçoit code et répond 204. Chaque code est
  personnel, à usage unique et valide dix minutes. Vidéo réservée aux adresses
  confirmées avec âge déclaré de 18 ans révolus. Ceci ne vérifie pas l’identité.

## Modération et limites

POST /api/moderation/{peer}/reports reçoit reason (1 à 255 caractères) et
enregistre un signalement (204). Le blocage reste une action distincte. GET /api/admin/reports?page=0 liste les
signalements. PUT /api/admin/users/{id}/suspension reçoit suspended et reason,
révoque les sessions et retourne 204. Les listes de profils et anciens salons
vidéo sont réservés aux administrateurs. Les profils individuels sont privés.

Erreurs courantes — 400 entrée invalide, 401 jeton absent ou périmé, 403 accès
interdit, 404 ressource non visible, 409 conflit, 429 quota dépassé.
MATCHO_LIMITS accepte 10 entiers séparés par des virgules. Valeurs par défaut
5 connexions/min par compte, 5 inscriptions/h par IP, 30 recherches/min,
60 messages/min, 10 signalements/h, 300 signaux/min, 30 renouvellements/min
par IP, 5 envois de code/h, 600 trames/min et 900 requêtes/min. Les quotas,
les codes et les connexions actives sont locaux au processus. Configurer les
adresses IP de confiance sur le frontal, avec limite de taille des corps HTTP.

### Détection « Présumé mineur » — 29/12/2026

Le serveur analyse, après enregistrement et sans prévenir l'auteur, les textes privés (envoi et
modification), le texte des rencontres vidéo et la bio. Lexique hors ligne `safety/MinorSignals`
(français, anglais, arabe, arabe tunisien en lettres latines) : âge déclaré de 8 à 17 ans, réponse
courte à « quel âge ? », année de naissance, « je suis mineur », collège, lycée, parents, école.
Les âges d'autrui ou passés (« mon fils a 15 ans », « depuis 15 ans », « quand j'étais au collège »)
et les durées sont écartés. Les mots sexuels seuls ne créent rien ; à côté d'un indice de minorité
dans la conversation, ils passent le ticket en priorité HIGH. Un signalement dont le motif commence par
« Personne mineure » ouvre aussi un ticket (un par auteur tant qu'il est ouvert).

Un ticket (`safety_ticket`) : kind PRESUMED_MINOR, title « Présumé mineur », subject, peer, reporter,
source MESSAGE, EDIT, BIO, VIDEO_TEXT, REPORT ou ACCUMULATED, severity NORMAL ou HIGH, score,
statedAge, terms, status OPEN, CONFIRMED ou DISMISSED, autoSuspended. L'extrait est un JSON des
10 derniers messages des deux membres ; photos, vocaux et GIF y sont remplacés par « [photo] »,
« [vocal] »… sans lien ni fichier. Même conversation et ticket ouvert depuis moins de 24 h : le ticket
est complété. Indices faibles : cumul sur 7 jours, ticket à partir de 8 points et deux familles.
Suspension automatique (statut suspended, sessions révoquées, rencontre quittée) dès 3 tickets non
rejetés en 30 jours, ou 2 si l'un est HIGH. Réglages `matcho.safety.suspend-after` (3),
`matcho.safety.suspend-after-high` (2), `matcho.safety.weak-threshold` (8), `matcho.safety.async`
(true). Extraits effacés 90 jours après la décision, indices faibles après 7 jours.

Administration (rôle ADMIN) :
- GET /api/admin/safety/tickets?status=OPEN|CONFIRMED|DISMISSED|ALL&page=0 — 50 résumés, sans extrait.
- GET /api/admin/safety/tickets/{id} — détail avec extrait (consultation journalisée).
- GET /api/admin/safety/users/{id}/tickets — tickets d'un membre.
- PUT /api/admin/safety/tickets/{id} reçoit decision CONFIRMED ou DISMISSED, note (500 caractères)
  et reactivate. CONFIRMED suspend le compte s'il est actif ; DISMISSED avec reactivate le réactive.

Connexion d'un compte suspendu : avec le bon mot de passe, 403 et `X-Matcho-Restriction: suspended`
(aussi pour Google) ; sinon 401 sans indication.

## Temps réel pour Android

Ouvrir une WebSocket native WSS sur /ws/video avec Authorization Bearer dans
la requête HTTP initiale. Un seul canal actif par compte. Le prototype STOMP
sur /ws est désactivé par défaut. Ne pas activer legacy-stomp en production.

Envoyer un objet JSON par trame texte (64 Kio maximum). Exemple de parcours

1. Envoyer `{"type":"JOIN"}`. WAITING signifie que la recherche est en cours.
   MATCHED contient match.room, match.peer, match.initiator et peer, la fiche
   publique du partenaire (voir Fiches des membres) à afficher sur la vidéo. Si peer
   vaut null, appeler GET /api/members/{match.peer}. Attendre MATCHED
   avant de créer la connexion WebRTC. Envoyer `{"type":"PING"}` toutes les
   20 secondes en recherche ou en appel. Le serveur répond PONG.
2. Appeler GET /api/matches/ice avec le JWT. Utiliser iceServers pour WebRTC.
   expiresAt est en secondes Unix. Renouveler les identifiants avant expiration.
3. L'initiateur envoie `{"type":"SIGNAL","room":"UUID","signal":{"kind":"OFFER","data":"SDP"}}`.
   Son partenaire répond avec ANSWER. Envoyer chaque candidat ICE dès sa découverte,
   mettre en attente les candidats distants tant que la description distante manque.
   TEXT sert au chat privé, limité à 2 000 caractères. Afficher comme texte brut.
4. Un swipe à gauche ou à droite envoie `{"type":"NEXT","room":"UUID"}`.
   ENDED demande de fermer le PeerConnection et de vider les anciens candidats.
   L'auteur reçoit ensuite WAITING ou MATCHED. Le partenaire peut relancer JOIN.
   Ignorer tout signal dont la salle ne correspond plus. Aucun like automatique.
   Deux membres déjà amis (match ou invitation acceptée) ne sont plus appariés au hasard :
   ils se retrouvent par l'appel vidéo entre amis.
5. Pour arrêter, envoyer `{"type":"LEAVE"}`. Pour signaler et exclure la paire,
   envoyer `{"type":"REPORT","room":"UUID","reason":"spam"}`.
   Une fermeture de socket met fin à la rencontre. Se reconnecter avec un JWT
   valide et refaire JOIN. Les signaux sont éphémères, sans rejeu.
6. ERROR_400 indique une commande invalide, ERROR_409 une session ou salle
   obsolète, ERROR_429 une file saturée. Recréer la connexion WebRTC si des
   signaux sont perdus. Ne pas mélanger polling et WebSocket pour un même compte.

## Déploiement vidéo

Configurer MATCHO_ICE_STUN et MATCHO_ICE_TURN avec les URI séparées par des
virgules, par exemple stun:relay.example.org:3478 et
turn:relay.example.org:3478?transport=udp,turns:relay.example.org:5349?transport=tcp.
MATCHO_ICE_SECRET doit correspondre au secret partagé coturn, injecté hors Git.
MATCHO_ICE_TTL règle la validité en secondes (3600 par défaut). Sans configuration
la liste est vide. Le endpoint ne déploie pas de relais. Le proxy doit accepter
Upgrade WebSocket et conserver les connexions au-delà du délai de présence.
Activer TLS. Utiliser une instance Spring unique tant que la file et le routage
ne sont pas partagés. Vérifier sur deux réseaux distincts le mode relais forcé,
le passage Wi-Fi vers mobile, la perte de paquets, le débit et le délai avant
la première image. Aucun flux audio/vidéo ne transite par Spring.

## Rencontre REST

1. POST /api/matches renvoie 202 en attente. Répéter jusqu’à obtenir 200 avec room, peer et initiator.
2. Le client initiateur crée une offre WebRTC. Chaque participant transmet les messages
   par POST /api/matches/{room}/signals avec un objet JSON comme
   {"kind":"OFFER","data":"..."} (OFFER, ANSWER ou ICE).
3. POST /api/matches/{room}/poll retire les messages en attente. Interroger régulièrement,
   même sans message. Après 60 secondes d’inactivité par défaut (matcho.timeout-seconds),
   la paire est libérée au prochain contrôle, au plus tard au nettoyage périodique (5 s par défaut).
   Un conflit HTTP 409 indique une salle périmée ou inconnue.
4. POST /api/matches/{room}/next relance la recherche (200 ou 202). DELETE /api/matches quitte la file ou ferme la rencontre.
   POST /api/matches/{room}/reports avec un motif text/plain de 1 à 255 caractères
   ferme aussi la rencontre et exclut la paire des futures recherches.

Les appels sont en mémoire sur une seule instance. Un redémarrage les interrompt.
La signalisation REST est distincte des anciens salons WebSocket. La vidéo, les
serveurs STUN/TURN et la reprise après une perte réseau restent à intégrer côté client.

## Jetons

GET /api/wallet renvoie balance et les 50 derniers mouvements.
POST /api/wallet/gifts/{recipient}?amount=10 transfère 10 jetons. Fournir un UUID
dans Idempotency-Key et conserver cette même clé pour chaque reprise du même envoi.
Une opération différente avec cette clé ou un solde insuffisant renvoie 409.
Aucun endpoint public de crédit. Le service interne attend une référence unique
de paiement vérifié et une quantité déterminée côté serveur. Les achats Google Play,
remboursements et renouvellements restent à connecter avant toute vente.

## Messagerie privée hors appel

Les réponses API incluent X-Matcho-Time, l’heure serveur en millisecondes Unix.
Le client utilise cette référence avec un compteur monotone. Le serveur valide chaque délai.
Utiliser le JWT du compte actif. Une invitation doit être acceptée. La route
historique PUT /api/users/{userId}/addFriend/{friendId} crée une demande et ne
remplace pas la décision du destinataire. Un blocage ou le retrait du contact empêche les nouveaux envois dans les deux sens.
Chaque participant conserve son historique. Les messages TEXT des appels restent
éphémères et ne sont pas copiés ici.

- POST /api/messages/{peer} avec `{"body":"Bonjour"}` renvoie le message créé (201).
  Texte brut de 1 à 2 000 caractères. L’expéditeur est déduit du JWT.
- GET /api/messages?page=0 renvoie 50 conversations par page, par ordre d’activité,
  avec peer, lastId, unread, muted et lastEditedAt (date de modification du dernier message).
- PUT /api/messages/{peer}/{id} avec `{"body":"Texte corrigé"}` modifie son propre texte
  (1 à 2 000 caractères, contacts réciproques). La réponse contient editedAt. Le serveur
  invalide la traduction précédente. L’heure de départ reste sentAt.
- DELETE /api/messages/{peer}/{id} efface uniquement sa copie, sans limite de temps.
  Avec ?everyone=true, seul l’auteur peut retirer le contenu pour les deux participants.
  Modification et retrait pour tous exigent moins de 3 600 secondes depuis sentAt
  (410 après expiration, 403 pour l’autre participant, 404 hors conversation).
  Le retrait laisse une ligne WITHDRAWN sans contenu ni réactions dans les deux historiques.
  Chaque participant peut masquer cette ligne pour lui seul.
  POST /api/messages/{peer}/capture (204) entre contacts réciproques crée une notification
  CAPTURE (resourceId = auteur) et un événement SSE capture, sauf mise en sourdine.
  En vidéo, SIGNAL CAPTURE de valeur "1" est réservé à la salle active, sans image.
  Ces événements sont déclaratifs et dépendent de la détection sur le terminal.
  Les textes envoyés ou modifiés masquent les insultes reconnues par **** et refusent
  le partage de comptes sociaux détectés. Le client avertit le destinataire des numéros possibles.
  Le retrait d’un cadeau ne change pas les soldes.
- DELETE /api/messages/{peer}?through=123 efface ses copies jusqu’à cet ID inclus.
  Un nouvel envoi réaffiche le fil. Les alertes liées sont supprimées pour le titulaire.
- PUT /api/messages/{peer}/mute?muted=true coupe les alertes de messages et réactions
  de ce fil pour ce compte. false les réactive. Les appels et les compteurs restent actifs.
- GET /api/messages/{peer}/visible?ids=1,2,3 filtre les messages chargés (300 IDs maximum)
  après le signal SSE history ou une reconnexion. Réconcilier par ID, sans supposer d’ordre.
  Les pièces jointes exigent une copie visible du message.
- GET /api/messages/{peer} renvoie les 50 derniers messages du plus récent au plus ancien.
  Pour remonter, ajouter ?before= avec le plus petit identifiant reçu.
- PUT /api/messages/{peer}/read?through=123 marque uniquement les messages reçus
  jusqu’à l’identifiant affiché inclus et renvoie le nombre de modifications.
- PUT /api/messages/{peer}/{messageId}/reaction?emoji=love pose ou remplace la réaction
  du compte (une par membre et par message). Codes : love, haha, wow, sad, angry, like ;
  autre code → 400. Message hors de la paire ou contact retiré → 404/403. Idempotent.
- DELETE /api/messages/{peer}/{messageId}/reaction retire la réaction (204, idempotent).
  L’historique expose canReact (autorisation de réagir entre contacts) et `reactions: [{member, emoji}]` sur chaque message. Le pair reçoit
  le signal SSE reaction ; l’auteur du message reçoit une alerte REACTION dont
  resourceId vaut `réacteur:messageId:emoji`.
- GET /api/messages/events ouvre un flux SSE authentifié (5 par compte au maximum).
  Recharger la boîte sur ready et message. Reconnecter à la fermeture (60 secondes
  maximum par connexion). Les signaux SSE sont locaux à l’instance et sans contenu.
  Voir la synchronisation des alertes persistées ci-dessous.

Sur une base existante sans mise à jour automatique, ajouter les colonnes temporelles
nullables edited_at, withdrawn_at, sender_hidden_at et recipient_hidden_at à direct_messages.
Créer conversation_mutes (id auto-incrémenté, owner_id, peer, unicité du couple).
Prévoir la table direct_messages et ses deux index en migration MySQL avant déploiement.

## Récupération du mot de passe

Ces deux routes publiques utilisent le canal SMTP de confirmation.

- POST /api/auth/password/forgot avec {"email":"membre@example.org"} retourne
  202 même si le compte est inconnu, 503 si SMTP n’est pas configuré, 429 au quota.
- POST /api/auth/password/reset avec email, code et newPassword (12 caractères au
  minimum et 72 octets au maximum). Le code de récupération, distinct de la
  confirmation d’adresse, expire après dix minutes. Une réussite renvoie 204
  et révoque toutes les sessions. Un code invalide ou utilisé donne 401.

## Préférences et présence

GET /api/preferences lit les réglages. PUT /api/preferences remplace entièrement
l’objet. Envoyer les trois booléens à chaque modification. Exemple complet

```json
{
  "country": "FR",
  "gender": null,
  "minAge": 21,
  "maxAge": 39,
  "language": "fr",
  "translation": false,
  "notifications": true,
  "showPresence": true
}
```

Les filtres correspondent au partenaire recherché. Une valeur null enlève le
critère. Le pays personnel se définit par PUT /api/users/{id} avec country sur
deux lettres. L’âge est calculé en UTC sur la date déclarée. Les bornes de 18
à 120 sont inclusives. Un critère actif refuse une donnée absente. La sélection
aléatoire vérifie les deux profils. Après modification des préférences en
attente, refaire JOIN. Une rencontre active continue.

- PUT /api/presence prolonge la présence de 60 s. Renouveler toutes les 20 s
  tant que l’application est au premier plan. Les trames vidéo la prolongent aussi.
- DELETE /api/presence signale le passage hors ligne.
- GET /api/presence/{peer} retourne un booléen aux amis uniquement. La présence
  masquée et l’état hors ligne donnent tous deux false.

## Invitations, exclusion et historique

- GET /api/friends renvoie incoming, outgoing et friends (listes d’identifiants).
- POST /api/friends/{peer} invite, PUT /api/friends/{peer}?accept=true accepte
  et accept=false refuse. DELETE /api/friends/{peer} annule ou retire les deux
  liens. Succès 204. Une demande inverse en attente donne 409 lors du POST.
- GET /api/blocks liste ses blocages. PUT /api/blocks/{peer} interrompt la
  rencontre de cette paire et retire les contacts. DELETE /api/blocks/{peer}
  retire uniquement sa propre décision. Une nouvelle invitation reste nécessaire.
  GET /api/blocks/profiles liste les id et username des seuls profils bloqués par le titulaire.
  Un déblocage effectif interdit au titulaire de rebloquer le même profil durant 24 heures.
  PUT renvoie 409 avec Retry-After en secondes pendant ce délai. Un second DELETE ne le prolonge pas.
  La table block_cooldowns conserve pair_key (clé primaire) et available_at (instant UTC).
  Le signalement avec motif obligatoire reste disponible pendant les 24 heures.
  Le signalement exclut la paire des rencontres aléatoires. Il laisse les contacts,
  les profils autorisés, les messages et les réactions accessibles.
- GET /api/encounters?page=0&favorites=false&likes=false renvoie 50 rencontres
  maximum par page, par ordre décroissant. Les filtres vrais sont cumulatifs.
- PATCH /api/encounters/{room} avec {"liked":true,"favorite":true} modifie les
  seuls champs présents. Le favori et le like restent privés : l’autre membre
  n’est pas prévenu d’un like non réciproque. Le cœur est accepté uniquement pendant la vidéo
  aléatoire active (409 après la fin). Avec deux cœurs dans cette même salle, c’est un match : amitié créée dans les deux sens, alerte MATCH
  (resourceId = l’autre membre) et événement SSE match pour les deux. Ils peuvent
  alors s’écrire et s’appeler. Chaque entrée contient room, peer, startedAt, direct,
  liked, favorite, matched (deux cœurs dans la même salle) et friend (vrai si l’amitié est réciproque), sans média.

## Fiches des membres

GET /api/members/{id} retourne id, username, age, gender, country, bio, photoUrl,
friend et online. Jamais de nom réel, d’adresse, de téléphone ni de date de naissance.
Visible uniquement par une personne en relation : partenaire de l’appel en cours,
personne déjà rencontrée, ami, invitation envoyée ou reçue, conversation existante.
Un blocage la masque dans les deux sens. Sinon 404.
photoUrl n’est fourni qu’au partenaire actif et aux amis. online n’est fourni
qu’aux amis, si le membre affiche sa présence, sinon null.
GET /api/members?ids=1,2,3 (50 au maximum) renvoie les fiches visibles dans l’ordre
demandé et omet les autres. À utiliser pour les listes d’amis, de conversations et
de rencontres, qui ne renvoient que des identifiants.

## Appel vidéo entre amis

Les deux titulaires doivent être actifs, avoir confirmé leur adresse, avoir
déclaré une date de naissance admissible et être amis. Les filtres de recherche
aléatoire ne s’appliquent pas à une invitation nominative.

1. POST /api/calls/{peer} renvoie id, caller, recipient et expiresAt. Une seule
   invitation par membre pendant 15 s avant réception. Une occupation donne 409.
2. Sur événement SSE call ou au retour de l’application, GET /api/calls
   consulte la sonnerie. À l’affichage, seul le destinataire confirme par PUT
   /api/calls/{invitation}/ringing. Le champ ringing passe à true et le délai à 45 s,
   sans prolongation en cas de répétition. Un 404 signifie qu’elle n’est plus disponible.
3. Le destinataire utilise POST /api/calls/{invitation}/accept. L’un ou
   l’autre peut utiliser DELETE /api/calls/{invitation} pour refuser ou annuler.
4. L’appelant consulte GET /api/calls/active, qui retourne 404 tant que la
   salle n’existe pas. Après acceptation les deux clients ouvrent /ws/video et
   envoient {"type":"ATTACH","room":"UUID"} avec la salle retournée. Attendre
   MATCHED avant OFFER. Ne pas utiliser JOIN pour consulter l’état d’un appel.
   La suite utilise SIGNAL, PING et LEAVE comme une rencontre aléatoire.
5. Les invitations et les appels actifs sont locaux à l’instance. Les alertes
   historiques ne prolongent pas la validité d’une sonnerie.
6. **Appel vocal (27/12/2026).** POST /api/calls/{peer}?voice=true crée une invitation
   vocale ; sans paramètre, l’appel reste vidéo (clients existants inchangés). Le champ
   booléen `voice` figure dans la sonnerie (POST, GET /api/calls, PUT ringing), dans la salle
   (POST accept, GET /api/calls/active) et dans MATCHED. Mêmes règles d’accès que la vidéo.
   Pendant l’appel, le signal privé `{"kind":"CAMERA","data":"on"|"off"}` annonce l’état de la
   caméra (autre valeur : 400 ; limité comme CAPTURE et TEXT). Aucun média ne passe par le serveur.

## Rotation pendant une rencontre

Avant expiresAt du JWT, envoyer sur la même connexion WSS
{"type":"REFRESH","refreshToken":"SECRET_DE_CETTE_SESSION"}. Garder une seule
rotation en cours. Remplacer atomiquement les deux secrets avec le champ tokens
de REFRESHED. Conserver la salle, la socket et le PeerConnection. Ne jamais
journaliser la trame ni la réponse. Le renouvellement HTTP en parallèle invalide
la socket. Une session expirée ou révoquée impose une nouvelle connexion.

## Photos, messages vocaux et cadeaux

- PUT /api/photo remplace la photo personnelle via multipart, champ file.
  GET /api/photo/{owner} renvoie le JPEG au titulaire, à ses amis et au partenaire
  vidéo actif. DELETE /api/photo la supprime. Ne pas renseigner d’URL externe
  dans le profil. Images JPEG ou PNG, 16 mégapixels maximum, chaque côté limité
  à 8192 pixels. Réencodage JPEG sans métadonnées, côté long limité à 1600 pixels.
- POST /api/messages/{peer}/media avec file et kind=PHOTO, VOICE ou GIF retourne
  201 et un message dont body est le chemin GET /api/media/{id}. Lecture avec
  JWT réservée aux deux participants. Limite de 6 Mio par fichier, 413 au-delà
  et 415 si le contenu ne correspond pas. Vocal WAV PCM mono 16 bits little-endian,
  8 à 48 kHz, en-tête standard de 44 octets, sans bloc supplémentaire, 60 s maximum.
  GIF (animé ou non) : conservé tel quel et servi en image/gif après décodage de
  chaque image, 1024 px de côté, 300 images et 120 millions de pixels cumulés au maximum.
- Photo à vue unique (25 décembre 2026) : POST /api/messages/{peer}/media avec
  kind=ONCE et un JPEG/PNG (réencodé comme PHOTO). Le message a body vide pour
  les deux participants et un champ once = READY, OPENED ou EXPIRED (null pour
  les autres types). GET /api/media/{id} répond 404 pour ce média, même au
  destinataire. POST /api/messages/{peer}/{id}/open (destinataire, contact
  réciproque) renvoie le JPEG avec Cache-Control: no-store et marque le message
  lu et ouvert ; l'expéditeur reçoit un rafraîchissement « history ». Une
  nouvelle ouverture reste possible 60 s (coupure réseau), puis 410 et le média
  est effacé. 404 pour l'expéditeur ou un message invisible, 403 hors contact.
  Non ouverte, la photo expire après 7 jours : tâche toutes les 60 s qui efface
  le média (EXPIRED, 410). Le retrait pour tous efface aussi le média.
- GET /api/gifts fournit les prix et les liens GET /api/gifts/{id}.svg, triés par prix :
  rose 5, star, kiss 15, fire 20, heart, diamond 50, crown 100, rocket 200 jetons.
  POST /api/messages/{peer}/gifts?gift=star exige Idempotency-Key UUID. Un
  transfert et le message GIFT partagent la transaction. Réutiliser la clé
  seulement pour la même opération. body désigne l’animation. Par défaut star
  transfère 10 jetons et heart 25, réglables par MATCHO_GIFT_STAR et
  MATCHO_GIFT_HEART. Aucun achat en argent réel. Utiliser un lecteur SVG
  compatible SMIL ou une animation native équivalente dans le client.

## Alertes internes et synchronisation sans Firebase

GET /api/messages/events utilise le flux SSE du compte. Les événements message,
friend, match, call, history, reaction et translation invitent le client à recharger la ressource concernée.
À chaque ouverture ou reconnexion, charger GET /api/notifications. La réponse
contient unread et items, 50 alertes récentes au plus. Utiliser ?before= avec le
plus petit identifiant reçu pour remonter. PUT /api/notifications/read?through=123
marque les alertes jusqu’à cette borne sans modifier la lecture des conversations.
Le réglage notifications=false interrompt les nouvelles alertes persistées ; les signaux
SSE de synchronisation (boîte, amis, sonnerie) continuent d'être envoyés. Le réveil du
téléphone quand l’application est arrêtée passe par FCM (section « Notifications appli fermée »).

## Traduction locale facultative

Désactivée par défaut. Sur le serveur Spring, vérifier que le processus qui
écoute sur 127.0.0.1:5000 est bien LibreTranslate avec les modèles requis.
Définir MATCHO_TRANSLATION_ENABLED=true uniquement après cette vérification.
Le serveur interroge GET /languages sans texte avant la traduction. Il autorise
uniquement POST http://127.0.0.1:5000/translate, sans proxy ni redirection.
Aucun autre service de traduction ne prend le relais.

Les deux participants doivent activer translation et choisir language avant
l’envoi. Seuls les nouveaux messages privés TEXT sont éligibles. La requête
contient le texte, source=auto, target et format=text sans identité. GET
/api/messages/{peer} conserve body et ajoute translation et language pour le
destinataire. Si le service local est indisponible, seul l’original reste lisible.
Désactiver l’option empêche les nouveaux traitements sans effacer les anciens.

## Persistance et déploiement

Prévoir member_preferences, member_blocks, encounters, private_media et
member_notices, ainsi que kind, gift_reference (unique), translated_body et
target_language dans direct_messages. Vérifier les migrations et la taille
maximale des paquets MySQL sur une copie de la base réelle. Les médias privés
sont des BLOB en base. Les pièces jointes restent dans l’historique de leurs
deux participants. Définir une politique de conservation avant mise en production.

Le lien compte/profil est porté uniquement par profiles.user_id (unique). Sur une base
créée avant ce changement, exécuter une fois db/2026-12-16-profile-owner.sql après
sauvegarde : il supprime users.profile_id, dont la clé croisée bloquait la suppression
des comptes. L’inscription crée déjà le profil, donc POST /api/profiles répond 409
(utiliser PUT /api/profiles/{id}). Les statuts d’erreur 400, 404, 409, 429 et 503
arrivent tels quels au client. Seul 401 impose un renouvellement du JWT.

## Défi selfie

POST /api/selfie ouvre un défi pour le compte actif et remplace tout défi précédent.
POST /api/selfie/step reçoit la dernière réponse {nonce, gesture, index, done} après observation
locale du geste. Quatre gestes dans un ordre aléatoire, 90 secondes au total, 300 ms minimum
par étape. 409 si remplacé, déjà consommé ou hors ordre, 410 si expiré. Recommencer au début.
Aucune image ni mesure du visage ne transite. Le serveur contrôle les étapes déclarées par
le client. Un client modifié peut simuler les gestes. Ce badge ne prouve ni identité, ni âge,
ni correspondance de la photo, ni unicité de la personne.
Le champ selfiePassed de /api/me et des fiches membre est faux par défaut, y compris pour
les anciens comptes. Remplacer ou supprimer la photo invalide le défi et son résultat.
Sans défi réussi, 403 à l’envoi ou à la modification de messages, médias, cadeaux de discussion
et à l’accès vidéo. La lecture, le signalement, la suppression et le blocage restent disponibles.

### Option de comparaison locale
POST /api/selfie?compare=true nécessite une photo (412 sinon). Chaque réponse contient compare.
Le client consentant récupère ensuite sa photo par GET /api/photo/{id} privé. Il renseigne
matched=true uniquement au dernier geste et après comparaison locale réussie. Le serveur
n'accepte ce résultat que sur le défi correspondant et renvoie photoMatched sur les fiches.
Un changement de photo annule le défi et les deux badges. DELETE /api/selfie/photo (204)
retire uniquement le badge photo et interrompt le défi courant. Les anciennes réussites de
gestes ne donnent jamais ce badge. Aucun score, vecteur ou selfie n'est attendu. Un client
modifié peut déclarer une fausse correspondance. Ce statut ne garantit pas une identité.

## ID Matcho et recherche

GET /api/me donne au titulaire son matchoCode de 12 caractères aléatoires (A-Z sauf I et O,
chiffres 2 à 9). Il ne tient pas lieu de mot de passe. POST /api/contact-code accepte
`{"code":"ABCD2345EFGH"}` et renvoie uniquement username et relation (NONE, SENT,
INCOMING ou FRIEND). Un code partiel, inconnu, bloqué ou celui du titulaire renvoie 404.
POST /api/contact-code/invite accepte le même corps et crée une demande ordinaire (204).
Aucune recherche libre ni liste de comptes. Les routes de relations historiques conservent
leurs identifiants internes. La recherche et les invitations par code partagent un quota.

## Matching et galerie

Toutes les routes /api/cards sont authentifiées. GET /me sous ce préfixe fournit la carte
personnelle, les compteurs et les photos du titulaire. PUT /photos/{uuid} (multipart file)
ajoute un JPEG ou PNG réencodé, plafond de 6 photos. Réutiliser le même UUID en cas de
reprise. DELETE /photos/{uuid} retire la photo et ses cœurs. La dernière suppression masque
la carte. PUT /visibility?enabled=true ou false contrôle la publication, désactivée initialement.
La photo de profil privée et le code ne figurent jamais sur la carte. La publication montre
la bio, le pseudo, l’âge, le pays, la galerie et le style public choisi. Les visiteurs reçoivent uniquement un palier de J’aime (0, 10, 25, 50, 100) et jamais le total des favoris. Le titulaire garde ses comptes exacts.

GET /api/cards?saved=false&after=0 retourne items et next, avec les préférences des deux
membres. Les deux cartes doivent être publiées, les comptes actifs, majeurs déclarés, e-mail
et selfie validés. Blocages et signalements excluent la paire, y compris au chargement de
GET /api/cards/photos/{uuid}. saved=true donne les favoris accessibles même après un passage.
PUT /api/cards/{peer}/choice?action=LIKE|PASS|SAVE|PHOTO&enabled=true reçoit aussi photo
(UUID) pour PHOTO. SAVE et PHOTO sont réversibles avec enabled=false. Le LIKE réciproque
des profils ouvre une relation et déclenche les événements de match habituels. Réponse
`{matched,card}`. L’analyse de contenu sur Android avant envoi et affichage ne remplace pas
la modération du serveur, qui contrôle décodage, taille et accès.

### Photo de profil obligatoire
Les deux modes de POST /api/selfie exigent une photo de profil privée, contrôlée à
chaque étape (412 si absente). Les images de galerie ne comptent pas. La comparaison
biométrique reste soumise au consentement. Les anciens statuts sans photo sont
invalidés au démarrage. Changer ou retirer le portrait masque la carte sans vider la galerie.

## Mon univers — version locale du 24 décembre 2026

POST /api/astral avec le corps JSON {"op":"visit"} ouvre ou retrouve la journée UTC du titulaire authentifié. La réponse contient state, level, grade, serverTime en millisecondes et prices en cristaux. La première visite quotidienne est créditée une seule fois. À la suppression du compte, supprimer le registre, les compliments et les mouvements associés.

Les autres opérations reçoivent {"op":"care","value":"","revision":1} avec la révision de la dernière réponse. Un conflit ou changement de jour renvoie 409. Relire visit après une erreur de transport avant toute autre décision. Aucun montant ni identifiant de titulaire fourni par le client. Les modifications économiques utilisent une transaction et un verrou par utilisateur. La version 1 du barème sépare cristaux et portefeuille de coins.

- hatch, care, explore (pays), quiz et puzzle (code de réponse), exchange (échange dans les deux sens depuis minuit, 412 si absent). Les crédits pour puzzle et exchange ne sont pas cumulables.
- depart (pays) une fois par jour et claim après huit heures, selon le serveur. Les codes ordonnés sont JP, TN, FR, EG, IT, BR, IS, MA, CA, ES, KR et IN. Les deux questions utilisent le jour Unix et ce jour plus cinq, modulo douze.
- buy et equip prennent la référence de l’objet. Une valeur vide retire l’accessoire. Le serveur applique le prix et vérifie le solde et l’inventaire.
- name, sign (0 à 11), mode (0 horoscope ludique, 1 pensée, 2 silence), hidden, showPet, showBadge, visibility (1 autorise les paliers), intent et frame (-1 aucun, sinon indice de grade acquis de 0 à 7). Les booléens sont transmis sous forme de chaînes 0 ou 1. Le cadre et le compagnon sont privés par défaut.
- PUT /api/astral/compliments/{peer}?kind=kind|fun|respect|talk|culture|sun|remove remplace ou retire un avis entre contacts. Le premier envoi nécessite 20 messages de chaque côté. Par expéditeur et conversation, chaque nouvel envoi exige 60 minutes et 20 nouveaux messages de chacun depuis le précédent compliment de cet expéditeur. Le serveur renvoie 429 avec Retry-After en secondes pendant le délai et 412 si les échanges sont insuffisants. Seuls les textes, GIF, photos, vues uniques et vocaux comptent. Le retrait reste disponible et ne réinitialise rien. Une qualité inchangée ne crée pas de nouveau message. Aucun point attribué. Seule la distinction agrégée à partir de trois avis similaires peut devenir publique si le titulaire le souhaite.

Les signalements continuent d’exclure la paire. La date card_exclusion_lifted_at sur un enregistrement de modération ne lève que son exclusion de carte. Aucun effet sur le filtrage vidéo ou les autres signalements.

## Météo de la mascotte — 25 décembre 2026

`GET /api/weather?lat=48.86&lon=2.35` (membre connecté). Réponse :

```json
{ "zone": "48.9,2.4", "symbol": "rain", "temperature": 9.5, "wind": 4.0, "fetchedAt": 1798200000000, "expires": 1798207200000 }
```

- Source : MET Norway Locationforecast 2.0 « compact » (api.met.no), gratuite, sans compte, données CC BY 4.0. User-Agent réglable par `matcho.weather.agent` (aucune donnée de membre) ; désactivable par `matcho.weather.enabled=false` (réponse 503).
- La position est arrondie à 0,1° (≈10 km) dès réception. Une seule prévision par zone, partagée par tous les membres, gardée en mémoire et dans la table `weather_zones` (zone, symbole, température, vent, dates, `Last-Modified`), sans lien avec un compte. Coordonnées et identités ne sont ni enregistrées ni journalisées.
- Une requête vers MET Norway au plus par zone et par heure, jamais avant `Expires` ; revalidation par `If-Modified-Since` (304). Une seule requête à la fois par zone, 10 requêtes par seconde au plus pour tout le serveur, pause de 10 minutes si MET Norway répond 429 ou 403.
- Panne : la dernière prévision reste servie 3 heures, puis 503. Coordonnées invalides : 400. Sans compte : 401. Quota HTTP général appliqué.
- Le client classe `symbol`, `temperature` et `wind` lui-même (pluie, neige, chaud…). Il revient à MET Norway en direct si ce service ne répond pas.

### Galerie modérée — 25/12/2026

PUT /api/cards/photos/{id} renvoie 422 si sensible. Le propriétaire reçoit status par photo (APPROVED, PENDING, HIDDEN ou REJECTED). Le serveur reprend les anciennes images et les PENDING par lots de six chaque minute par défaut. Seules les photos APPROVED non signalées par le lecteur sont publiques.

POST /api/cards/photos/{id}/reports avec {"reason":"VIOLENCE"} retourne 204, répétitions comprises. Motifs NUDITY, VIOLENCE, HATE, SHOCKING, OTHER. Seuil matcho.moderation.reports-to-hide par défaut à 3 membres distincts depuis la dernière décision.

ADMIN uniquement. GET /api/admin/gallery?page=0 liste les signalements ouverts par pages de 50. GET /api/admin/gallery/{id} renvoie le JPEG signalé. PUT /api/admin/gallery/{id}?approve=true ou false clôt les signalements de la photo et la rétablit ou la refuse (204). Le masquage individuel persiste.

## 25/12/2026 — Réponses et budget média
POST texte et multipart média acceptent l’en-tête facultatif `Reply-To` (ID numérique visible de la même conversation). Les réponses JSON incluent `replyTo` et `expiresAt` facultatifs. Ne jamais recopier le contenu dans la citation. Conserver la même référence et la même clé d’idempotence lors d’une reprise. Déployer le serveur avant le client.

Les nouveaux TEXT, PHOTO, ONCE, GIF et VOICE expirent 24 h après acceptation. Les anciens messages gardent expires_at nul. Les cadeaux ne sont pas concernés. Restriction des lectures puis purge transactionnelle par lots de 500 toutes les 5 s. L’expiration ne garantit aucune suppression dans les sauvegardes ni récupération immédiate de place physique. Prévoir une politique distincte de rétention des sauvegardes.

Limites glissantes par titulaire, tous destinataires confondus. Dix PHOTO/ONCE/GIF sur 24 h et trois par minute, vingt VOICE de 60 s au plus, trois avatars, six ajouts initiaux et cinq remplacements de galerie. Maximum cumulé de 10 000 000 octets après traitement sur 24 h. JPEG limité à 300 000 octets, WAV PCM et GIF conservés. Une suppression n’annule pas une consommation. HTTP 422 pour quota individuel, 507 pour capacité globale ou réserve disque. Ne pas bloquer les textes.

Paramètres en octets, à mettre dans la configuration locale du serveur. `matcho.storage.max-bytes=5000000000` limite les charges binaires de private_media et gallery_photos. `matcho.storage.min-free=2000000000` réserve de l’espace sur `matcho.storage.volume=.`, à faire pointer vers le volume réel des données si MySQL est local. Si la base est distante, superviser aussi son stockage séparément. Le compteur conservateur recompte à l’approche du plafond, après au moins une minute. Tous les écrivains doivent utiliser cette version. Tester la migration sur copie MySQL avant le déploiement.

## 26/12/2026 — Distance, « en train d'écrire » et notifications appli fermée

### Distance dans Matching
- `GET /api/cards/place` → `{"located":bool,"radius":int}`. Rayon par défaut 50 km.
- `PUT /api/cards/place?lat=..&lon=..` : position approximative, arrondie à 0,01° (environ 1 km) dès réception
  (le client arrondit aussi). Table `member_places`, séparée du compte. 400 hors bornes. Une position de plus de
  30 jours n'est plus utilisée.
- `DELETE /api/cards/place` : oubli de la position (permission retirée), le rayon est conservé.
- `PUT /api/cards/radius?km=5..200`.
- `GET /api/cards` : si le titulaire a une position récente, la découverte ne garde que les cartes situées dans
  son rayon (boîte englobante en base, puis distance orthodromique). Les membres sans position n'y figurent pas.
  Les favoris (`saved=true`) ne sont pas filtrés. Sans position du titulaire, le filtre par pays seul s'applique.
- Champ `distance` des cartes : km entiers, minimum 2 (« moins de 2 km »), par pas de 5 au-delà de 20 km ;
  `null` si l'une des deux positions est inconnue. La position elle-même n'est jamais publiée.

### « En train d'écrire »
- `POST /api/messages/{peer}/typing` → 204 ; 403 sans droit de discussion réciproque. Ignoré (204) si
  l'auteur masque sa présence (`showPresence=false`), en cas de blocage, ou à moins de 2 s du signal précédent.
- Le destinataire reçoit l'événement SSE `typing` avec en donnée l'identifiant de l'auteur (jamais le texte),
  relayé entre serveurs par RabbitMQ. Rien n'est enregistré. Le client efface l'indicateur 6 s après le
  dernier signal ou à l'arrivée d'un message.

### Notifications appli fermée (FCM)
- `PUT /api/push/token` `{"token":"..."}` → 204 : enregistre l'appareil (5 par compte, le plus ancien oublié ;
  un jeton déjà connu est réattribué au compte connecté). `DELETE /api/push/token` (même corps) : par son titulaire.
- Les événements `message`, `call`, `friend`, `match`, `reaction` et `capture` déclenchent un message FCM HTTP v1
  de priorité haute dont la seule donnée est `t=<type>` (ni texte, ni nom, ni identifiant). Durée de vie
  FCM : 30 s pour un appel, 1 h pour réaction/capture, 24 h sinon. Rien si `notifications=false`.
  `typing` ne réveille jamais l'appareil.
- Envoi asynchrone (file de 1024, 2 fils, délais 5 s connexion / 10 s requête). Les jetons refusés par FCM
  (404, UNREGISTERED, INVALID_ARGUMENT) sont supprimés. Compteurs `matcho.push.sent|failed|expired|dropped`.
- Activation : `matcho.push.credentials=/chemin/compte-de-service.json` dans `.matcho-local/matcho.properties`
  (fichier de clé du compte de service Firebase, hors Git). Sans ce réglage, les jetons sont acceptés mais
  aucun message n'est envoyé. Aucune dépendance ajoutée : jeton OAuth signé avec jjwt, client HTTP du JDK.

## 27/12/2026 — Connexion avec Google

`POST /api/auth/google` (publique). Corps : `{"idToken": "...", "profile": {...}}`, `profile` facultatif.

- Le jeton d'identité Google (Credential Manager côté Android) est vérifié **localement** par `GoogleIdTokens` : signature RS256 avec une clé publiée par Google (`GoogleKeys`, JWKS `https://www.googleapis.com/oauth2/v3/certs` mis en cache selon Cache-Control, délai 5 s, au plus un rechargement par minute sur clé inconnue), émetteur `accounts.google.com`, audience = `matcho.google.client-id` (client OAuth « Web » du projet Firebase), expiration (marge 60 s), `email_verified` vrai. Aucune donnée n'est envoyée à Google.
- Compte lié (`users.google_subject` = claim `sub`, unique, jamais exposé) : 200 avec les jetons Matcho habituels (`jwt`, `refreshToken`, ...).
- Sinon, adresse identique sans tenir compte de la casse : **liaison automatique** (choix du 27/12/2026), adresse marquée confirmée, mot de passe inchangé, 200. Adresse déjà liée à un autre `sub` : 409.
- Sinon, sans `profile` : 202 `{email, firstName, lastName}` (suggestions de Google), rien n'est créé.
- Avec `profile` `{username, gender, dateOfBirth, country, firstName, lastName}` : création du compte (adresse du jeton, confirmée ; pas de téléphone ; mot de passe aléatoire jamais transmis, « Mot de passe oublié » permet d'en choisir un), quota REGISTER par IP, 200. Pseudo pris : 409. Champ invalide ou date absente/future : 400. Mêmes règles d'âge qu'à l'inscription classique (vidéo et Matching à 18 ans).
- Comptes ADMIN (mot de passe + code e-mail) et comptes non actifs : 403, liaison annulée.
- Quota LOGIN par compte ; pas de quota par IP sur la connexion (IP partagées par les opérateurs).
- `matcho.google.client-id` absent : 503 (route désactivée, les autres connexions fonctionnent).
- Tests : `GoogleAuthTest` (jetons signés par une clé de test, aucun appel à Google) ; `BackendTest.accessPolicyForEveryRoute` inclut la route.

## 28 décembre 2026 — Instants animés

Le serveur local a été adapté et redémarré avec accord. Le champ joinedOn de /api/me donne la date de création du compte au seul titulaire. Une fiche membre peut inclure pet (0 à 11) si le lecteur est ami et si le propriétaire a activé shareWithFriends avec /api/astral. Ce choix vaut faux par défaut et reste indépendant de publicPet et de la carte de rencontre. La désactivation remet friend_pet à null.

Les messages directs confirmés exposent moment, masque facultatif combinant 1 pour le premier échange, 2 pour le centième et 4 pour le premier vocal. Un retrait masque ce champ. Outbox renseigne le compteur après dédoublonnage dans la transaction commune aux deux sens. ComplimentProgress utilise la ligne de la paire triée. exchanges plafonne à 100 et voice_seen demeure indépendant des compliments. La reprise utilise les messages encore disponibles et le minimum connu du compteur de compliments. Les anciens échanges déjà effacés ne sont pas tous récupérables.

Changements dans Journey, AstralController, MemberController, Members, DirectMessage, Outbox, ComplimentProgress et BackendTest. Tests Gradle hors ligne réussis (246 réussites, 2 ignorés). Vérifications synthétiques de lecture des deux côtés, de la visibilité de la mascotte, du premier vocal et du seuil de 100 préparé en base. Démarrage sur le port 8081, réponse 401 hors connexion, sans erreur de schéma relevée. Reste à valider sur deux comptes réels.

## 28 décembre 2026 — Compagnons entre amis

Le choix shareWithFriends est activé à la première visite pour les nouveaux comptes uniquement grâce au marqueur nullable companionDefault de User. Un ancien compte sans état conserve le défaut privé. Le premier choix explicite ferme explainSharing. Le réglage petGestures est indépendant du partage. La désactivation des gestes ne retire pas le compagnon.

POST /api/astral/gestures/{peer}/{action} accepte hug, rose, tease, miss, coffee et tickle. La route exige deux amis autorisés qui partagent leur compagnon et acceptent les gestes. Retour 204 après acceptation, 400 pour une action inconnue, 403 sans accès, 429 pendant les 15 secondes qui suivent un geste du même expéditeur. Aucun débit, aucun message direct, aucune notification mobile. Le signal SSE pet-{action} contient uniquement le numéro de l’expéditeur. Le signal est émis après validation de la transaction et ne fournit aucun accusé de présence. Seule la date du dernier envoi est conservée pour la limite. Le relais optionnel accepte les six noms.

Depuis le 28/12/2026, la même route accepte aussi les invitations de jeu play-{jeu}-{graine}, jeu parmi ball, pong, rope, rps, bubbles, frisbee, snow, hide, cake, stars et mirror, graine entière de 0 à 999 sans zéro initial. Mêmes contrôles et même limite de 15 secondes que les gestes. Le signal SSE pet-play-{jeu}-{graine} contient le numéro de l'expéditeur ; la graine fixe l'issue de la partie, identique sur les deux écrans. Le relais accepte ces noms (PetGestures.isGame). Le chifoumi n'utilise plus play-rps : chaque joueur envoie move-rps-{0 pierre|1 feuille|2 ciseaux} sur la même route. Le premier coup reste secret dans astral_accounts (round_peer, round_game, round_move, round_at) et l'ami reçoit seulement pet-round-rps. Le second coup, dans les 30 s, révèle les deux mains : chacun reçoit pet-done-rps-{ma main}-{sa main}, puis la manche est effacée. Ouvrir une manche compte comme un geste (15 s), répondre n'est pas limité, rejouer pendant l'attente renvoie 409. Depuis le 28/12/2026 (soir), sept duels : rps (3 coups), penalty (3 couloirs, le lanceur tire), candy (2 mains, le lanceur cache), hide (3 cachettes, le lanceur se cache), snow (3 couloirs, le lanceur lance), wave (coup = question × 2 + réponse, 30 questions ; l'invitation pet-round-wave-{question} transmet la question, une réponse à une autre question renvoie 400) et arm (nombre de tapes en 5 s, 0 à 99). La révélation devient pet-done-{jeu}-{mon coup}-{son coup}-{1 si j'ai lancé, sinon 0}. play-rps est retiré des invitations animées.

User, AstralController, Journey, PetGestures, InboxEvents, InboxRelay et BackendTest modifiés. Redémarrage local sur 8081. Gradle hors ligne avec H2 et MockMvc, 249 tests réussis, deux ignorés. Vérification du refus, de la limitation et de la remise de rose et câlin sur deux flux distincts. Aucune session de production utilisée. Reste à tester sur deux appareils connectés et avec plusieurs instances.

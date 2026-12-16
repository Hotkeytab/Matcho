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
les demandes de code retournent 503. Configurer la base avant déploiement avec
login_sessions, users.email_verified, le rôle USER et les index métier.
Vérifier sur une copie de MySQL avant de migrer. L’environnement de test utilise H2.

## Authentification et sessions

- POST /api/users/register reçoit username, password (12 caractères minimum,
  72 octets maximum), email, gender, firstName, lastName, phoneNumber et
  dateOfBirth ISO optionnelle. Aucun rôle ni solde fourni n’est accepté.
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
bloque la paire hors appel (204). GET /api/admin/reports?page=0 liste les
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

Utiliser le JWT du compte actif. Une invitation doit être acceptée. La route
historique PUT /api/users/{userId}/addFriend/{friendId} crée une demande et ne
remplace pas la décision du destinataire. Un signalement de rencontre ou
le retrait du contact empêche les nouveaux envois dans les deux sens.
Chaque participant conserve son historique. Les messages TEXT des appels restent
éphémères et ne sont pas copiés ici.

- POST /api/messages/{peer} avec `{"body":"Bonjour"}` renvoie le message créé (201).
  Texte brut de 1 à 2 000 caractères. L’expéditeur est déduit du JWT.
- GET /api/messages?page=0 renvoie 50 conversations par page, par ordre d’activité,
  avec peer, lastId et unread.
- GET /api/messages/{peer} renvoie les 50 derniers messages du plus récent au plus ancien.
  Pour remonter, ajouter ?before= avec le plus petit identifiant reçu.
- PUT /api/messages/{peer}/read?through=123 marque uniquement les messages reçus
  jusqu’à l’identifiant affiché inclus et renvoie le nombre de modifications.
- GET /api/messages/events ouvre un flux SSE authentifié (5 par compte au maximum).
  Recharger la boîte sur ready et message. Reconnecter à la fermeture (60 secondes
  maximum par connexion). Les signaux SSE sont locaux à l’instance et sans contenu.
  Voir la synchronisation des alertes persistées ci-dessous.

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
  Le signalement est indépendant et conserve son effet d’exclusion.
- GET /api/encounters?page=0&favorites=false&likes=false renvoie 50 rencontres
  maximum par page, par ordre décroissant. Les filtres vrais sont cumulatifs.
- PATCH /api/encounters/{room} avec {"liked":true,"favorite":true} modifie les
  seuls champs présents. Le favori et le like restent privés : l’autre membre
  n’est pas prévenu d’un like non réciproque. Si les deux membres s’aiment après
  une rencontre, c’est un match : amitié créée dans les deux sens, alerte MATCH
  (resourceId = l’autre membre) et événement SSE match pour les deux. Ils peuvent
  alors s’écrire et s’appeler. Chaque entrée contient room, peer, startedAt, direct,
  liked, favorite et friend (vrai si l’amitié est réciproque), sans média.

## Fiches des membres

GET /api/members/{id} retourne id, username, age, gender, country, bio, photoUrl,
friend et online. Jamais de nom réel, d’adresse, de téléphone ni de date de naissance.
Visible uniquement par une personne en relation : partenaire de l’appel en cours,
personne déjà rencontrée, ami, invitation envoyée ou reçue, conversation existante.
Un blocage ou un signalement la masque dans les deux sens. Sinon 404.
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
   invitation par membre pendant 45 s. Une occupation donne 409.
2. Sur événement SSE call ou au retour de l’application, GET /api/calls
   consulte la sonnerie. Un 404 signifie qu’elle n’est plus disponible.
3. Le destinataire utilise POST /api/calls/{invitation}/accept. L’un ou
   l’autre peut utiliser DELETE /api/calls/{invitation} pour refuser ou annuler.
4. L’appelant consulte GET /api/calls/active, qui retourne 404 tant que la
   salle n’existe pas. Après acceptation les deux clients ouvrent /ws/video et
   envoient {"type":"ATTACH","room":"UUID"} avec la salle retournée. Attendre
   MATCHED avant OFFER. Ne pas utiliser JOIN pour consulter l’état d’un appel.
   La suite utilise SIGNAL, PING et LEAVE comme une rencontre aléatoire.
5. Les invitations et les appels actifs sont locaux à l’instance. Les alertes
   historiques ne prolongent pas la validité d’une sonnerie.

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
- POST /api/messages/{peer}/media avec file et kind=PHOTO ou VOICE retourne
  201 et un message dont body est le chemin GET /api/media/{id}. Lecture avec
  JWT réservée aux deux participants. Limite de 6 Mio par fichier, 413 au-delà
  et 415 si le contenu ne correspond pas. Vocal WAV PCM mono 16 bits little-endian,
  8 à 48 kHz, en-tête standard de 44 octets, sans bloc supplémentaire, 60 s maximum.
- GET /api/gifts fournit les prix et les liens GET /api/gifts/{id}.svg.
  POST /api/messages/{peer}/gifts?gift=star exige Idempotency-Key UUID. Un
  transfert et le message GIFT partagent la transaction. Réutiliser la clé
  seulement pour la même opération. body désigne l’animation. Par défaut star
  transfère 10 jetons et heart 25, réglables par MATCHO_GIFT_STAR et
  MATCHO_GIFT_HEART. Aucun achat en argent réel. Utiliser un lecteur SVG
  compatible SMIL ou une animation native équivalente dans le client.

## Alertes internes et synchronisation sans Firebase

GET /api/messages/events utilise le flux SSE du compte. Les événements message,
friend, match, call et translation invitent le client à recharger la ressource concernée.
À chaque ouverture ou reconnexion, charger GET /api/notifications. La réponse
contient unread et items, 50 alertes récentes au plus. Utiliser ?before= avec le
plus petit identifiant reçu pour remonter. PUT /api/notifications/read?through=123
marque les alertes jusqu’à cette borne sans modifier la lecture des conversations.
Le réglage notifications=false interrompt les nouvelles alertes. Aucun réveil
du téléphone quand l’application est suspendue ou arrêtée.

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

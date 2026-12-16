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
  jwt, refreshToken, sessionId, expiresAt, userName et rolename.
- POST /api/auth/refresh reçoit refreshToken. Conserver atomiquement la nouvelle
  paire côté client, un seul renouvellement simultané. JWT_SECONDS vaut 900
  par défaut. MATCHO_REFRESH_DAYS vaut 30 à partir de la connexion initiale.
  La rotation invalide la génération précédente et ferme les flux associés.
  Reconnecter les sockets et flux SSE. Une rencontre en cours peut être interrompue.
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
   MATCHED contient match.room, match.peer et match.initiator. Attendre MATCHED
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

Utiliser le JWT du compte actif. Les deux personnes doivent s’ajouter mutuellement
avec PUT /api/users/{userId}/addFriend/{friendId}. Un signalement de rencontre ou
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
  Recharger la liste sur ready et message. Reconnecter à la fermeture (60 secondes
  maximum par connexion). Les notifications sont locales à l’instance et sans contenu.
  Hors connexion, synchroniser par GET au retour dans l’application.

Prévoir la table direct_messages et ses deux index en migration MySQL avant déploiement.

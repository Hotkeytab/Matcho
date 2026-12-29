# Matcho — règles de l’application et décisions produit

Version du 28 décembre 2026 · Référence pour le développement Android et le serveur Matcho

## 28 décembre 2026 — Instants animés

**Gestes entre amis.** Dans le chat partagé, compagnon personnel à droite et ami à gauche au départ. Les deux sont déplaçables et se font discrets pendant la lecture. Toucher ouvre le menu. Glisser, caresser, chatouiller, secouer et déposer un emoji n’envoient rien. Les gestes directs sont gratuits. Seul un choix explicite de câlin, rose, taquinerie, manque, café ou chatouilles transmet un signal, sans message enregistré, sans notification hors ligne et sans accusé de présence. Le destinataire doit avoir la même discussion ouverte et non muette. Choix de réalisation pour l’essai, un geste par expéditeur toutes les 15 secondes, retrouvailles après trois jours. Les douze signes ont chacun une réaction de repos. Les duos, y compris ceux des cadeaux et compliments, restent dans le chat. Le module vidéo aléatoire demeure inchangé.

**Mascotte de l'ami et jeux à deux (confirmé le 28/12/2026, remplace sur ces points le paragraphe ci-dessus).** La mascotte de l'ami ne reçoit plus de gestes locaux : ni chatouilles, caresse, appui long, secousse, collision ni emoji déposé. Depuis le 28/12/2026 (confirmé), elle ne réagit plus du tout au toucher ni au glissement et reste à sa place ; le menu des gestes à distance, cadeaux et jeux s'ouvre en touchant ma mascotte. Ma mascotte garde tous ses gestes. Le menu propose onze petits jeux : ballon, ping-pong, tir à la corde, chifoumi, bulles, frisbee, boules de neige (décembre à février), cache-cache, gâteau, étoiles filantes (19 h à 6 h) et danse miroir. Avec les gestes à distance actifs, « Jouer ensemble » envoie une invitation (même limite de 15 s) et la même partie, avec la même issue, se joue sur les deux écrans si l'ami a la discussion ouverte. Sinon « Jouer ici » joue la partie en local. Hors menu, trois jeux sont tirés au sort par visite, en local, sans répéter le précédent ; le jeu préféré de chacun des deux signes sort trois fois plus souvent. Le nom choisi pour la mascotte de l'utilisateur, la date et les messages restent hors des invitations. **Chifoumi choisi par les joueurs (confirmé le 28/12/2026).** Plus de tirage au sort : chacun choisit pierre, feuille ou ciseaux. En partage actif, le premier choix reste secret sur le serveur jusqu'au choix de l'ami (30 s au plus), puis les deux écrans révèlent les mêmes mains ; égalité possible. Sans partage, l'ami est remplacé par un choix au hasard, en local. Le chifoumi ne sort plus dans les jeux automatiques. **Duels jouables (confirmé le 28/12/2026).** Sept duels légers où les membres jouent à travers leurs compagnons, avec choix secret et révélation simultanée : chifoumi, tir au but (le lanceur tire, l'autre plonge : en haut, au milieu, en bas), devine la main (bonbon caché dans la main gauche ou droite), cache-cache (bulle, cœur ou cadeau), boules de neige (couloir visé contre couloir d'esquive), même longueur d'onde (30 questions « ceci ou cela » en trois langues, câlin et cœurs si les réponses concordent, aucune réponse enregistrée) et bras de fer (le plus de tapes en 5 s). Celui qui lance tient le premier rôle ; pour inverser, l'autre relance depuis le menu. Dans le menu, cache-cache et boules de neige ouvrent la version jouée ; leurs versions animées restent dans les scènes automatiques. Sans partage, l'ami est remplacé par un choix au hasard, visible seulement sur l'appareil.

**Demande confirmée.** Enrichir les scènes et dialogues, montrer les vrais compagnons partagés, conserver le cap des 100 messages malgré l’expiration et fêter la date de création du compte. Adaptation et redémarrage du serveur local autorisés.

**Duo permanent confirmé le 28/12/2026.** Les comptes créés après le déploiement activent le partage entre amis par défaut, avec information au premier usage et possibilité de refuser. Les anciens comptes gardent leur choix, y compris les comptes sans compagnon, pour lesquels le partage reste coupé. Profil → Mon compagnon propose « Instants animés » (local), « Partager mon compagnon avec mes amis » et « Gestes à distance entre amis » (serveur). Le partage du signe choisi reste distinct de la carte publique. Dans le chat, les deux doivent accepter le partage. La fiche de l’ami est relue au premier plan toutes les 30 secondes tant que le duo est activé. Si la lecture échoue, le duo disparaît. Ni nom privé de la mascotte ni date de création ne sont envoyés à l’ami. La désactivation locale des animations ne modifie pas le choix de partage. Pas de retour du module de voyages.

Les messages confirmés de texte, photo, GIF, vocal ou vue unique comptent dans les deux sens. Le premier, le centième et le premier vocal déclenchent de brèves scènes. Les cadeaux et compliments gardent leur priorité et leurs propres règles. Pour les deux réactions spéciales, comparaison locale à un cœur seul ou trois visages de rire uniquement, sans analyse du texte libre, du brouillon ou des médias. La coécriture utilise les signaux de frappe. Le ballon et la sieste des deux compagnons sont des effets locaux, sans indiquer la présence de l’autre personne.

Les cartes temporaires sur les onglets permettent de consulter les demandes, de différer ou d’ouvrir une discussion, sans envoi automatique. La confirmation d’amitié attend le serveur. Les dates personnelles restent locales. Les fêtes lunaires suivent le calendrier du téléphone et peuvent différer des dates locales observées. La reconnexion indique le retour du réseau du téléphone, sans garantie de disponibilité du serveur. Aucun service externe ni nouvelle dépendance.

**Logo et démarrage (27/12/2026).** Le logo fourni par l’utilisateur associe le W, la bulle, le clin d’œil et le nom winek. Adaptation à la palette Corail Romance avec framboise et orange, fond crème et lettrage prune en clair, fond prune et lettrage ivoire en sombre. La version monochrome du lanceur conserve le symbole seul.

**Nom commercial (confirmé le 27/12/2026) : Winek.** « Matcho » était un nom de test. Tous les textes visibles disent Winek (logo texte « winek »), identifiant Play définitif `com.winek.app`. Le code, le serveur et ce référentiel gardent provisoirement « Matcho » comme nom interne.

Ce document décrit l’expérience voulue, les règles existantes et les choix encore ouverts. La [passation technique](PASSATION.md) décrit le travail effectué et l’environnement local. Les deux documents se complètent. Si le code contredit la cible, signaler l’écart avant de le corriger dans une demande qui le concerne.

**Lire les statuts avant toute intervention.**

| Statut | Sens pour le prochain agent |
|---|---|
| Existant | Comportement relevé dans le projet ou sa documentation. Recontrôler le code du parcours avant de le modifier. |
| Décidé | Direction exprimée ou acceptée par le propriétaire. L’implémentation peut rester à faire. |
| Proposition | Exemple de conception ou de chiffrage issu des échanges. Sert à simuler et à discuter. |
| À trancher | Choix encore ouvert ou contradiction entre deux versions de l’idée. |
| Plus tard | Piste conservée pour mémoire. Attendre une demande explicite. |

Ce document ne lance aucun chantier. Pour chaque évolution, noter ici les décisions produit datées et dans la passation les fichiers, tests, résultats et limites. Ne jamais y copier de secrets, de données de comptes ou de motifs de signalements individuels.

## Sommaire

1. [Vision et arbitrages](#vision)
2. [Parcours et sécurité](#parcours)
3. [Profil, popularité et confidentialité](#profil)
4. [Compagnon céleste](#compagnon)
5. [Niveaux et comptabilité](#progression)
6. [Missions, voyages et collections](#missions)
7. [Premium et consentement](#premium)
8. [Scénarios de validation](#validation)
9. [Décisions ouvertes et reprise](#reprise)

<a id="vision"></a>
## 1. Vision et arbitrages

**Décidé.** Matcho est une application de rencontres internationales. Le globe reste l’entrée emblématique. Le Matching par cartes complète les rencontres vidéo. Un membre doit pouvoir commencer sans apprendre les règles d’un jeu. L’intérêt de revenir peut venir d’une relation, d’un compagnon, d’un voyage ou d’une collection, même sans nouveau match.

- Dans Amis (confirmé le 27/12/2026), seule la barre de sélection reprend la maquette 2 « Coucher de soleil ». Capsule flottante, icône active sur un disque en relief avec le même dégradé que la sélection de la barre du bas, sans image de fond. Conserver le titre, la recherche et le badge des demandes.
- Conserver les cinq destinations principales, Rencontrer, Matching, Messages, Amis et Profil. Donner accès à la progression par le compagnon, sans charger la barre de navigation.
- Priorité au consentement, à la sécurité et au confort, en particulier face aux comportements sexuels non sollicités en vidéo. Quitter, bloquer, signaler ou faire une pause ne doit jamais coûter d’XP ni de monnaie.
- Préserver l’identité visuelle de Matcho. **Confirmé le 26/12/2026 : palette « Corail Romance »** (framboise → orange brûlé, crème, prune, rose poudré), appliquée à tous les écrans, en clair et en sombre ; elle remplace l’ancienne palette indigo, océan et menthe. Discussion au design « Encoche · crème sur blanc ». Contours lisibles, relief léger, animations expressives, contrastes AA. Éviter un rendu trop gris. Voir [le guide de design](DESIGN_MATCHO.md).
- Une animation accompagne une action et reste secondaire devant le visage, les textes et les commandes. Conserver des libellés accessibles, une alternative au geste et un mode à mouvement réduit.
- Les références aux applications de rencontre, aux mondes virtuels et aux jeux servent à comprendre des mécanismes. Créer une identité, des personnages et des illustrations originaux.

### Ne pas confondre les systèmes

| Système | Ce qui le fait évoluer | Ce que le membre obtient |
|---|---|---|
| Grade | Temps depuis la création du compte | Choix de cadres et de finitions |
| Niveau | XP obtenus par des activités validées | Évolutions du compagnon et personnalisations |
| Popularité | J’aime reçus sur le profil | Indication sociale limitée et facultative |
| Succès | Objectifs distincts accomplis une fois | Souvenirs, titres privés, objets |
| Cristaux, proposés | Activités gratuites | Pouvoir d’achat cosmétique |
| Coins, appelés aussi jetons | Solde du portefeuille existant | Cadeaux et futurs services autorisés |
| Premium | Abonnement éventuel | Quotas et confort supplémentaires |

**Décidé.** Le paiement ne donne ni ancienneté, ni multiplicateur d’XP, ni J’aime, ni compliment, ni badge de vérification. La popularité ne doit pas accélérer l’évolution du compagnon. Un membre qui vient d’arriver peut être populaire. Un membre ancien peut rester discret.

<a id="parcours"></a>
## 2. Parcours et sécurité

### 2.1 Compte, recherche et vérification

**Existant.** Inscription, connexion, validation de l’e-mail, récupération du mot de passe, gestion des appareils et des comptes bloqués. La date de naissance déclarée sert à déterminer l’âge. Ne pas l’afficher publiquement. Les rencontres sont réservées aux comptes actifs satisfaisant les contrôles d’âge adulte et de vérification.

- **Winek réservé aux 18 ans et plus (confirmé le 28/12/2026).** Inscription classique et Google refusées avant 18 ans révolus, dans l’appli et sur le serveur. Un compte existant sans date ou de moins de 18 ans ne voit qu’un écran « Winek est réservé aux 18 ans et plus » : déclarer sa date si elle manque (définitive), supprimer son compte ou se déconnecter. Le serveur refuse tout le social (messages, amis, cadeaux, gestes, appels, Matching, rencontres, présence, fiches) au compte non adulte et vers un membre non adulte. Il s’agit de l’âge déclaré : aucune vérification réelle de l’âge (voir [recours](RECOURS_AGE.md)). Le libellé de l’écran, l’absence de recours et le sort des données des amis d’un compte supprimé restent à confirmer.
- L’ID Matcho privé à partager contient 12 caractères aléatoires, lettres majuscules hors I et O et chiffres de 2 à 9. Il est copiable depuis le profil. Le code donne accès à une recherche exacte et à une invitation, sans annuaire, recherche partielle, recherche par nom ou numéro. Connaître ce code ne prouve pas l’identité et ne donne aucun droit de discussion.
- L’interface emploie « Vérification par selfie ». Un portrait de profil doit exister au début et à chaque étape. Une image de galerie ne le remplace pas. Sans portrait, proposer d’en ajouter un avant d’ouvrir la caméra.
- Quatre gestes aléatoires, 90 secondes au total et 300 ms minimum par étape selon le contrat actuel. Le serveur vérifie l’ordre, la validité et l’usage unique des étapes. En cas d’expiration, recommencer. Garder les gestes réalisables sans exiger une expression excessive.
- **Orientation confirmée le 27/12/2026.** Ajouter un contrôle complémentaire au selfie après validation du modèle et prévoir un recours privé par formulaire sur le futur site Winek. Aucun modèle validé, transfert de photo et site reportés. Les modalités de décision et de conservation restent des [propositions](RECOURS_AGE.md).
- La comparaison avec le portrait demande un consentement distinct. Elle s’effectue localement. Un selfie validé et une photo comparée sont deux statuts différents. Ne pas présenter ces badges comme une preuve d’identité, d’âge ou d’unicité. Ne pas transmettre de selfie, vecteur facial ou score à un prestataire.
- Remplacer ou retirer le portrait invalide la vérification, interrompt le parcours et masque la carte. La galerie est conservée. Retirer seulement le badge de comparaison est une action distincte.
- Lecture, suppression, blocage et signalement restent accessibles sans refaire le selfie. L’envoi, la modification de messages et la vidéo ont des contrôles supplémentaires. La dispense de selfie entre amis pour les appels privés a été évoquée, sans décision de l’activer.
- **Langues de l’interface (confirmées le 27/12/2026).** Public visé pour l’instant : la Tunisie. Trois langues seulement : français, arabe standard simple (écriture de droite à gauche, chiffres 0-9) et anglais. Par défaut, la langue du téléphone : français → français, arabe → arabe, anglais → anglais, toute autre langue → anglais (confirmé le 27/12/2026). Le menu « Langue » ne propose que ces trois langues, sans choix « Langue du téléphone » ; le membre peut la changer dans l’appli (bouton « Langue » à l’écran de connexion, ligne « Langue » dans Profil) ou dans les réglages Android. Pas de darija pour l’instant. Traduction par étapes : 1) connexion, inscription, Google, mot de passe oublié, tutoriel, navigation, Matching ; 2) discussions, amis, notifications ; 3) vidéo, profil, mascotte et le reste (trois étapes livrées le 27/12/2026). Les valeurs envoyées au serveur (motifs de signalement, intentions, clés de compliments) restent les mêmes ; seul le libellé affiché change. Les messages entre membres ne sont pas traduits par cette fonction.
- **Connexion avec Google (confirmée le 27/12/2026).** « Continuer avec Google » est le premier choix de l’écran de connexion, au-dessus du formulaire classique qui reste disponible. Le serveur Matcho vérifie le jeton Google ; aucun SDK Firebase Auth. Compte existant avec la même adresse : liaison automatique, le mot de passe reste valable. Nouveau membre : pseudo, prénom et nom (préremplis par Google, modifiables), genre, date de naissance et pays ; pas de mot de passe ni de code e-mail (adresse confirmée par Google), pas de téléphone. Mêmes règles d’âge. Administrateurs : mot de passe et code uniquement. Le bouton n’apparaît que lorsque Google est activé dans le projet Firebase.
- **À trancher.** Validation par SMS discutée. Aucun budget SMS approuvé. Ne pas la rendre obligatoire sur la base de cette discussion.

### 2.2 Trois chemins pour se connaître

| Parcours existant | Ce qui crée le lien | Ce qui ne le crée pas |
|---|---|---|
| Globe et vidéo | Deux cœurs réciproques pendant la rencontre | Voir le visage, passer au suivant, un cœur isolé |
| Matching | Deux J’aime réciproques sur les profils | Favori, cœur sur une photo, simple consultation |
| Recherche par ID | Invitation acceptée par l’autre personne | Code connu, demande envoyée ou en attente |

L’historique des rencontres permet de retrouver une personne déjà croisée sous réserve des exclusions. Il ne donne pas à lui seul accès aux messages. Après retrait d’amitié, le fil existant reste lisible selon les copies conservées. Masquer l’appel et « Retirer des amis », y compris dans un menu ouvert avec une ancienne fiche. Conserver « Bloquer » et « Signaler ».

### 2.3 Cartes, galerie et visibilité

**Confirmé le 25/12/2026.** Contrôle serveur des photos en complément du téléphone et signalement ciblé dans Matching. Seules les photos validées sont proposées aux autres membres. Un signalement masque la photo pour son auteur. Plusieurs membres distincts entraînent un masquage général en attente de modération. Le seuil initial de trois est configurable et reste à évaluer. La détection automatique de violence et de haine reste à étudier.

**Existant.** La publication est désactivée initialement. La galerie se gère directement dans Profil. Jusqu’à six images, la première visible sert de couverture. La dernière suppression masque la carte. Retirer une image retire ses J’aime. La galerie publique et le portrait privé restent séparés.

1. L’activation exige une carte admissible avec une galerie non vide. Confirmer l’état après réponse serveur. Afficher clairement « Matching activé » ou « Matching désactivé », avec interrupteur, icône et état en cours.
2. En cas de réponse perdue, relire la carte. En cas de seconde panne, indiquer que la visibilité reste inconnue et proposer d’actualiser. Réutiliser le même identifiant lors d’une reprise d’envoi de photo.
3. Vérifier pour les deux membres la publication, l’activité, la majorité déclarée, l’e-mail, le selfie et les préférences mutuelles d’âge, pays et genre. Appliquer les exclusions aux suggestions, favoris, images et actions.
4. Exclure de la découverte normale le titulaire, ses amis et les profils qu’il a déjà aimés ou passés. Tenir compte de la pagination. Les favoris encore accessibles peuvent être revus après un passage.
5. Glisser à gauche pour passer et à droite pour aimer le profil. Prévoir les boutons équivalents. Toucher les côtés de la carte pour naviguer dans la galerie. Un cœur sur une photo et l’étoile de favori sont réversibles. Attendre l’affichage d’une image validée avant d’autoriser le J’aime correspondant.
6. L’ID partagé et le portrait privé ne sont pas publiés sur les cartes. Les compteurs actuels doivent évoluer selon la section 3.

**Distance (confirmée le 26/12/2026 : « affichée + rayon »).** Avec la permission de position approximative, le téléphone envoie sa position arrondie à environ 1 km (0,01°) à l’ouverture de Matching ; le serveur la garde à part du compte et l’oublie si la permission est retirée. Les cartes affichent « À 12 km » (« À moins de 2 km » en dessous, par pas de 5 km au-delà de 20 km), jamais la position. Une pastille en tête de Matching (« 50 km ») ouvre le choix du rayon, de 5 à 200 km, 50 km par défaut. Le rayon s’applique à la découverte, pas aux favoris ; les membres sans position n’y apparaissent pas tant que le titulaire a une position. Permission refusée : « Près de moi » la propose, et le Matching reste filtré par pays comme avant. Une position de plus de 30 jours n’est plus utilisée.

**Démo retirée (26/12/2026).** La démo debug de Matching (douze profils fictifs) a été supprimée avant la phase de tests réels, à la demande du propriétaire. Les essais se font désormais avec des comptes de test distincts sur le serveur, ce qui vérifie aussi les filtres serveur.

### 2.4 Vidéo et appels privés

- En vidéo aléatoire, ne jamais afficher ni envoyer une image non validée si un filtre manque ou échoue. Le signalement et la sortie immédiate priment sur tout effet ou récompense. Les amis ne doivent pas être réappariés aléatoirement.
- **Appel vocal entre amis (confirmé le 27/12/2026).** Dans la discussion (bouton téléphone de l’encoche, comme sur la maquette validée) et dans Amis, à côté de l’appel vidéo. Mêmes conditions que la vidéo (amis, selfie vérifié). Aucune caméra ne s’ouvre ; seul le micro est demandé. Son sur l’écouteur, bouton haut-parleur. L’autre voit « t’appelle (appel vocal) ». Pendant l’appel, chacun peut allumer sa caméra (permission demandée à ce moment) ; une caméra éteinte affiche l’avatar et la durée de l’appel, aussi en appel vidéo.
- En appel privé, montrer la connexion tant que la réception de l’invitation n’est pas confirmée. Faire sonner après confirmation du destinataire. Le contrat local prévoit 15 secondes avant réception puis 45 secondes après confirmation, sans prolongation par répétition. Distinguer « impossible de joindre » et « pas de réponse ». Reconnexion et annulation doivent respecter l’état serveur.
- Sur réseau faible, adapter la qualité et montrer un indicateur discret en haut, avec indices locaux et distants si disponibles. Éviter d’attribuer avec certitude la faute à un interlocuteur. Maintenir les contrôles de sécurité pendant les transitions.

### 2.5 Discussions

**Présentation du 25/12/2026.** La demande porte sur la lisibilité de la messagerie. Les choix d’interface Android sont une recherche locale par nom et trois filtres (Toutes, Non lues, En ligne). Le compteur du filtre indique le nombre de discussions non lues. Celui de chaque ligne indique le nombre de messages non lus dans cette discussion. Le regroupement visuel des bulles ne change aucune durée de conservation.

**Confirmé le 25/12/2026 — économie de stockage, réponses et vocaux.** Les nouveaux textes, vocaux, photos, GIF et photos à vue unique expirent individuellement 24 h après leur enregistrement serveur. Les anciens messages ne reçoivent pas cette nouvelle échéance. Cadeaux et relations restent distincts. La citation référence le message par identifiant, sans en garder un second exemplaire. Un appui long propose « Répondre ». Le contenu ne se réaffiche que si le message est encore accessible dans la fenêtre chargée.

- Vocal de 60 s au maximum. Maintenir puis relâcher pour envoyer, glisser à gauche pour annuler et vers le haut pour verrouiller. Appui simple pour les mains libres. Pause et reprise pendant l’enregistrement et la lecture, vitesses 1×, 1,5× et 2×. La mise en arrière-plan annule la capture. À 60 s enregistrées, envoi comme auparavant.
- Sur 24 h glissantes par compte, tous les contacts réunis, 10 images de discussion (photos simples, uniques et GIF ensemble), 3 par minute, 20 vocaux, 3 portraits et 5 remplacements de galerie. Maximum de 10 Mo pour les médias cumulés, y compris le profil et la galerie. Une suppression ne rend pas le quota. Les photos fixes sont recompressées à 300 ko maximum. Les GIF restent animés.
- Réglage technique initial à évaluer avec le propriétaire du service, 5 Go de médias persistés et réserve libre de 2 Go sur le volume surveillé. Ces valeurs configurables ne plafonnent ni la taille physique de MySQL, ni les sauvegardes, ni les frais de trafic. Les envois refusés peuvent être retirés de la file ou réessayés.

| Action | Règle existante |
|---|---|
| Envoyer | Contacts réciproques et autorisations serveur. Texte, images, GIF, messages vocaux, cadeaux. |
| Réagir | Appui long ou double appui pour le cœur. Une réaction par membre et par message, remplaçable ou retirable. Respecter les droits courants et la sourdine. |
| Modifier | Son propre texte, avant 3 600 secondes depuis l’envoi initial, si autorisé. L’édition ne redémarre pas le délai. |
| Supprimer pour moi | Tout message visible de l’un ou l’autre auteur, sans limite de temps. La copie distante reste intacte. |
| Supprimer pour tous | Son propre message avant une heure stricte. Conserver « Message supprimé » sans contenu ni réactions dans les deux fils. Aucun remboursement automatique d’un cadeau. |
| Effacer une discussion | Appui long dans la liste. Effacer uniquement ses copies jusqu’au dernier message choisi. Un nouvel envoi fait réapparaître le fil. |
| Sourdine | Coupe les alertes concernées pour le titulaire. Les appels et compteurs restent actifs. |
| Lecture et reprise | Marquer lu seulement dans une conversation visible. À la reconnexion, réconcilier par identifiant, sans doublons ni résurrection de contenu supprimé. |
| Captures | Avertir le correspondant lorsqu’une capture est effectivement détectée et signalée par le système. En vidéo, uniquement dans la salle active. Aucune image de capture transmise. La détection n’est pas garantie. |

L’heure serveur fait foi pour les délais. À exactement une heure, refuser l’édition et le retrait partagé. Ne jamais rallonger ce délai en modifiant l’horloge du téléphone. En cas d’incertitude, resynchroniser avant de promettre une action.

Le filtre couvre le français, l’anglais, l’arabe et des variantes en caractères latins. Masquer les insultes reconnues par quatre astérisques, refuser les partages de comptes sociaux détectés avec explication, et avertir le destinataire d’un numéro possible des risques d’arnaque. Appliquer aussi à l’édition. Une traduction indisponible laisse le texte original lisible. Les médias privés restent dans l’environnement Matcho.

**Barre de message (confirmée le 26/12/2026).** Bouton « + » : Appareil photo (photo prise directement), Galerie (image du téléphone), Photo à vue unique. Pas de vidéo pour l’instant. Plus de bouton GIF : les GIF viennent du clavier du téléphone (Gboard, Samsung…) et restent envoyés et affichés animés. Bouton émojis (sélection rapide, le clavier garde la liste complète) et bouton cadeau conservés. La photo de l’appareil photo est écrite dans le cache privé de l’appli, jamais dans la galerie, puis supprimée dès sa compression.

**Photo à vue unique (confirmée le 25/12/2026, « fait le »).**

- Envoi depuis le bouton photo du composeur, choix « Photo à vue unique ». Toujours recompressée en JPEG ; pas de GIF ni de vidéo.
- Aucune miniature ni flou décodable : la bulle n'affiche que l'état (envoyée, ouverte, expirée). Le serveur ne publie jamais le chemin du média.
- Seul le destinataire l'ouvre, une seule fois. Une nouvelle tentative reste possible 60 secondes après la première ouverture (coupure réseau), puis le média est effacé du serveur.
- Non ouverte, elle expire après 24 h pour les nouveaux envois et après 7 jours pour les anciens. Le média est effacé. Le retrait pour tous efface aussi le média.
- Sur le téléphone, les octets restent en mémoire seulement, jamais en cache disque. La visionneuse se ferme quand l'appli passe en arrière-plan. Pas de bouton enregistrer, transférer ni partager.
- Visionneuse protégée par `FLAG_SECURE` : capture et enregistrement d'écran donnent une image noire, aperçu des applis récentes masqué. Limite dite à l'utilisateur : une photo de l'écran prise avec un autre appareil reste possible. L'alerte de capture existante (Android 14+) continue.

**Anti-capture des discussions et des photos (confirmé le 25/12/2026 : « écran noir comme Netflix »).** `FLAG_SECURE` sur la liste des discussions, chaque conversation et les visionneuses plein écran (photo de discussion, vue unique, portrait, galerie). Capture et enregistrement d'écran donnent une image noire ou sont refusés par le système ; l'aperçu des applis récentes est masqué. Matching, Profil et Amis restent capturables. Conséquence acceptée : pas de capture comme preuve dans une discussion, le signalement reste le moyen prévu. Une photo prise avec un autre appareil reste possible.

**« En train d’écrire » (confirmé le 26/12/2026 : « suit l’option en ligne »).** Pendant la frappe, le contact voit « écrit » avec trois points animés sous le nom de la conversation et à la place de l’aperçu dans Messages. Seule la frappe est signalée, jamais le texte ; rien n’est enregistré. Un membre qui masque sa présence (« Montrer quand je suis en ligne » désactivé) ne signale pas non plus sa frappe. L’indicateur disparaît 6 s après la dernière frappe ou à l’arrivée du message. Contacts réciproques seulement, blocages respectés.

**Notifications appli fermée (confirmé le 26/12/2026 : Firebase Cloud Messaging, gratuit).** Messages, appels, invitations, matchs, réactions et captures réveillent le téléphone même quand l’appli est fermée. Le message qui passe par Google ne contient que le type d’événement (« message », « appel »…) : ni texte, ni nom, ni identifiant. L’appli recharge ensuite le contenu chez Matcho et affiche l’alerte habituelle, en respectant la sourdine, « Recevoir les alertes » et la conversation ouverte. Ce qui a déjà été signalé n’est pas répété. Déconnexion : l’appareil est oublié. Il faut un projet Firebase au nom de l’équipe (compte Google, gratuit) : `google-services.json` dans l’appli et une clé de compte de service sur le serveur, tous deux hors Git. Sans eux, l’appli fonctionne comme avant (alertes seulement quand elle tourne). À déclarer dans la fiche Sécurité des données de Play.

**Pistes (propositions du 25/12/2026, non confirmées).** Existant : texte, photo, GIF, vocal, cadeau, réactions, modification et retrait, « Vu », traduction, sourdine, alerte de capture (Android 14+). Manques relevés :

- *Vidéo à vue unique* : reste une proposition.
- *Durée personnalisable* par conversation, en complément des 24 h par défaut.
- *Indicateur « en train d'écrire »* : livré le 26/12/2026, voir ci-dessous.
- *Floutage des photos reçues* d'un nouveau contact, à ouvrir d'un toucher (analyse locale uniquement, jamais d'envoi à un service externe).
- *Signaler un message précis* depuis l'appui long.
- *Recherche dans la conversation*, *épingler une conversation*, *brouillon conservé*.
- *Vocal* avec transcription locale facultative.

### 2.6 Signalement et blocage

- Exiger un motif. Les choix couvrent notamment nudité ou contenu sexuel, violence, discrimination, harcèlement, mineur présumé, usurpation, spam ou arnaque. « Autre » demande des précisions. En cas d’échec, garder le motif pour réessayer.
- Après confirmation du signalement, proposer séparément de bloquer ou de refuser. Le signalement seul ne rompt pas automatiquement une amitié, mais exclut la paire des rencontres aléatoires et, par défaut, des cartes dans les deux sens.
- La levée locale déjà accordée pour un essai ne vaut que pour les anciens enregistrements expressément traités. Elle préserve l’historique et l’exclusion vidéo. Un seul signalement actif suffit à masquer à nouveau les cartes. Ne pas exposer l’auteur ou le motif au membre concerné.
- Bloquer retire les liens et invitations et interdit les interactions concernées. Débloquer depuis Paramètres ne rétablit pas automatiquement l’amitié. Le délai actuel avant un nouveau blocage par ce titulaire est de 24 heures serveur. Une répétition de la demande ne le prolonge pas. Le signalement reste disponible.
- **Détection « Présumé mineur » (confirmée le 29/12/2026).** Le serveur lit les messages privés, le texte des rencontres et la bio à la recherche de mots-clés de minorité (âge déclaré, collège, lycée, parents, école ; quatre langues). Un indice ouvre un ticket « Présumé mineur » pour le futur site d’administration, avec un extrait texte des 10 derniers messages ; jamais d’image ni de son dans l’extrait. Les mots sexuels seuls sont acceptés entre adultes et ne déclenchent rien ; avec un indice de minorité, ils rendent le ticket prioritaire. Le signalement « Personne mineure » ouvre aussi un ticket. Le compte est suspendu automatiquement après 3 tickets non rejetés en 30 jours, ou 2 si l’un est prioritaire, jusqu’à la décision de la modération ; à la connexion, le membre lit « Ton compte est suspendu en attendant une vérification de l’équipe Winek. » L’auteur n’est pas prévenu de l’analyse. Choix par défaut à confirmer : extrait texte seulement, seuils 3/2, extraits effacés 90 jours après la décision. Avant lancement : informer les membres dans les CGU et la politique de confidentialité, et faire valider l’analyse des messages privés (RGPD).
- **À réexaminer avant lancement.** Le délai de 24 heures peut empêcher une personne de se protéger immédiatement en cas de reprise du harcèlement. Étudier une protection d’urgence. Ne pas modifier silencieusement la règle existante.

<a id="profil"></a>
## 3. Profil, popularité et confidentialité

### 3.1 Présentation existante

L’en-tête occupe environ deux cinquièmes de l’écran, rétrécit et s’efface au défilement. Le portrait centré chevauche une courbe. À gauche, les J’aime. À droite, les favoris du titulaire. En haut à gauche, son ID copiable. À droite, un fanion se déplie pour révéler le grade. Toucher le fanion ouvre les seuils. Toucher le portrait propose affichage, changement ou retrait confirmé. Sans portrait, ouvrir le sélecteur.

La bio modifiable sous le nom affiche deux lignes. Android limite une nouvelle bio à 80 points de code Unicode. Une ancienne bio plus longue reste entière dans l’éditeur tant que son propriétaire ne la modifie pas. Le serveur a encore ses propres contraintes.

### 3.2 Grade d’ancienneté

**Existant au 24/12.** Le serveur calcule le grade en mois calendaires depuis la création du compte. Aucun paiement, XP ni J’aime n’avance le fanion. En l’absence de date, le grade est Bronze. Le fanion reste personnel. Dans Mon univers puis Réglages, un cadre public peut être choisi parmi les grades acquis ou retiré. Le serveur refuse les cadres non acquis.

| Grade proposé | Ancienneté proposée | Apparence possible |
|---|---:|---|
| Bronze | Inscription | Cuivre |
| Argent | 1 mois | Argent poli |
| Or | 3 mois | Éclats dorés |
| Diamant | 6 mois | Cristaux |
| Émeraude | 1 an | Aura naturelle |
| Améthyste | 2 ans | Lumière violette |
| Cosmique | 3 ans | Galaxie |
| Légendaire | 5 ans | Constellation et couronne |

**Réglage initial.** Le quatrième grade est Diamant. Les seuils précédents liés aux J’aime sont abandonnés. Il n’existait pas d’inventaire acquis correspondant. Les seuils du tableau sont actifs et restent à évaluer.

### 3.3 Ce que voit chaque personne

**Décidé pour la cible.** Donner de la reconnaissance sans laisser deviner la durée de recherche amoureuse ou le nombre de partenaires. Une personne populaire choisit si elle montre cette distinction. Une personne peu exposée conserve un profil valorisant.

| Information | Titulaire | Autre membre |
|---|---|---|
| J’aime du profil | Nombre exact | Palier plafonné et masquable |
| Favoris reçus et enregistrés | Compteurs personnels et sa propre liste | Privés, aucune liste d’auteurs |
| Niveau, XP, ancienneté, matchs, appels, discussions et voyages | Espace personnel | Privés par défaut |
| Cadre, grade visible, compagnon et aura | Choix parmi les éléments débloqués | Seulement les éléments choisis |
| Bio, centres d’intérêt, langues, intentions | Éditables selon les champs disponibles | Selon publication et autorisations |
| Vérification | État réel | Badge correspondant au contrôle réalisé |
| Date de naissance, ID privé, signe | Privés | Âge admissible sur la carte, signe seulement sur choix explicite |

**Existant.** La réponse des cartes limite les J’aime aux paliers publics, masque les chiffres si demandé et ne transmet aucun nombre réel de favoris aux visiteurs. Le titulaire garde ses comptes exacts. Le compteur par photo est inchangé. Le cadre, le compagnon et la distinction de compliments sont facultatifs. Aucune date de naissance n’est ajoutée aux cartes.

**Proposition de paliers publics.** De 0 à 9, aucun chiffre. De 10 à 24, 10+. De 25 à 49, 25+. De 50 à 99, 50+. Dès 100, toujours 100+. Ne pas permettre à l’aura de révéler indirectement un seuil supérieur ou l’âge du compte. Prévoir des apparences alternatives.

**Pistes acceptées dans leur principe, paramètres à tester.**

- Compliments facultatifs après un échange. Sympathie, humour, respect, bonne conversation, culture et énergie positive. Compter des personnes distinctes et contrôler les échanges artificiels. Aucun compliment ne certifie la sécurité. Ne pas noter publiquement les personnes.
- Une distinction récente pourrait porter sur 30 jours. Choisir entre cette distinction et les paliers cumulés avant d’ajouter des indicateurs concurrents.
- Répartition expérimentale de 50 % de suggestions générales compatibles, 20 % de nouveaux profils, 20 % de profils peu exposés et 10 % de profils populaires. Toutes les catégories passent les mêmes contrôles. Dédupliquer, redistribuer les places vides et mesurer l’exposition. Aucun classement mondial.
- Intentions proposées, relation sérieuse, rencontre, amitié, découverte culturelle, discussion ou « voir où cela mène ». Elles restent déclaratives. Les modes Rencontre, Social et Pause restent à discuter. En pause, conserver les liens, l’ancienneté et le compagnon tout en suspendant les suggestions.

<a id="compagnon"></a>
## 4. Compagnon céleste

**Version actuelle (24/12/2026), confirmée.** Mascotte seule, façon bulle de discussion : la créature du signe apparaît directement après connexion, sans œuf. Sur les onglets, les messages et les notifications, elle se déplace et se range contre le bord, saute de joie à l’arrivée d’un message, porte une pastille du nombre de messages non lus (hors discussions en sourdine), relance tant qu’ils attendent, devient pensive puis s’endort sans activité (confirmé le 26/12/2026 : rêverie vers 2 min et sommeil après 5 min sans la toucher, au lieu d’environ 1 min). La toucher la fait réagir, sans ouvrir de panneau. Elle ne participe pas aux rencontres : ni voyage sur le globe, ni duo de créatures à la célébration de match, ni créature sur les cartes ou réaction aux choix du Matching. Elle salue seulement ses propres photos. Profil ouvre « Mon compagnon » : prénom, signe, masquage, cadre public, intention et options de J’aime et de distinction. **Reporté** sur la branche Git `mascotte-defis-voyage-v1` : compagnon dans les rencontres (célébration, cartes), voyage animé sur le globe pendant l’attente d’une rencontre vidéo, Mon univers, XP et niveaux, évolutions, murmure, missions, calendrier, boutique, objets, succès, passeport et voyages. Ne pas les réactiver sans nouvelle demande. Les sections 4.4 à 6 restent la référence pour cette future version. Il disparaît des écrans caméra, d’appel, de sécurité et de vérification. « Astralis » reste un nom de travail.

### 4.1 Première utilisation

Proposition de parcours court. Après l’inscription, le globe recule, les étoiles dessinent une constellation, un œuf apparaît. Le membre peut passer l’animation, faire éclore la créature, lui donner un prénom ou garder le nom suggéré. Réutiliser la naissance déjà renseignée sans la rendre publique. Prévoir un autre compagnon gratuit et un mode sans astrologie. Aucun signe ne bénéficie d’un avantage.

Le compagnon peut guider une première visite par une courte bulle sur le globe, le swipe ou la galerie. Chaque explication doit être facultative et rejouable. Conserver le tutoriel actuel jusqu’à validation de son remplacement. Éviter les conseils en double.

### 4.2 Douze concepts originaux proposés

| Signe | Nom provisoire | Créature et élément | Tempérament d’animation |
|---|---|---|---|
| Bélier | Pyro | Bélier de feu | Énergique |
| Taureau | Terra | Taureau miniature, terre | Affectueux |
| Gémeaux | Zéphyr | Deux créatures jumelles, air | Joueur |
| Cancer | Luma | Crabe lunaire, eau | Protecteur |
| Lion | Soléo | Lion solaire, feu | Chaleureux |
| Vierge | Sylva | Renard des fleurs, terre | Attentif |
| Balance | Aeris | Chat ailé, air | Sociable |
| Scorpion | Nyx | Scorpion cosmique, eau | Mystérieux |
| Sagittaire | Orion | Poulain céleste, feu | Aventurier |
| Capricorne | Atlas | Bouquetin des étoiles, terre | Patient |
| Verseau | Nova | Dragon des nuages, air | Créatif |
| Poissons | Némoa | Poisson céleste volant, eau | Rêveur |

Ces tempéraments décrivent les créatures. Ne pas en déduire le caractère du membre. Les noms, silhouettes, dates limites entre signes et ressources graphiques restent à valider avant diffusion. Première étape créative proposée, une planche des douze personnages dans un style commun.

### 4.3 Réactions et limites

**Vol et jeu.** Le compagnon reste opaque pendant le défilement et suit des yeux le doigt posé ou en mouvement (choix confirmé le 25/12/2026, remplace l’effacement au défilement). Il rejoint le bord le plus proche à la fin du déplacement. Sur le globe de rencontre aléatoire, il porte des lunettes d’aviateur et une écharpe. L’œuf peut aussi voyager. L’avion reste disponible quand le compagnon est masqué ou si son état manque. La durée totale reste de 1,9 seconde, sans influence sur les contrôles vidéo. Aucune animation n’est incrustée dans le flux caméra.

| Destination | Geste à l’atterrissage |
|---|---|
| France | Présente une baguette |
| Japon | Coupe une pomme en deux au katana |
| Chine | Berce un panda en peluche |
| Russie | Déploie trois poupées gigognes |
| Italie | Soulève une part de pizza |
| Tunisie | Goûte au piment et souffle une flamme |
| États-Unis | Marque un panier de basket |
| Autres destinations | Montre une carte postale sans inventer de pays |

Après éclosion, ouvrir Mon univers → Jour → Vue 3D et voyages. Le compagnon 3D tourne horizontalement au doigt, se soulève quand on le glisse et enchaîne joie, rire, câlin et surprise au toucher, avec un retour haptique (miniature logicielle sans OpenGL ES 3). Les sept animations 2D peuvent être rejouées indépendamment des expéditions, sans gain ni dépense. Le toucher reste silencieux.

Sur le portrait et la galerie du propriétaire, le compagnon éclos envoie des bisous après chargement de la photo. Dans Matching, il dépose un cœur sur la photo après confirmation d’un nouveau J’aime. Aucun effet si le J’aime est retiré ou refusé. Ces effets sont locaux, sans analyse supplémentaire des photos ni envoi de messages.


**Comportement livré le 24 décembre.** Le compagnon flottant présente un dessin de 88 dp autour d’une zone tactile de 60 dp sur Rencontrer, Matching, Messages, Amis, Profil, chat et notifications. Sa position relative reste stable entre onglets. Dans Mon univers, le portrait a son propre format. Les changements d’écran sont décrits plus bas (règle du 26/12/2026). Glisser le déplace, relâcher déclenche une réception, toucher ouvre Mon univers. Le passage à gauche le fait se cacher brièvement. Retirer un emoji ne répète pas la réaction. Les autres lignes du tableau restent des objectifs si elles ne sont pas encore implémentées.

| Événement | Réaction envisagée |
|---|---|
| Première ouverture du jour | Dort, ouvre les yeux, s’étire, salue, propose le murmure |
| Inactivité ou soirée | Bâille, observe les étoiles, s’endort sans reproche |
| Toucher, caresse, déplacement | Réagit brièvement ou ouvre l’espace personnel selon le geste |
| Voyage ou changement de pays | Prépare sa valise, montre une carte postale |
| Swipe à droite ou cœur | Bond, cœur serré entre les pattes |
| Swipe à gauche | Se cache brièvement, sans juger le choix |
| Rire ou tristesse | Rit ou exprime de la compassion, puis revient au repos |
| Nouveau message | Apporte une enveloppe sans révéler le contenu |
| Réseau faible | Cherche du réseau, laisse l’indicateur de qualité lisible |
| Match réciproque | Les compagnons se saluent, effet de cœur |
| Gain ou niveau | Petit gain affiché une fois, évolution aux paliers prévus |

**Bulles de pensée (livrées le 25 décembre 2026).** La mascotte affiche parfois un nuage de pensée : message resté sans réponse depuis 3 h (jusqu’à 7 jours), cadeau reçu non lu de moins de 24 h, nouveau match, et vers 23 h 30 (heure du téléphone) « c’est peut-être l’heure de dormir », après quoi elle peut s’endormir jusqu’à minuit puis de 0 h à 6 h, mais seulement après 5 min sans qu’on la touche ni qu’on change d’écran ; un toucher ou un changement d’écran la réveille (confirmé le 26/12/2026, remplace le sommeil immédiat la nuit). Une bulle à la fois, 10 min d’écart, 6 par jour au plus hors coucher, jamais deux fois le même événement. Jamais le contenu d’un message : seulement le prénom et l’action. Silence pendant la saisie, dans la discussion concernée, en appel et pour les conversations en sourdine. Toucher ouvre la discussion, balayer écarte. Deux réglages locaux dans « Mon compagnon » : conseils et rappel du coucher, activés par défaut.

**Mascotte vivante (confirmé le 26/12/2026, remplace sur ces points la règle du 25/12 ci-dessus et la décision du 24/12 « pas de réaction aux choix du Matching »).** Fréquence « modérée » choisie par l’utilisateur : 8 bulles par jour au plus (hors coucher, accueil et réactions aux invitations), 10 min d’écart. Le nuage de pensée devient une bulle de discussion avec un ✕ « Fermer la bulle » ; fermée (✕, balayage ou après 8 s), elle éclate en nuage de rêve (petits nuages et étoiles). Rappel de message sans réponse après 1 h (au lieu de 3 h). À l’ouverture de l’appli après au moins 30 min d’absence, la mascotte sort d’une porte magique et dit salut : « Bonjour X ! Bien dormi ? » le matin à la première ouverture du jour, « J’espère que ta journée s’est bien passée » à partir de 18 h si l’appli n’a pas été ouverte de la journée, sinon « Content de te voir aujourd’hui » ou « Re-salut ». Elle danse de temps en temps (toutes les 70 à 140 s, si rien d’autre ne se passe). Idées du jour : ajouter une photo, compléter la bio, passer en ligne, offrir un cadeau. Chance du jour de son signe (« ♐ Sagittaire · chance du jour ★★★☆☆ · couleur corail… »), calculée sur le téléphone à partir du signe et de la date, sans service externe, au plus une fois par jour et au moins une minute après l’accueil. Invitation refusée : elle met des lunettes de parrain (« Pas de souci, au suivant 😎 ») ; acceptée : regard rêveur et cœurs (« X et toi… je sens une belle histoire arriver 💞 »). Dans Matching, si le profil affiché ressemble au membre (au moins 2 critères sur : signes compatibles par élément, mot commun dans la bio, âge à 5 ans près et même pays, même intention), elle regarde le profil, puis se tourne vers le membre : « Je sens quelque chose avec X… ✨ » (au plus 3 fois par jour, une fois par profil). Calcul local sur les données déjà affichées. **Proposition en attente :** les centres d’intérêt comme critère supplémentaire demandent un champ côté serveur, à faire seulement avec l’accord de l’utilisateur.

**Gestes, carnet et ambiance (livrés le 25 décembre 2026).** Chatouilles (allers-retours rapides) : rire de plus en plus fort, souffle, puis cœurs ; caresse (appui long) : ronron et cœurs ; doigt maintenu sur l’écran : la mascotte le suit du regard. Pendant la saisie d’un message, elle griffonne dans un carnet (seule la frappe est observée, jamais le texte) et lance un avion en papier à l’envoi. Chapeaux et petites fêtes selon le calendrier du téléphone. Météo facultative, désactivée par défaut : MET Norway, gratuitement, avec une position arrondie à environ 10 km, au plus une fois par heure ; depuis le 25/12/2026 (confirmé), le serveur Matcho garde une prévision par zone partagée entre tous les membres et l’application ne contacte MET Norway en direct qu’en secours ; parapluie, bonnet et écharpe, ventilateur, lunettes, ski, arc-en-ciel… Toute panne laisse la mascotte normale. Si la météo devenait payante, elle est retirée.

**Changements d’écran (confirmé le 26/12/2026, remplace « un changement d’onglet oriente son regard et ses pas »).** On passe d’un onglet à l’autre en glissant horizontalement : la nouvelle page arrive à côté de l’ancienne et la pousse, puis la pastille de la barre suit le doigt. Le glissement est désactivé depuis Matching, où les cartes se balaient déjà. On y revient en glissant depuis Messages ou en touchant la barre. Pendant le glissement, la mascotte regarde la page qui arrive et penche à l’opposé de la poussée, puis se redresse en balancier. À chaque changement d’écran (onglets, discussion, notifications), elle fait un petit saut et joue une animation tirée au sort, jamais deux fois la même d’affilée : course dans le sens du changement, surprise, rire, cœur, joie ou câlin. Réactions dédiées : arrivée sur Messages avec des non lus → enveloppe et cœurs ; arrivée sur Amis avec un ami en ligne → joie (au plus une fois toutes les 3 min par onglet). Pousser au-delà du dernier onglet → elle s’écrase un peu (« boing ») avec une vibration légère. Quatre changements en moins de 3 s → elle a le tournis (tête qui tourne, étoiles). Rien pendant le sommeil, l’espace personnel ouvert, un déplacement, une caresse ou des chatouilles. Avec « réduire les animations », elle ne saute, ne penche ni ne s’écrase plus.

Une seule présence cohérente lors de la navigation. Ne pas rejouer le réveil à chaque onglet ou rotation. Mettre les animations en pause en arrière-plan. Rendre le compagnon déplaçable ou masquable. Ne pas couvrir les boutons, le clavier, les visages ou les sous-titres. Le masquer pendant un signalement, un parcours sensible ou une urgence. En appel, rester discret et hors du flux transmis. Aucun traitement du contenu privé pour deviner les émotions. Réagir aux actions explicites.

### 4.4 Murmure quotidien

**Proposition.** À la première ouverture de la journée, proposer un message bref dans une bulle. Un toucher ouvre une lecture facultative. Le membre peut choisir horoscope ludique, pensée positive ou aucun message. Un message déjà lu doit pouvoir être retrouvé sans recevoir une nouvelle alerte. Silence par défaut. Voix éventuelle à étudier séparément.

Exemple pour Soléo. « Aujourd’hui, laisse un peu de place à l’imprévu. Quelle ville aimerais-tu découvrir avec quelqu’un ? »

- Préparer des textes originaux locaux par langue, signe et journée, avec une sélection stable et une solution de repli. Aucun abonnement à un service d’horoscopes. Valider la langue et le calendrier avant rédaction en volume.
- Les variantes amour, amitié, énergie, couleur et nombre du jour sont facultatives. Présenter l’ensemble comme un divertissement. Éviter prédictions anxiogènes, culpabilisation et recommandations déterministes.
- Aucun filtrage de candidats, score de compatibilité ou refus de contact basé sur le signe. Ne pas révéler le signe par la mascotte sans laisser une alternative indépendante.
- Quatre éléments permettent dix paires sans ordre. Exemples, eau et feu donnent de la vapeur en cœur, terre et eau font fleurir un arbre, air et eau créent un arc-en-ciel. Définir les autres effets avant réalisation. Une question brise-glace peut suivre le match, sans envoi automatique.

### 4.5 Évolution

**Proposition.** Prototyper trois formes par signe avant de produire toute la collection. Exemple de jalons pour le Lion, œuf au niveau 1, bébé au 2, lionceau au 5, lion solaire au 10, gardien du soleil au 20, lion astral au 30, ailes au 50, couronne au 75, constellation vivante au 100. Ne pas cumuler cette grille avec les premières pistes génériques d’évolution tous les 5, 10 ou 25 niveaux.

**Existant.** Éclosion immédiate au toucher, choix gratuit du nom et de la créature, aucune perte pour absence. Les douze dessins originaux utilisent une base commune et des attributs de niveau. Depuis le 24/12, ces mêmes créatures sont affichées en volume partout dans l'application (compagnon flottant, Mon univers, Matching, match, voyage), avec les mêmes paliers d'accessoires ; le dessin 2D ne reste qu'en repli sans OpenGL ES 3. Les neuf illustrations entièrement distinctes par signe restent une piste graphique. **Confirmé le 25/12/2026 :** chaque créature 3D porte un emblème lisible de son signe (cornes en spirale, anneau, étoiles jumelles, pinces, crinière, couronne de fleurs, balance, dard, arc, queue de poisson, amphore, nageoires et bulles), sans changer les animations jugées parfaites par l'utilisateur. Précisions confirmées le même jour : Capricorne en chèvre des mers (pelage beige, cornes annelées, barbiche, queue de poisson), Poissons accompagnés de deux petits poissons en orbite, Vierge en robe blanche.

<a id="progression"></a>
## 5. Niveaux et comptabilité

**Décidé.** La difficulté augmente à chaque niveau, avec de petits nombres. La popularité, l’argent et les invitations en masse ne doivent pas permettre de progresser plus vite. Le propriétaire souhaite une barre claire, un objectif proche et des explications simples.

**Barème en service sur le serveur local.** Les simulations synthétiques vérifient les 100 seuils et les répétitions d’actions. Les anciennes propositions de 200 ou 30 XP par jour et les +3 par ami sont écartées.

### 5.1 Formule

- Départ au niveau 1, avec 0 XP. Pour le niveau actuel N de 1 à 99, coût du passage suivant = **2 × N + 2**.
- Total cumulé pour atteindre le niveau N = **(N − 1) × (N + 2)**. Afficher la progression dans le niveau courant, jamais ce total comme coût du prochain niveau.
- Au passage, déduire le coût, conserver le surplus et répéter si plusieurs niveaux sont franchis. Exemple, niveau 24 avec 49/50, gain de 3, résultat niveau 25 avec 2/52.
- Le passage de 99 à 100 coûte 200 XP. Au niveau 100, afficher le niveau maximal. Aucun passage automatique à 101. Définir le sort d’un éventuel surplus avant lancement.
- Les cycles de prestige volontaires après 100 sont une idée ultérieure. Conserver les acquisitions. Éviter la confusion avec le grade d’ancienneté.

| Niveau atteint | XP cumulés | Jours à 4 XP | Jours à 8 XP | Jours à 15 XP |
|---:|---:|---:|---:|---:|
| 2 | 4 | 1 | 1 | 1 |
| 5 | 28 | 7 | 4 | 2 |
| 10 | 108 | 27 | 14 | 8 |
| 20 | 418 | 105 | 53 | 28 |
| 30 | 928 | 232 | 116 | 62 |
| 40 | 1638 | 410 | 205 | 110 |
| 50 | 2548 | 637 | 319 | 170 |
| 60 | 3658 | 915 | 458 | 244 |
| 70 | 4968 | 1242 | 621 | 332 |
| 80 | 6478 | 1620 | 810 | 432 |
| 90 | 8188 | 2047 | 1024 | 546 |
| 100 | 10098 | 2525 | 1263 | 674 |

Jours d’activité arrondis au supérieur, sans prime initiale. À 15 XP par jour, 674 journées suffisent pour atteindre le niveau 100. Le calendrier de présence et le grade ne changent pas ce calcul.

### 5.2 Budget quotidien unique

| Source | XP maximum | Cristaux proposés |
|---|---:|---:|
| Première visite du jour | 1 | Selon calendrier éventuel |
| Mission facile | 1 | 2 |
| Mission intermédiaire | 3 | 5 |
| Mission avancée | 5 | 10 |
| Bonus des trois missions | 3 | 8 |
| Première interaction réciproque admissible ou alternative individuelle | 2 | 0 |
| **Maximum par compte et journée** | **15** | **25 pour les missions et leur bonus** |

Les 25 cristaux excluent les récompenses hebdomadaires, les succès et le calendrier. Les 15 XP englobent tous les gains d’XP du modèle. La mission sociale et son alternative partagent le même emplacement. Si une conversation valide déjà une mission, elle ne rapporte pas aussi les deux points indépendants. Le bonus des trois missions récompense une combinaison complète une seule fois.

**Aucun XP direct** pour envoyer, recevoir ou accepter une invitation, obtenir un match, multiplier les messages, recevoir des J’aime, acheter un cadeau, effectuer un swipe, accumuler les minutes en ligne ou acheter Premium. Trente invitations acceptées rapportent exactement zéro XP d’invitation. Une mission peut valoriser un échange réciproque distinct sans rémunérer le volume. Ne jamais analyser le texte privé pour évaluer sa valeur.

### 5.3 Comptabilisation proposée côté serveur

1. Définir une journée de récompense commune. L’heure de référence est celle de Spring Boot. Réinitialisation quotidienne à minuit UTC, semaine démarrant le lundi UTC. Un déplacement, une modification de date du téléphone ou un second appareil ne créent pas un nouveau jour.
2. Conserver les mêmes objectifs par compte et période sur tous les appareils. Prévoir une alternative individuelle, sans récompense en double lors d’un changement.
3. Vérifier la preuve de l’action, son propriétaire et les limites. Utiliser uniquement des événements métier utiles. Définir les critères minimaux de réciprocité et les protections contre les comptes complices avant lancement.
4. Donner un identifiant unique à chaque attribution, par compte, période et objectif. Pour un succès unique, utiliser le succès et, si nécessaire, la paire de membres. Une suppression suivie d’une nouvelle invitation ne recrée pas le succès.
5. Dans une même transaction, empêcher les doublons, appliquer le plafond, comptabiliser les mouvements, les niveaux et les déblocages. Conserver la raison, l’heure, le montant réellement attribué, la référence d’événement et la version du barème. Éviter les contenus de messages et les données inutiles.
6. Distinguer XP, cristaux et coins. Un débit de boutique ne retire jamais d’XP. Vérifier le solde avant achat. Une reprise ne doit jamais provoquer un second débit ou un second objet. Une correction comptable doit laisser une trace.
7. Après une coupure, relire le résultat confirmé. Un appareil hors ligne ne peut pas fabriquer de gains par son horloge. Afficher une attente explicite. Ne jouer la célébration du même événement qu’une seule fois.

<a id="missions"></a>
## 6. Missions, voyages et collections

**Proposition.** Le membre touche le compagnon pour voir le niveau, la barre, le prochain objet, trois objectifs, le total quotidien, l’expédition et les accès à la collection. Les autres écrans restent simples. Un joueur occasionnel doit pouvoir progresser sans caméra, sans match et sans achat.

### 6.1 Rotation quotidienne

**Existant.** Chaque jour, jouer avec le compagnon, explorer deux destinations et répondre à une question de géographie. Une question indépendante remplace la vérification d’un échange réciproque. Les pays tournent sur douze destinations. Les variantes ci-dessous restent des propositions.

| Jour exemple | Facile | Intermédiaire | Avancée |
|---|---|---|---|
| Lundi | Interagir avec le compagnon | Explorer deux pays | Échanger avec un contact réciproque |
| Mardi | Changer un accessoire gratuit | Découvrir une culture | Reprendre une conversation amicale |
| Mercredi | Saluer le compagnon | Explorer un continent | Terminer un défi culturel |

Prévoir une alternative individuelle équivalente à chaque mission sociale, accessible à un nouveau compte sans ami ni inventaire. Ne pas favoriser le spam, imposer un contact, rallonger un appel ou demander de communiquer des données personnelles. Définir ce qui distingue un pays exploré sur le globe, une rencontre internationale et un souvenir d’expédition.

### 6.2 Présence et semaine

- Calendrier de 30 jours de présence cumulée, sans remise à zéro après une absence. Exemple de jalons, J1 et J2 donnent 5 cristaux chacun, J3 une couleur, J5 15 cristaux, J7 un chapeau, J10 25 cristaux, J14 une animation, J20 50 cristaux, J25 un effet et J30 un objet de collection. Les jours intermédiaires et le passage au cycle suivant restent à définir.
- Exemple hebdomadaire, dix missions quotidiennes terminées donnent 30 cristaux, cinq pays explorés 20, trois défis culturels 20, quatre jours avec le compagnon 20 et les quatre objectifs réunis 50. Total maximal de cette grille, **140 cristaux**, sans XP supplémentaire.
- Une semaine complète de sept jours de missions et de tous les objectifs hebdomadaires donne **315 cristaux** avant calendrier et succès. Un objet à 3 000 cristaux demande environ dix semaines à ce rythme. Tester aussi le pouvoir d’achat d’un membre occasionnel.

### 6.3 Succès permanents proposés

| Famille | Paliers et récompenses |
|---|---|
| Exploration | 1 pays donne 10 cristaux, 10 pays en donnent 50, 25 un sac à dos, 50 un cadre terrestre, 100 un compagnon ou une apparence spéciale. |
| Amitié | Première amitié réciproque, 10 cristaux une seule fois par compte. Sept jours d’échanges distincts, 25 cristaux. Trois mois d’amitié active, une animation. Un an, un badge privé. |
| Compagnon | Éclosion, première créature. Dix accessoires, tenue. Cinquante objets, aura. Niveaux 30 et 100, transformations. |

Une récompense de collection ne doit pas obliger à remplacer son compagnon. Vérifier que les paliers géographiques sont réalisables avec les pays réellement pris en charge.

### 6.4 Boutique gratuite proposée

| Objet | Cristaux | Objet | Cristaux |
|---|---:|---|---:|
| Couleur | 30 | Lunettes | 50 |
| Chapeau | 80 | Accessoire animé | 120 |
| Salutation | 150 | Tenue complète | 250 |
| Cadre animé | 400 | Particules | 600 |
| Apparence rare | 1 200 | Apparence légendaire | 3 000 |

Aucune conversion en argent ou en coins n’est décidée. La rareté reste esthétique. Tester la fréquence des acquisitions, les doublons et les soldes inutilisés avant de figer ces prix.

### 6.5 Passeport et expéditions

**Proposition.** Une expédition gratuite par jour, par exemple huit heures vers Tokyo. Avant de partir, le membre voit la destination, le souvenir et l’heure de retour. Le serveur fixe l’échéance. Le compagnon peut rester visible comme carte postale. À son retour, il ouvre une valise animée. Une absence prolongée ne fait rien perdre. Une récompense déjà récupérée ne peut pas être redemandée.

Exemples de souvenirs, fleur de cerisier du Japon, porte de Sidi Bou Saïd en Tunisie, tour Eiffel miniature en France, pyramide d’Égypte, masque vénitien en Italie, plume du Brésil et cristal boréal en Islande. Ne pas utiliser de position précise. Une expédition virtuelle ne prétend pas qu’une vraie rencontre a eu lieu.

**Plus tard.** Saisons de deux ou trois mois autour du Japon, de l’Égypte, de l’océan, du Grand Nord, de l’espace ou de la Méditerranée. Collections historiques, îles personnelles, maisons, mobilier, visites sur invitation, constellations d’amitié et espaces 3D sont des pistes à conserver. Aucune remise à zéro de l’identité ou de la progression générale.

<a id="premium"></a>
## 7. Premium et consentement

**Décidé.** Le paiement peut offrir plus d’usage et de personnalisation. Le grade et le niveau restent accessibles selon les mêmes règles. La sécurité, le signalement, la sortie d’appel et le blocage ne dépendent jamais du prix payé.

| Fonction | Exemple gratuit | Exemple Premium | Statut |
|---|---:|---:|---|
| Passages au suivant sur le globe par jour | 50 | 80 | Exemple du propriétaire, à chiffrer |
| Swipes Matching par jour | 30 | 60 | Proposition |
| Plafond quotidien XP | 15 | 15 | Modèle de simulation |
| Évolution du compagnon | Oui | Oui | Principe retenu |
| Tenues, effets, personnalisation | Collection gratuite | Options supplémentaires | Proposition |

Des variantes avec trois offres, choix du pays, retours en arrière, davantage de favoris ou de photos ont été discutées. Aucun tarif, abonnement, quota réel, conversion ou stratégie de facturation n’est arrêté. Prévoir avant développement les cas d’échec réseau, de double swipe, de renouvellement, de restauration et de reprise. Un passage motivé par un problème de sécurité ne doit jamais empêcher de partir.

**Point sensible à trancher.** L’idée initiale d’écrire sans match contre des coins a évolué vers la protection du consentement. Conserver le verrou réel de messagerie. Un écran de présentation Premium ne constitue ni une transaction ni une autorisation d’écrire. Si une demande de contact Premium est un jour retenue, définir l’acceptation explicite du destinataire, les limites anti-spam et les exclusions avant tout envoi. Aucun achat ne contourne un refus, un blocage ou une exclusion.

**Portefeuille existant.** Les cadeaux en jetons sont distincts des cristaux gratuits. La liste et les prix viennent du serveur. L’animation de réception ou sa relecture ne crée aucun nouveau débit. Ne jamais confondre un solde de développement et une preuve d’achat.

<a id="validation"></a>
## 8. Scénarios de validation

Ces cas décrivent les résultats attendus. Ils ne constituent pas un compte rendu de tests exécutés.

| Cas | Résultat attendu |
|---|---|
| Retrait du portrait pendant la vérification | Refus de la suite, badge annulé, carte masquée, galerie conservée |
| Carte publiée puis réponse réseau perdue | Relire l’état effectif, sinon indiquer l’incertitude |
| J’aime sur une image puis ajout aux favoris | Aucune ouverture automatique du chat |
| Deux J’aime réciproques de profil | Une seule relation et une seule célébration par événement |
| Retrait d’amitié avec ancien menu ouvert | Retrait et appel disparaissent, historique personnel conservé |
| Signalement sans blocage | Choix de blocage distinct, exclusions de découverte appliquées |
| Nouveau signalement après une levée antérieure | Cartes et galerie inaccessibles pour la paire |
| Suppression à 59 min 59 s puis à 60 min | Auteur autorisé avant la limite seulement. Effacement personnel toujours possible. |
| Trente invitations acceptées ou mille messages | Zéro XP de volume, aucun double comptage |
| Deux appareils terminent simultanément la même mission | Une attribution, mêmes soldes confirmés sur les deux appareils |
| Reconnexion après gain ou achat | Ni double crédit, ni double débit, ni nouvelle célébration indue |
| Membre sans amis, sans caméra ou en pause | Alternative individuelle, aucune perte pour absence |
| Passage du niveau 99 au niveau 100 | Coût 200, plafond final, aucune réinitialisation spontanée |
| Membre Premium face à un membre gratuit | Même plafond XP, mêmes contrôles et mêmes accès de sécurité |
| Compagnon masqué ou horoscope désactivé | Aucun message imposé, navigation et progression intactes |

<a id="reprise"></a>
## 9. Décisions ouvertes et reprise

### Version locale du 24 décembre 2026

- **Mis de côté le 24/12/2026 (branche `mascotte-defis-voyage-v1`), décrit pour reprise.** Mon univers regroupe Jour, Voyages, Objets, Succès et Réglages. Le murmure est un texte ludique en français, avec alternative positive ou désactivation. Les apparences évoluent aux niveaux 5, 10, 20, 30, 50, 75 et 100. Une animation de rencontre combine deux créatures quand la carte distante en partage une. Les dix paires d’éléments ont un motif distinct.
- Trois missions, objectif indépendant, calendrier de présence cumulée, objectifs hebdomadaires, boutique en cristaux, inventaire et expéditions de huit heures sont intégrés. Les succès disponibles sont éclosion, premier souvenir, dix souvenirs, dix accessoires et niveau 30. Les voyages sont virtuels. Ils n’utilisent pas la localisation ou les appels réels.
- En discussion réciproque, le bouton cadeau ouvre les onglets Cadeaux et Compliments (confirmé le 27/12/2026). Les six qualités gratuites et le retrait sont dans Compliments. Le menu ⋮ ne les propose plus. **Seuils confirmés le 27/12/2026.** Il faut 20 messages de chacun pour le premier compliment. Pour le suivant, il faut à la fois 60 minutes écoulées et 20 nouveaux messages de chacun depuis le dernier compliment de cet expéditeur dans cette conversation. Un envoi ne remet à zéro que les compteurs de son auteur pour cette conversation. Un retrait ne supprime ni ce délai ni la progression. Un seul choix par paire orientée, modifiable et supprimable.
- **Compliments animés (confirmé le 27/12/2026).** Les deux personnes voient une célébration avec un emblème propre à la qualité. Un appui sur la bulle la rejoue. Le serveur publie un message pour un premier choix ou une qualité différente. Répéter le choix ou retirer le compliment ne publie rien. Le retrait laisse les anciens messages dans le fil.
- La distinction publique nécessite trois personnes différentes pour la même qualité et une activation explicite. Aucun gain d’XP. Retirer le lien retire les compliments. Les intentions sont choisies par le membre et restent déclaratives.
- Les effets économiques sont calculés dans la transaction serveur sous verrou du compte. Les mouvements agrègent les gains par commande. Un conflit de révision exige une relecture. Le terminal ne peut ni fixer le prix ni attribuer un montant libre. Les objectifs de jeu et d’exploration restent déclaratifs côté client et ne sont pas une preuve anti-automatisation.
- Reste à étudier avant diffusion générale la répartition des suggestions, les protections contre les comptes complices, les objectifs d’amitié de longue durée, la localisation des textes et une collection géographique étendue. Les quotas, prix, paiements et accès Premium restent des exemples. Aucun achat réel activé. Les saisons, cycles de prestige, modes sociaux, îles et mondes 3D restent au stade de conception.

### Repères pour le prochain agent

| Sujet | Points d’entrée |
|---|---|
| Navigation et apparition du compagnon | `ui/shell/MainShell.kt`, `ui/shell/MatchoNavBar.kt`, `ui/tutorial/` |
| Profil, grade et galerie | `ui/profile/ProfileHeader.kt`, `ui/profile/ProfileScreen.kt`, `ui/matching/Gallery.kt` |
| Cartes et distance | `ui/matching/MatchingScreen.kt`, `ui/matching/Proximity.kt`, `data/api/Discovery.kt`, serveur `CardsController` et `MemberPlace` |
| Contacts et messages | `data/social/SocialHub.kt`, `ui/chat/`, `ui/friends/`, serveur `Contacts` |
| Selfie, vidéo et modération | `ui/selfie/`, `data/video/`, `ui/video/`, serveur `SelfieController`, `Incidents` et `MatchingService` |
| Règles d’intervention | [AGENTS.md](../AGENTS.md), [autonomie](AUTONOMIE.md), [design](DESIGN_MATCHO.md), passation technique locale, contrat `MATCHO-API.md` dans le dépôt serveur |

Les chemins Android du tableau sont relatifs à `app/src/main/java/com/example/mymatchapp/`. Le référentiel décrit les intentions. Le contrat local et les tests ciblés permettent de vérifier le comportement effectif. La passation locale est exclue de Git. Pour un autre poste, ce référentiel doit pouvoir se lire seul.

### Journal de décision

- **19 décembre 2026.** État existant récapitulé d’après la passation locale, notamment le fanion provisoire, la galerie, la démo et les protections du Matching.
- **24 décembre 2026.** Consolidation de la vision, du grade d’ancienneté, de la confidentialité, du compagnon astrologique et des hypothèses économiques. Aucun nouveau système de progression ou de paiement livré par cette rédaction.
- **Pour chaque décision ultérieure**, indiquer la date, le choix confirmé, la proposition remplacée et l’état d’implémentation. Corriger la section correspondante pour ne pas conserver deux règles contradictoires.

- **24 décembre 2026, réalisation.** Première version Android et Spring Boot de Mon univers. Les réglages initiaux sont documentés dans la section 9.
- **24 décembre 2026, décision.** Le propriétaire juge la miniature 3D logicielle insuffisante. Choix confirmé : compagnons en vrais modèles 3D animés (glTF, squelette et animations faites à la main) rendus sur GPU par Filament. Prototype livré avec un renard libre provisoire. **À trancher** : qui crée les douze compagnons originaux (artiste rémunéré après accord sur le coût, ou modèles libres retouchés dans Blender) et le style commun. Les personnages restent originaux, sans reprise de franchises existantes.
- **24 décembre 2026, décision.** Les compagnons 3D reprennent les douze Familiar existants (même design, mêmes couleurs, mêmes gestes de Pose.kt), générés par le code et rendus par Filament. Le renard générique est abandonné. La question d'un artiste reste ouverte pour une version plus détaillée, sans changer les personnages.
- **24 décembre 2026, décision.** Le propriétaire veut la 3D partout, y compris dans les interactions, sans 2D intermédiaire. Choix confirmé et livré : compagnon 3D dans tous les écrans, préparation du moteur pendant l'écran de démarrage. Les accessoires de voyage restent dessinés en 2D par-dessus pour l'instant.
- **24 décembre 2026, décision.** Le propriétaire trouve les jointures entre tête, corps et pattes peu professionnelles et veut un corps d'un seul tenant avec une texture de fourrure. Choix confirmé et livré : peau unique sculptée et déformée par squelette, matière fourrure procédurale, détails (yeux, cornes, accessoires) posés sur la peau. Les libellés ne mentionnent plus la « 3D ».
- **24 décembre 2026, décision.** Le propriétaire reporte toute la partie progression du compagnon (clic sur la mascotte, Mon univers, XP, défis, voyages, boutique, succès). Choix confirmé et livré : elle est archivée sur la branche locale `mascotte-defis-voyage-v1` et retirée de l’application. Restent la mascotte façon bulle de discussion qui réagit aux messages (joie, pensive, sommeil) et sa présence dans les rencontres du globe. Le serveur garde le module astral inchangé ; l’application n’appelle plus que la lecture (`visit`) et les réglages.
- **24 décembre 2026, précision.** Le propriétaire reporte aussi le compagnon dans la partie rencontre. Choix confirmé et livré : retiré du voyage sur le globe, de la célébration de match, des cartes et des réactions du Matching. Cette partie reste dans la branche `mascotte-defis-voyage-v1`.
- **24 décembre 2026, précision.** Le voyage animé sur le globe (avion vers le pays du partenaire) est aussi reporté. Choix confirmé et livré : pendant l’attente d’une rencontre vidéo, un écran à ondes affiche « On te trouve quelqu’un » puis « Nouvelle rencontre » et l’état de vérification. Le pays du partenaire n’y est plus annoncé. Le globe animé reste dans la branche `mascotte-defis-voyage-v1`. La vision « globe comme entrée emblématique » (section 1) est suspendue pour cette version.
- **24 décembre 2026, décision.** Le propriétaire met de côté tout le module Rencontrer (rencontre vidéo aléatoire) pour avancer sur le Matching et les interactions de la mascotte. Choix confirmé et livré : le globe animé est remis dans ce module (sans compagnon), le module complet est archivé sur la branche locale `rencontre-video-v1` (issue de `mascotte-defis-voyage-v1`), puis retiré de l’application. L’application compte quatre onglets : Matching (accueil, avec salutation, solde, notifications et étapes d’activation du compte), Messages, Amis, Profil. Les appels vidéo privés entre amis sont conservés. Les sections 2.2 et 2.4 sur le globe et la vidéo aléatoire décrivent la version archivée ; la vision « globe comme entrée emblématique » est suspendue jusqu’à nouvelle demande.
- **25 décembre 2026, décision.** Le propriétaire veut que la mascotte donne des conseils dans une bulle de pensée et s’endorme le soir. Choix confirmé et livré : message sans réponse, cadeau, match, rappel du coucher à 23 h 30 et sommeil de 0 h à 6 h, avec les limites de la section 4.3. Réglages locaux à l’appareil. Serveur inchangé.
- **25 décembre 2026, décision.** Le propriétaire veut plus d’interactions vivantes avec la mascotte. Choix confirmés et livrés : carnet pendant l’écriture, avion en papier, regard qui suit le doigt, chatouilles avec rire puis cœurs, caresse, saisons et fêtes, météo gratuite MET Norway appelée depuis l’application (pas de service payant ; abandon si coût). Proposition non retenue pour l’instant : passer la météo par le serveur Matcho avec un cache par zone (à reconsidérer si le nombre d’utilisateurs approche la limite de MET Norway, avec accord avant modification du backend).
- **26 décembre 2026, décision.** Le propriétaire veut une mascotte « le plus vivante possible ». Choix confirmés et livrés : bulle de discussion avec ✕ et éclatement en nuage de rêve, rappel après 1 h sans réponse, entrée par une porte avec salut, message du soir, danses, idées, chance du jour locale, lunettes de parrain au refus, regard rêveur à l’acceptation, pressentiment sur les profils proches dans Matching (réactive une partie de ce qui avait été reporté le 24/12). Fréquence modérée (8 par jour, 10 min). Centres d’intérêt : en attente d’accord pour le serveur. Voir §4.3.
- **26 décembre 2026, décision.** Après la comparaison avec Tinder et WhatsApp, le propriétaire demande la distance dans Matching, « en train d’écrire » et les notifications appli fermée, avec accord pour modifier le serveur. Choix confirmés et livrés : distance affichée et rayon 5–200 km (50 par défaut), position arrondie à 1 km ; indicateur de frappe lié à l’option « en ligne » ; Firebase Cloud Messaging (« le plus sûr et gratuit ») avec un message sans contenu. Remplace « filtre par pays seulement » pour les membres qui partagent leur position. Le projet Firebase reste à créer par le propriétaire. Voir §2.3 et §2.5.
- **26 décembre 2026, décision.** Avant la phase de tests réels, le propriétaire demande de retirer la démo de Matching et d’aligner la pastille « Près de moi ». Choix confirmés et livrés : démo supprimée (debug et release), pastille placée dans la barre du haut de Matching, à côté des favoris. Paiement local tunisien (D17, monétique) : explications données, aucune intégration sans accord sur les coûts.
- **27 décembre 2026, décision.** Le propriétaire veut « Continuer avec Google » en premier choix au login, avec accord pour modifier le serveur. Choix confirmés et livrés : liaison automatique par adresse identique ; nouveau compte avec pseudo, genre, naissance et pays (nom prérempli). Remplace le point « à trancher » sur la connexion Google. Voir §1.
- **27 décembre 2026, décision.** L’appli s’appellera Winek (Matcho était un nom de test). Choix confirmés : identifiant `com.winek.app`, renommage de tout ce que l’utilisateur voit ; code interne et serveur inchangés pour l’instant.
- **27 décembre 2026, décision.** Le propriétaire veut l’interface en français, arabe ou anglais, rien d’autre, pour le public tunisien. Choix confirmés : arabe standard simple, langue du téléphone et choix dans l’appli, livraison par étapes avec vérification en arabe sur émulateur. Étape 1 livrée le 27/12, étapes 2 et 3 livrées le même jour. Voir §1.
- **27 décembre 2026, décision.** Retrait du choix « Langue du téléphone » dans le menu ; sans choix explicite, la langue du téléphone s’applique si c’est le français, l’arabe ou l’anglais, sinon l’anglais (auparavant le français). Voir §1.
- **27 décembre 2026, décision.** Le propriétaire veut pouvoir « seulement appeler ». Choix confirmé et livré : appel vocal entre amis, avec accord pour modifier le serveur. Voir §2.4.

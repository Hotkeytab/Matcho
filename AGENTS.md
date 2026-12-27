# Développement de Matcho

Ces consignes concernent le client Android et ses futures évolutions. Respecter les demandes explicites de l’utilisateur. Ne pas lancer les fonctionnalités reportées à plus tard sans nouvelle demande.

## Autonomie

- Utiliser des dépendances gratuites sans abonnement, compte fournisseur ou facturation à l’usage. Préférer les bibliothèques libres maintenues, avec versions fixes dans le catalogue Gradle et licences compatibles avec la distribution. Si une demande nécessite un service payant, exposer le coût et attendre l’accord avant de l’intégrer.
- Privilégier les API Android et les composants déjà présents. Livrer dans l’APK les polices, cartes, modèles et ressources statiques nécessaires au premier démarrage lorsque c’est possible. Conserver les licences, la provenance et les empreintes des modèles. Vérifier la taille de l’APK et les performances avant d’ajouter des données volumineuses.
- Pour les fonctions réseau, privilégier les services de Matcho ou auto-hébergés. Prévoir des délais bornés, un état explicite et une reprise sans doublon. Une traduction indisponible laisse le texte original lisible. Une panne facultative ne doit pas bloquer les autres fonctions.
- Préserver les contrôles d’accès et de sécurité. En rencontre aléatoire, ne jamais afficher ni envoyer une image non validée si un filtre manque ou échoue. Ne pas transmettre de médias privés à un service d’analyse externe. Ne pas exposer de secrets dans l’APK, Git, les journaux ou les sauvegardes.

## Qualité et vérifications

- Respecter Kotlin, Compose Material 3, le cycle de vie, les performances et les conventions existantes. Conserver les fonctions utiles, l’accessibilité, les animations et la qualité visuelle. Ne pas remplacer un composant fonctionnel par un substitut moins fiable pour supprimer une dépendance.
- Pour les changements concernés, tester le parcours nominal, la perte de connexion, la reprise et les erreurs du composant local. Vérifier les changements d’interface et de caméra sur appareil ou émulateur quand disponible. Distinguer tests synthétiques et appel réel dans le bilan.
- Après un changement de dépendances, de versions, de modèles ou de ressources embarquées, mettre à jour la sauvegarde locale et vérifier la reconstruction hors ligne selon [le guide](docs/AUTONOMIE.md). Conserver la dernière sauvegarde validée jusqu’à réussite de la suivante.
- Garder hors de Git les archives binaires de compilation, caches, clés, données de comptes et réglages locaux. Ne pas confondre compilation hors ligne, disponibilité du serveur et fonctionnement de l’application sans Internet.

## Passation

Lire [la passation](docs/PASSATION.md) et [les règles produit](docs/REGLES_MATCHO.md) au début de chaque intervention. Lorsqu’une décision produit change, actualiser la section concernée du référentiel en distinguant les propositions des choix confirmés. Après chaque changement, la mettre à jour avec la date, les décisions prises avec l’utilisateur, les composants modifiés, les vérifications réellement effectuées et les points restant à examiner. Éviter les secrets, les identifiants de compte et les données personnelles.

# Infrastructure locale Matcho sur macOS

Les cinq services écoutent uniquement sur les interfaces de boucle locale. Le profil de développement habituel du backend reste indépendant. Versions testées avec Homebrew sur Apple Silicon le 25/12/2026, NGINX 1.31.11, Valkey 9.2.2, RabbitMQ 4.4.2, Prometheus 3.17.0 et Grafana 13.4.0. Prérequis supplémentaires, Java 17 et Python 3.9 ou supérieur. Les commandes ci-dessous partent de la racine du backend.

1. Lancer `python3 ops/local.py` dans un terminal. Garder ce terminal ouvert. L'initialisation de RabbitMQ peut prendre 20 secondes. Les journaux sont dans `.matcho-local/infra/logs`.
2. Dans un autre terminal, lancer `python3 ops/local.py check` pour tester les cinq outils avec une base H2 éphémère. Le test utilise les ports du nouveau profil. Ne pas exécuter pendant son utilisation. Le test s’arrête après vérification.
3. Pour passer au backend MySQL, arrêter l'ancienne instance 8081 entre deux sessions. Lancer `python3 ops/local.py backend` avec la configuration MySQL locale existante. Ne pas démarrer en parallèle deux instances sur la même base. Le script ne démarre pas le relais vidéo.
4. NGINX écoute sur http://127.0.0.1:18081 et relaie vers Spring sur 18082. Le client Android existant conserve son adresse. Pour un essai sur émulateur, utiliser le port 18081 de l’hôte via 10.0.2.2 dans la configuration de développement. Aucun accès depuis le réseau local.
5. Tableau de bord http://127.0.0.1:13000/d/matcho/matcho avec le compte admin et le mot de passe local généré dans `.matcho-local/infra/grafana.secret`. Prometheus écoute sur 19090 et collecte sur 19191. Les métriques ne passent pas par NGINX. Conserver les secrets dans le répertoire privé hors Git et ne pas les partager. Le tableau n’affiche des données récentes que si le profil est actif.
6. Arrêter le backend puis les services avec Ctrl+C dans leurs terminaux. Aucun démarrage automatique à la connexion.

## Garanties et limites

- MySQL reste la référence. Les appareils synchronisent leur boîte à la reconnexion. RabbitMQ envoie uniquement un identifiant de destinataire, un identifiant temporaire de processus et un type d'événement. File exclusive par instance, durée de vie de 15 s, capacité de 2 048 signaux. Une panne peut retarder un rafraîchissement distant. La file locale est bornée à 512. Les alertes locales restent actives.
- Valkey conserve uniquement les codes des langues prises en charge pendant cinq minutes, lorsque la traduction locale est activée. En cas de panne, interrogation directe de la liste des langues. Aucune traduction privée dans le cache.
- Les services, les données locales et les interfaces sans authentification supposent un poste de confiance. Ne pas exposer ces ports à Internet. Ne pas réutiliser cette configuration comme configuration de production.
- Un seul backend est déclaré. Avant répartition sur plusieurs serveurs, traiter la révocation des sessions, les quotas, la présence, les appels et les tâches planifiées entre instances. Vérifier les performances sous trafic mixte et la reprise après interruption de MySQL et RabbitMQ.

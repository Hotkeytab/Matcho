# Maintenir Matcho sans dépendance payante

## Ce qui reste disponible

| Élément | Emplacement | Effet d’une panne |
| --- | --- | --- |
| Polices, globe, avion et ressources de l’interface | APK | Pas de téléchargement au premier affichage. Android 7 utilise la police système. |
| Détection de visage et modèle de modération | APK | La vérification se fait sur l’appareil. Si le filtre échoue, les images de la rencontre aléatoire restent bloquées. |
| Comparaison facultative de la photo au selfie | Modèle Intel 0095 embarqué, 4 500 984 octets | Un échec de détection ou du modèle ne donne pas de badge photo. Le défi gestuel reste accessible. |
| Moteur 3D Filament, compagnons générés par le code, matériaux `assets/materials/*.filamat` | APK | Sans OpenGL ES 3 ou si le chargement échoue, les compagnons reviennent au dessin 2D (la Vue 3D à la miniature logicielle). |
| Notifications appli fermée | Firebase Cloud Messaging (gratuit, compte Google de l’équipe), `app/google-services.json` et clé de service serveur hors Git | Sans configuration ou en panne, les alertes n’arrivent que quand l’appli tourne (flux SSE). Le message ne contient que le type d’événement. |
| Connexion avec Google | Credential Manager et services Google Play du téléphone, client OAuth Web du projet Firebase, vérification par le serveur Matcho | Sans configuration le bouton est masqué ; en panne, la connexion par pseudo et mot de passe reste disponible. Aucun SDK Firebase Auth. |
| Moteur WebRTC | APK | La signalisation Matcho et, selon les réseaux, un relais TURN accessible restent nécessaires. |
| Comptes, conversations, médias et rencontres | Serveur Matcho et base de données | La sauvegarde Gradle ne restaure aucune donnée utilisateur. Prévoir des sauvegardes serveur séparées et tester leur restauration. |
| Traduction facultative | LibreTranslate côté serveur | Le message original reste disponible. |
| Codes de vérification et récupération du mot de passe | SMTP côté serveur | La livraison des codes nécessite un service de messagerie opérationnel. |

Les logiciels gratuits peuvent demander des ressources payantes en exploitation, notamment pour l’hébergement et le trafic TURN. Tester la modération avec des images de référence autorisées, différentes conditions de lumière et plusieurs téléphones. Les tests synthétiques seuls ne mesurent ni les faux positifs ni la fluidité d’un appel réel.

## Conserver une copie de compilation

Le client utilise les dépôts Gradle habituels par défaut. Pour une restauration hors ligne, le réglage `matcho.offlineRepo` remplace les dépôts des plugins et des bibliothèques par un répertoire Maven local. Il ne modifie aucun comportement du téléphone.

La dernière sauvegarde validée avec les duos est `.matcho-offline/20261228-205700/` (28/12/2026, 621 Mo, cache vide, ressources et bibliothèques ARM64 vérifiées). La précédente avec les instants animés est `.matcho-offline/20261228-202400/` (28/12/2026, 621 Mo, 825 fichiers, reconstruction depuis un cache vide avec le JDK 25 et contrôle ARM64 réussis). La sauvegarde précédente avec le logo Winek est `.matcho-offline/20261227-195809/` (27/12/2026, reconstruction hors ligne avec cache vide et contrôle ARM64 réussis). La précédente après les seuils de compliments est `.matcho-offline/20261227-190945/` (27/12/2026, reconstruction depuis un cache vide et contrôle ARM64 réussis). La sauvegarde après le déplacement des compliments est `.matcho-offline/20261227-185729/` (27/12/2026, reconstruction hors ligne depuis un cache vide et contrôle ARM64 réussis). La sauvegarde des compliments animés est `.matcho-offline/20261227-184038/` (27/12/2026, 621 Mo, reconstruction depuis un cache vide et contrôle ARM64 réussis). La précédente, avec Credential Manager 1.6.0 et Google ID 1.1.1 en plus (connexion Google), est dans `.matcho-offline/20261227-155030/` à la racine du projet (vérifiée le 27/12/2026, 621 Mo, 825 fichiers de dépendances, reconstruction hors ligne réussie depuis un cache Gradle vide). La copie antérieure, avec Firebase Cloud Messaging 26.0.3, est `20261226-221339/` (vérifiée le 26/12/2026, 619 Mo). Avant, avec Filament sans gltfio et les trois matériaux compilés (dont la fourrure `plush.filamat`), est `20261224-215115/` (vérifiée le 24/12/2026, sans earth.bin). Les plus anciennes, `20261224-203938/`, `20261224-201215/`, `20261224-190913/` et `20261218-213758/`, sont conservées. Elle comprend la distribution Gradle décompressée, les composants nécessaires aux tâches testées, leurs métadonnées et un inventaire SHA-256. Les empreintes détectent une altération par rapport à la copie initiale. Elles ne prouvent pas la provenance d’une copie reçue d’un tiers. Utiliser uniquement une sauvegarde de confiance.

Conserver séparément le code du projet avec ses ressources et le dossier de sauvegarde sur un autre support privé, en préservant les droits d’exécution. Ce dossier est ignoré par Git. Une copie sur le même disque protège contre la disparition d’un dépôt distant, mais pas contre la panne du disque. Les clés de signature et leur sauvegarde sécurisée restent distinctes.

## Vérifier et reconstruire

Environnement de référence sur Mac Apple Silicon, Python 3.9 ou supérieur, JDK 25 fourni par Android Studio, SDK Android avec plateforme 37.0 et outils de compilation 37.0.0. Ces outils doivent être installés séparément. Un autre système peut nécessiter d’autres binaires natifs. Exécuter depuis la racine du projet.

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
copie="$PWD/.matcho-offline/20261228-205700"
python3 tools/offline.py verify "$copie"
```

La commande compare les empreintes avant d’exécuter Gradle. Elle compile dans un dossier temporaire avec un répertoire utilisateur Gradle vierge, sans cache de construction, sans téléchargement du JDK et en mode hors ligne. Elle assemble les APK debug, de tests et release, exécute les tests unitaires et vérifie les ressources et moteurs ARM64 du paquet debug. Elle ne lance pas les tests sur téléphone. Les fichiers de ce contrôle temporaire sont supprimés à la fin.

Pour produire un APK à conserver dans `app/build/outputs/apk/`, après vérification de la copie, exécuter dans le même terminal

```sh
"$copie/gradle/bin/gradle" --offline -Pmatcho.offlineRepo="$copie/maven" \
  -Porg.gradle.java.installations.auto-download=false :app:assembleDebug
```

Pour tester avec un téléphone, configurer au besoin `-Pmatcho.apiUrl=...` vers un serveur Matcho accessible. La variante release utilise encore une URL d’exemple et exige une configuration de production et une signature avant publication.

## Actualiser après une évolution

Résoudre les versions retenues dans le cache Gradle normal, puis créer une nouvelle copie indépendante.

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:assembleRelease
nouvelle="$PWD/.matcho-offline/$(date +%Y%m%d-%H%M%S)"
python3 tools/offline.py save "$nouvelle" && python3 tools/offline.py verify "$nouvelle"
```

La première commande peut accéder aux dépôts. La sauvegarde utilise ensuite les fichiers déjà résolus par Gradle et refuse d’écraser une copie existante. Si une dépendance manque, compléter le cache puis recommencer dans un nouveau dossier. Conserver la copie précédente jusqu’à validation de la nouvelle. Si la structure du projet change, adapter la liste des modules et ressources dans `tools/offline.py`.

## Matériaux des compagnons 3D

Les fichiers `app/src/main/assets/materials/companion.filamat`, `companion_fade.filamat` et `plush.filamat` (corps unique en fourrure) sont compilés depuis `app/src/main/materials/*.mat`. Ils sont versionnés avec le projet : la compilation Gradle, y compris hors ligne, n’a pas besoin de l’outil. Après une modification des `.mat` ou un changement de version de Filament, recompiler avec le `matc` de la même version que la bibliothèque, puis mettre à jour les empreintes ci-dessous et la sauvegarde.

```sh
# Archive officielle filament-v1.82.0-mac.tgz (Apache-2.0), SHA-256 7e2b8e2994321b5d3b0bccdda72aec64851de95566cdb64409fc6288d79eaf61
cd app/src/main/materials
for n in companion companion_fade plush; do
  "$MATC" -p mobile -a opengl -o ../assets/materials/$n.filamat $n.mat
done
```

Empreintes SHA-256 au 24/12/2026 : `companion.filamat` 7c6ba3faa9a65ff039fd45ac095001bba1f7283c7f913b639fae9f9d0ea46ca2, `companion_fade.filamat` 3ce09a8e56166fb83c5500cde8a2f284c5a4e35a5d5e42950a2835a7f72f0fe2, `plush.filamat` eb116a2f4e8259ddc610c86ec2afb6c64125d1367e6a0bbd1977836f9b6be3c2.

## Comparaison photo et selfie

La source, la conversion du modèle Intel 0095, la licence Apache 2.0 et les réserves
sur les données d’entraînement figurent dans les ressources NOTICE.txt et licenses/intel0095.txt.
L’empreinte SHA-256 du fichier intel0095_float32.tflite est
`0dd1addf3b165e61b1f1a1a957eeeaf1b9ce0c33472d48faa52b92a4fc9a83a0`.
Le modèle est chargé localement uniquement avec consentement. Les deux comparaisons
doivent chacune atteindre 0,45 en similarité cosinus. Ce seuil expérimental ne correspond
pas à une probabilité. Avant déploiement, mesurer faux rejets et fausses acceptations
avec des paires de portraits consenties, différentes conditions et plusieurs téléphones.
Le badge repose sur une déclaration du client. Ne pas l’utiliser comme preuve d’identité
ou d’âge. Vérifier les conditions de diffusion et la protection des données avant publication.

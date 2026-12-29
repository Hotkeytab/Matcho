# Winek — recours sur l’âge et correspondance du portrait

27/12/2026 · Scénario de conception. Aucun envoi de selfie activé.

## Décision et limites

L’utilisateur souhaite un contrôle complémentaire après validation du modèle et un recours par formulaire privé sur un futur site Winek. Le site, le stockage et le transfert restent reportés. Les modalités ci-dessous sont proposées.

Aujourd’hui, le téléphone observe quatre gestes. Si le membre accepte la comparaison, il compare deux images de la caméra au portrait de profil. Le serveur vérifie la séquence et reçoit le résultat déclaré par le client. Il ne voit pas ces images et ne peut pas garantir leur provenance. Un visage ressemblant ne prouve ni l’identité civile, ni l’âge, ni qui a créé le compte.

## Parcours proposé

1. Vérifier côté serveur les conditions d’accès existantes et la date déclarée. Une estimation ne peut jamais annuler une restriction liée à cette date. Ouvrir une tentative liée au compte connecté et à la version du portrait.
2. Expliquer séparément les gestes, la comparaison et l’estimation locale. Recueillir l’accord correspondant. Conserver un parcours alternatif de recours. Ne jamais présenter le badge selfie comme un certificat de majorité.
3. Un seul visage, même suivi pendant les gestes, deux captures nettes de face. Si le visage change ou si la qualité est insuffisante, recommencer. Comparer les captures au portrait avec accord. Si elles divergent, proposer de corriger le portrait ou de contester la comparaison. Ne tirer aucune conclusion sur l’âge.
4. Si les captures correspondent, analyser localement ces mêmes images une fois le modèle validé. Un résultat incohérent, trop proche de la limite ou indisponible ne valide rien. Distinguer une panne technique d’un doute sur l’âge. Ne pas bannir automatiquement et ne pas permettre des essais illimités jusqu’à un résultat favorable.
5. Pour les fonctions réservées aux adultes, conserver la restriction côté serveur tant que le contrôle requis reste non résolu. Maintenir les accès de sécurité, le signalement, la suppression du compte et le recours. Un client modifié ou ancien ne doit pas pouvoir accorder lui-même un statut de majorité.
6. Si un recours est choisi, présenter un aperçu et le destinataire avant envoi. Réutiliser une seule capture de la tentative, jamais un fichier choisi librement. Si elle a été effacée, refaire la capture. Laisser annuler sans transfert et effacer les images temporaires. En l’absence du service, ne rien mettre en attente sur disque.

## Texte et contenu du formulaire à valider

« Nous n’avons pas pu confirmer que tu as 18 ans. Tu peux demander un examen privé par l’équipe Winek. Voici ce qui sera envoyé. » Afficher les données, le but, la durée de conservation et les modalités de contestation. Deux boutons « Annuler » et « Envoyer ma demande ». Prévoir les versions française, anglaise et arabe.

Le serveur déduit le compte de la session et crée une référence de dossier à usage limité. Le formulaire contient le motif, la référence du portrait, le justificatif minimal nécessaire et un commentaire facultatif. Pour un doute sur l’âge seul, privilégier une attestation 18+ vérifiable sans photo supplémentaire. Une personne qui examine un visage peut comparer deux portraits, mais ne peut pas certifier 18 ans à la vue du visage. Sans preuve suffisante, garder le dossier non résolu et offrir un réexamen. Ne pas demander une copie complète de pièce d’identité par défaut.

## Site privé et cycle de vie

- Transmission chiffrée uniquement au serveur Winek après accord explicite. Aucun prestataire d’analyse, e-mail avec pièce jointe, lien public, photo dans les journaux ou sauvegarde de média. Accès des modérateurs authentifiés, limité par rôle, dossier et finalité. Journaliser les accès et décisions sans image ni score.
- Le serveur vérifie la tentative et la version du portrait avant envoi et décision. Une tentative expirée, un changement de photo ou de compte invalide le dossier lié. Une reprise après coupure retrouve le même dossier sans doublon. Une demande en attente ne donne aucun droit supplémentaire.
- États proposés « En attente », « Complément demandé », « Accepté », « Refusé », « Expiré ». Distinguer le motif âge du motif portrait. Motiver le refus et proposer un second examen. Effacer les médias à la clôture ou à l’expiration selon une durée maximale affichée à fixer avant activation.
- Avant ouverture en Tunisie, valider le cadre applicable au traitement des visages et des données de mineurs, les modalités de consentement et d’effacement, la preuve de majorité acceptée, les habilitations et les délais de réponse.

## Critères avant activation

- Tester sur un jeu autorisé et représentatif, notamment les 16–17 ans et les 18–21 ans, plusieurs éclairages, carnations et téléphones. Mesurer séparément mineurs acceptés, adultes refusés et inconclusifs. Fixer les seuils acceptables avant les essais. Vérifier licence, intégrité des poids, taille APK, latence, mémoire et absence de fuite. Aucun seuil validé à ce jour.
- Vérifier les cas de rejeu, remplacement de portrait, retrait de consentement, modèle absent, perte du réseau, double envoi, accès non autorisé et suppression effective.
- [Intel 0013](https://github.com/openvinotoolkit/open_model_zoo/blob/master/models/intel/age-gender-recognition-retail-0013/README.md) ne couvre pas les enfants. [Kámárí v0](https://huggingface.co/Shinzmann/cnn-age-v0/blob/1d3098f801fc2944779bab06e94a528106036fed/benchmark_age_report_v0.md) annonce 31,69 % de mineurs classés adultes au seuil 18 sur son banc de test. L’export ONNX consulté référence un fichier de poids externe absent du dépôt. Ces résultats ne sont pas des tests Winek. Voir aussi [NIST IR 8525](https://pages.nist.gov/frvt/reports/aev/fate_aev_report_IR8525.pdf).

## Veille modèles du 28/12/2026 (propositions, rien d’intégré)

Recherche documentaire seulement : aucun modèle téléchargé, exécuté ni ajouté à l’APK. Chiffres déclarés par leurs auteurs, non mesurés par Winek. Aucun ne publie le taux de mineurs classés adultes au seuil 18.

| Modèle | Licence des poids | Taille | Précision déclarée | Freins |
|---|---|---|---|---|
| [dlib / Cydral ResNet-10](https://github.com/davisking/dlib-models), [export ONNX](https://github.com/mowshon/age-and-gender) | CC0 annoncé (à confirmer sur le fichier), données privées ~110 k images | petit (ResNet-10) | aucun chiffre publié | précision inconnue, à mesurer |
| [faceage-onnx](https://huggingface.co/imbcmdth/faceage-onnx) (DINOv3) | Apache-2.0 + licence DINOv3 (mention « Built with DINOv3 ») | ~612 Mo en fp16 | MAE 3,56 ans (LAGENDA), 2,85 ans pour 13–17 | beaucoup trop lourd pour l’APK et un téléphone moyen |
| [age-gender-prediction-ONNX](https://huggingface.co/onnx-community/age-gender-prediction-ONNX) (ViT-B) | Apache-2.0 annoncé, mais entraîné sur UTKFace (usage non commercial) | 86,8 M paramètres | MAE 4,5 ans (UTKFace) | provenance des données incompatible, lourd |
| [MobileAgeNet](https://arxiv.org/html/2604.17007v1) (CVPR 2026 W) | article CC0, poids non trouvés | 12,3 Mo en TFLite | MAE 4,84 ans (UTKFace) | poids introuvables, UTKFace |
| [InsightFace genderage](https://pypi.org/project/insightface/0.4) | recherche non commerciale | ~1 Mo | MAE 4,1 annoncé, 7–10 mesuré ailleurs | licence exclue |
| [MiVOLO](https://github.com/WildChlamydia/MiVOLO) | non confirmée | 27,4 M paramètres + détecteur | MAE 3,65 (LAGENDA) | export ONNX déconseillé, licence floue |

Constats : avec une erreur moyenne de 3 à 5 ans, un seuil à 18 laisserait passer beaucoup de 15–17 ans. Seul un seuil tampon (par exemple doute en dessous d’un âge estimé de 23 à 25 ans, renvoyé vers le recours) a un sens, comme les essais « Challenge 25 » du [NIST FATE AEV](https://pages.nist.gov/frvt/html/frvt_age_estimation.html). Piste proposée : mesurer hors appli, sur Mac, dlib/Cydral (léger, CC0) contre faceage-onnx (référence précise) sur un jeu public d’évaluation, en calculant mineurs classés « sans doute » et adultes renvoyés au recours selon le seuil. Licence du jeu d’évaluation à vérifier avant usage.

## Mesure hors appli du 29/12/2026 (test synthétique, rien d’intégré)

Accord de l’utilisateur pour mesurer sur un jeu public réservé à la recherche, sans entraînement ni intégration. Mesure sur Mac M1 Pro, environnement isolé `~/WinekAgeEval` (hors Git). Jeu [APPA-REAL](https://chalearnlap.cvc.uab.cat/dataset/26/description/) officiel, archive de 885 442 010 octets, sha256 e1c25af4…a307, âges réels. Visages fournis par APPA-REAL. « Accepté » signifie âge estimé supérieur ou égal au seuil, sans passer par le recours. Parties test + valid.

- dlib / Cydral (`age-v1.onnx` 10,8 Mo + repères 9,2 Mo, CC0, sha256 4f9f0075…ed1c, paquet age-and-gender 2.0.0). Détection propre au paquet, 11 % de visages non trouvés. Erreur moyenne 7,0 ans, 9,5 ans chez les 13–17 ans. Environ 5 ms par visage.
- faceage-onnx fp16 (612 Mo, sha256 b2e80478…cf70), référence seulement. Recadrage approché à 10 % de marge. Erreur moyenne 4,9 ans, 6,0 ans chez les 13–17 ans (2,85 annoncé sur LAGENDA). Environ 0,4 s par visage sur M1 Pro.

| Seuil | dlib : 13–17 acceptés | dlib : 18–24 au recours | faceage : 13–17 acceptés | faceage : 18–24 au recours | faceage : 25+ au recours |
|---|---|---|---|---|---|
| 18 | 86,6 % | 2,7 % | 77,3 % | 4,1 % | 0,3 % |
| 21 | 77,8 % | 7,2 % | 51,5 % | 11,5 % | 1,0 % |
| 23 | 61,5 % | 15,8 % | 31,1 % | 22,9 % | 2,5 % |
| 25 | 47,3 % | 28,5 % | 15,9 % | 41,4 % | 5,3 % |
| 28 | 25,5 % | 49,6 % | 4,9 % | 69,5 % | 13,5 % |
| 30 | 13,8 % | 64,5 % | 2,7 % | 83,7 % | 21,3 % |

Conclusion : aucun des deux ne remplit les critères proposés (2 % de mineurs acceptés au plus, 90 % des 25 ans et plus acceptés). dlib est écarté. faceage n’approche 2 % qu’au seuil 30, avec 84 % des 18–24 ans et 21 % des 25 ans et plus envoyés au recours, et reste trop lourd pour un téléphone. Limites : photos publiques variées et non des selfies de face, 264 adolescents seulement, origines peu diverses, recadrage approché pour faceage, contamination possible si un modèle a vu APPA-REAL à l’entraînement. Images et modèles supprimés après la mesure ; scripts et tableaux d’âges conservés dans `~/WinekAgeEval`.

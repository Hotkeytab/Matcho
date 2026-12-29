# Winek — tests à faire

Liste des vérifications qui n'ont pas encore été faites pour de vrai. Les tests automatiques passent, mais
ces points demandent un vrai téléphone, deux comptes ou un serveur en ligne. Cocher chaque point une fois testé,
avec la date. Source : les sections « Non vérifié » de [la passation](PASSATION.md). Créé le 29/12/2026.

Matériel utile : deux téléphones (ou un téléphone et l'émulateur), deux comptes amis, un compte de test
jetable, le serveur local lancé (`./.matcho-local/start.sh`).

## 1. Protection des mineurs

- [ ] Écrire « j'ai 15 qns » (avec faute) dans une discussion → un ticket « Présumé mineur » apparaît.
- [ ] Écrire « je suis au collège » → ticket ; écrire « quand j'étais au collège » → aucun ticket.
- [ ] Mots sexuels seuls entre deux adultes → aucun ticket.
- [ ] Indice de minorité + mot sexuel dans la même conversation → ticket en priorité haute (HIGH).
- [ ] Ticket créé par un vrai message entre deux téléphones, avec l'extrait des 10 derniers messages (photos et vocaux affichés « [photo] », « [vocal] »).
- [ ] Texte écrit pendant une rencontre vidéo → ticket.
- [ ] Signalement « Personne mineure » depuis l'appli → ticket.
- [ ] 3 tickets (ou 2 avec priorité haute) → compte suspendu, déconnecté, rencontre en cours coupée.
- [ ] Écran de connexion d'un compte suspendu : message « Ton compte est suspendu en attendant une vérification de l'équipe Winek. » (connexion classique et Google), dans les trois langues.
- [ ] Mauvais mot de passe sur un compte suspendu → message habituel « identifiants incorrects ».
- [ ] Réactivation par l'administration → le compte peut se reconnecter.
- [ ] Faux positifs sur de vraies conversations (noter les phrases qui déclenchent à tort pour régler `MinorSignals`).

## 2. Réservé aux 18 ans et plus

- [ ] Supprimer son compte depuis l'appli (écran 18+).
- [ ] Supprimer un compte « riche » (messages, amis, mascotte) et vérifier la base.
- [ ] Un adulte qui écrit à un ami mineur : message reçu (aujourd'hui « Accès refusé » générique).

## 3. Mascottes, jeux et cadeaux entre deux téléphones

- [ ] Jeux à deux (ballon, corde, etc.) : l'ami voit la même partie et le même gagnant.
- [ ] Chifoumi et les six duels : réponse de l'ami et révélation sur le second téléphone.
- [ ] Rendu visuel des animations dans la discussion (captures bloquées : regarder à l'œil).
- [ ] Gestes, cadeaux et compliments animés reçus par l'ami, aussi après coupure réseau et mise en veille.
- [ ] Changement de réseau, clavier ouvert, petit écran.
- [ ] Seuils des compliments après une heure réelle.
- [ ] Mascotte : Gémeaux, Lion, Scorpion, Poissons, œuf, choix des 12 signes sur un téléphone d'entrée de gamme.
- [ ] Dessin 2D de secours (téléphones sans OpenGL ES 3) et emblèmes des signes sur le Samsung.

## 4. Appels

- [ ] Appel vocal réel entre deux téléphones, avec casque et Bluetooth.
- [ ] Appel vidéo privé entre amis.

## 5. Langues et affichage

- [ ] Toute l'appli en arabe (droite à gauche), relue par une personne arabophone.
- [ ] Menu à trois langues ; téléphone en français et en arabe.
- [ ] Android 7 à 12 (seul Android 14 a été testé).
- [ ] Icône Winek sur différents lanceurs (dont icônes monochromes), mode sombre sur téléphone.

## 6. Médias et autres

- [ ] Photo prise avec l'appareil photo du téléphone, panneau émojis.
- [ ] Vocaux : autorisation du micro, envoi et reprise entre deux comptes.
- [ ] Enregistrement d'écran bloqué dans les discussions ; visionneuses portrait et galerie.
- [ ] Météo réelle de la mascotte (autorisation de position).
- [ ] Vibrations de la mascotte sur un vrai téléphone.
- [ ] Notifications : cloche, carte « Active ton compte ».

## 7. Avant la mise en ligne

- [ ] Serveur déployé : tout ce qui précède refait sur le vrai serveur.
- [ ] Mise à jour de la base MySQL en ligne (nouvelles tables `safety_ticket`, `safety_weak_signal`).
- [ ] Plusieurs serveurs en même temps (relais des gestes et des messages).
- [ ] Charge : beaucoup de messages à la fois (la file d'analyse des mineurs ne doit pas bloquer).

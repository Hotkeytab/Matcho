# Couleurs et ergonomie de Matcho

## Ce que les recherches nous apprennent

- [Google Design, études Material 3 Expressive](https://design.google/library/expressive-material-design-google-research) rapporte que les participants ont plus souvent jugé les interfaces expressives accueillantes et dynamiques. La taille, la forme, la couleur et le mouvement ensemble permettent de guider le regard. Sur l’accueil, la caméra est le seul grand bouton animé.
- [Android, rôles des couleurs](https://developer.android.com/design/ui/mobile/guides/styles/color) conseille d’associer chaque couleur de surface à une couleur de contenu et de préparer des variantes claires et sombres. Les teintes ci-dessous sont un choix propre à Matcho. Les recommandations consultées ne prescrivent aucune teinte particulière aux réseaux sociaux.
- [Android, accessibilité](https://developer.android.com/guide/topics/ui/accessibility/apps) recommande au moins 4,5 pour 1 pour le petit texte, 3 pour 1 pour le grand texte et des cibles tactiles de 48 × 48 dp ou plus. Sur un fond animé, vérifier aussi les zones les plus claires et les plus sombres. Un indicateur de sélection doit garder un repère de forme ou de texte.
- [Kate Moran, Nielsen Norman Group](https://www.nngroup.com/articles/aesthetic-usability-effect/) explique que l’attrait visuel peut influencer le jugement sur la facilité d’utilisation. Tester les gestes avant de demander si la palette plaît.

## Exemples du secteur

[COLLINS pour Match](https://wearecollins.com/case-studies/match/) a travaillé sur la sincérité des profils et des échanges. [Tinder](https://ca.tinderpressroom.com/2023-11-20-TINDER-INTRODUCES-DATING-BEYOND-PHOTOS-WITH-A-NEW-SUITE-OF-FEATURES) a choisi de souligner les gestes et le moment du match par des animations. Ces deux retours de conception illustrent des objectifs différents. Pour Matcho, les effets les plus visibles accompagnent la rencontre et les cœurs réciproques. La liste de discussions donne la priorité aux visages et aux messages.

## Palette retenue : Corail Romance (choisie le 26/12/2026)

Choisie par l'utilisateur parmi trois maquettes (`docs/maquettes/maquettes.html`, variante B). Remplace l'ancienne palette indigo, océan et menthe.

| Usage | Teintes | Règle |
| --- | --- | --- |
| Boutons, onglet sélectionné, messages envoyés | Framboise foncée `#C2255C` → orange brûlé `#C2410C` (framboise `#D6336C` en accent) | Dégradé avec contenu blanc (5,2 à 5,7:1) |
| Texte d'accent sur crème | Framboise profonde `#AD1F53` | 6,4:1 |
| Décor | Abricot `#FF995C`, pêche `#FFC7A6`, rose poudré `#FFD6E0`, rose `#FFB1C8` | Petits accents et halos, sans texte blanc superposé |
| Fond et texte | Crème `#FFF6F0` et prune `#3A1F4D` en clair ; nuit prune `#1C0F24` en sombre | Garder les portraits et le texte au premier plan |
| États | Vert, rouge, ambre | Présence et réussite, erreurs et fin d’appel, pièces |

Les couleurs de grade d'ancienneté (bronze → légendaire), des cadeaux et des signes de la mascotte gardent leur propre teinte : elles portent un sens.

## Discussion « Encoche » (choisie le 26/12/2026)

Maquette `docs/maquettes/discussion-encoche.html`, variante « a · crème sur blanc ». Écran blanc, panneau crème `#FFEEE4` au motif pyjama framboise, liseré framboise léger et ombre douce. Le coin haut de fin du panneau est entaillé (angle arrondi puis angle inversé) pour loger les boutons ronds cerclés de framboise (appel vidéo, menu). En sombre : panneau prune sur fond presque noir. Code : `ui/chat/ChatPanel.kt` (`EncocheShape`).

## Vérification avec de nouveaux utilisateurs

Demander de lancer une rencontre, de retrouver une personne après un balayage, puis de trouver le signalement. Observer le premier geste et les hésitations. Demander ensuite ce qui paraît accueillant, froid ou difficile à lire. Comparer les modes clair et sombre. Les tests de contraste et de navigation ne mesurent pas la préférence des utilisateurs.

## Amis : sans cadre, liste ou grille (26/12/2026)

Les personnes de l'onglet Amis (amis, demandes, rencontres) ne sont plus dans des cartes de verre encadrées : comme dans Messages, chaque ligne est posée sur le fond, avec un avatar de 56 dp et un séparateur fin (`outlineVariant`, 36 %) aligné sur le texte. Un bouton en haut à droite bascule entre **liste** et **grille** (colonnes adaptatives d'au moins 150 dp, avatar de 84 dp centré, nom, statut et actions dessous). Le choix est gardé sur le téléphone (`friends_ui` / `grid`), jamais envoyé au serveur.

## Navigation entre onglets (26/12/2026)

`HorizontalPager` : la page suivante pousse l'ancienne et suit le doigt (ressort 0,82 / 420). La pastille active de `MatchoNavBar` glisse de 18 dp avec le doigt (lecture dans la phase de dessin, sans recomposition). Pas de glissement depuis Matching.

## Barre de navigation flottante (26/12/2026)

La pilule garde son contour dégradé, sans halo coloré qui déborde : ombre courte et neutre juste dessous (prune 14 % en clair, 45 % en sombre, rayon 14 dp, décalage 6 dp). La barre système Android est transparente, même en navigation à trois boutons (`enableEdgeToEdge` avec `SystemBarStyle.auto(transparent, transparent)` et `isNavigationBarContrastEnforced = false`) : le fond de l'écran continue sous les boutons et la pilule flotte, sans bande blanche.

La barre flotte au-dessus des onglets : le contenu passe dessous, sans ligne de coupe ; chaque onglet réserve en fin de contenu la hauteur `LocalTabBarInset` (88 dp + barre système). Pilule à 95 % d'opacité.

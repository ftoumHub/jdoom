# JDoom

Clone de Doom en Java 21 / Swing pur, sans dépendance d'exécution. Les graphismes, sons et cartes
viennent de [Freedoom](https://freedoom.github.io) (assets libres, licence BSD, compatibles avec
le format WAD de Doom), lus directement depuis `freedoom1.wad`.

## Lancer

```bash
mvn package                      # télécharge Freedoom (une fois) + compile + tests
java -jar target/jdoom-0.11.0.jar                 # écran titre et menu
java -jar target/jdoom-0.11.0.jar --map E2M1      # directement dans un niveau
java -jar target/jdoom-0.11.0.jar --nomonsters    # visite sans monstres
java -jar target/jdoom-0.11.0.jar --skill 4       # E1M1 en difficulté 1 à 5 (3 par défaut, 5 = cauchemar)
java -jar target/jdoom-0.11.0.jar --fullscreen    # démarre en plein écran
java -jar target/jdoom-0.11.0.jar --lowres        # 320×200 comme Doom (640×400 par défaut)
java -jar target/jdoom-0.11.0.jar --nosmooth      # sprites et arme d'origine, sans affinage
java -jar target/jdoom-0.11.0.jar --soundfont gm.sf2   # instruments de la musique (banque SoundFont)
java -jar target/jdoom-0.11.0.jar --nointerp      # 35 images différentes par seconde, comme Doom
java -jar target/jdoom-0.11.0.jar --fps 120       # cadence d'affichage (par défaut : celle de l'écran)
java -jar target/jdoom-0.11.0.jar --bench E4M9    # mesure : temps de calcul par image, monstres réveillés
java -jar target/jdoom-0.11.0.jar --grid          # le prototype en grille du palier 1
```

Le WAD est cherché dans cet ordre : `--wad <chemin>`, `-Djdoom.wad=…`, `$JDOOM_WAD`,
`./freedoom1.wad`, `./wad/freedoom1.wad`, `target/freedoom/freedoom-0.13.0/freedoom1.wad`
(téléchargé par Maven), puis `~/.jdoom/freedoom1.wad`.

Capture sans fenêtre : `java -jar target/jdoom-0.11.0.jar --map E1M1 --screenshot shot.png` (sans
`--map`, c'est l'écran titre qui est capturé).

Les réglages du menu (sensibilité de la souris, volumes, messages) sont gardés dans
`~/.jdoom/jdoom.cfg`, comme la résolution, l'affinage des sprites, la correction gamma
(`usegamma`), l'interpolation (`interpolate`) et la cadence maximale (`max_fps`, 0 = l'écran).

## Affichage

- **640×400 par défaut**, 320×200 en option (F5, `--lowres`). Seule la géométrie gagne en
  finesse : textures, sprites et palettes sont ceux de Doom, et l'éclairage selon la distance
  est calculé à l'échelle 320 pour garder la même pénombre. L'interface (arme, barre d'état,
  menus) est agrandie ×2 pixel pour pixel. Une image prend environ 2,5 ms au lieu de 1,5.
- **Sprites et arme affinés** (monstres, objets, projectiles, arme et son éclair ; l'arme en
  640×400 seulement ; `--nosmooth` pour les désactiver) :
  l'algorithme de pixel art Scale2x, appliqué deux fois, adoucit les contours en escalier sans
  flou ni nouvelle couleur — chaque pixel reste dans la palette de Doom, la lumière s'applique
  comme avant. Chaque image est agrandie ×4 au premier affichage puis gardée en mémoire.
- **Images entre deux tics** (0.11) : le jeu avance toujours par tics de 1/35 s, mais l'image
  suit la fréquence de l'écran (60, 144 Hz…) ; monstres, projectiles, portes, ascenseurs, murs
  qui défilent et arme sont dessinés au point où ils en sont entre deux tics, le joueur et la
  souris l'étaient déjà. Le dessin ne touche jamais à la partie : elle reste identique tic pour
  tic (`--nointerp` pour l'aspect saccadé d'origine).
- **Correction gamma** (F12, F11 dans Doom) : les 5 niveaux de Doom, tables de v_video.c.
- **Performance** : `--bench E4M9` (434 monstres réveillés) mesure 3,3 ms par image en
  640×400 (99 % des images sous 6,6 ms) et 1,4 ms en 320×200, soit environ 300 images/s
  tenables pour 60 demandées. La touche I affiche les images par seconde en jeu.

## Commandes

| Action | Touches |
|---|---|
| Avancer / reculer, pas de côté | Z Q S D (ou W A S D), flèches haut / bas |
| Tourner | ← / →, ou la souris (capturée en jeu, relâchée dans les menus) |
| Tirer | Ctrl ou clic gauche |
| Utiliser (portes, interrupteurs) | Espace ou E |
| Armes | 1 à 7 (rangée du haut, AZERTY ou QWERTY) |
| Courir | Maj |
| Carte | Tab (molette ou + / − pour zoomer, F vue d'ensemble) |
| Infos (monstres, objets, secrets, images/s) | I |
| Menu (nouvelle partie, options, quitter) | Échap ; ↑ ↓ Entrée, ← → pour les réglages, Retour arrière |
| Pause | Pause ou P |
| Sauvegarder / charger | F2 / F3 (ou par le menu) |
| Sauvegarde / chargement rapides | F6 / F9 |
| Plein écran / fenêtre | F11 ou Alt+Entrée |
| Résolution 640×400 / 320×200 | F5 (ou Options → Détail graphique) |
| Correction gamma (5 niveaux) | F12 |
| Passer les comptes de fin de niveau | Espace, Ctrl, E ou clic |
| Niveau suivant / précédent (mise au point) | Page↓ / Page↑ |

L'image garde le rapport 4:3 d'origine, avec des bandes noires si l'écran ou la fenêtre
(redimensionnable) est plus large ou plus haut.

## Déroulé d'une partie (0.8)

Comme dans Doom, avec les images d'origine de Freedoom (lumps `M_*`, `WI*`) :

- **Écran titre** (TITLEPIC, puis CREDIT) ; une touche ouvre le **menu** : nouvelle partie
  (choix de l'épisode puis de la difficulté, confirmation pour le Cauchemar), options (fin de
  partie, messages, sensibilité de la souris, volume des effets et de la musique), « Read This! »,
  quitter (avec un des messages de Freedoom, traduit). Le jeu s'arrête quand le menu est ouvert.
- **Fin de niveau** : pourcentages de monstres, objets et secrets qui défilent au son du pistolet,
  temps et temps de référence de Freedoom, puis la carte de l'épisode et le niveau suivant. On
  garde armes, munitions et santé ; sorties secrètes vers ExM9 et retour.
- **Fin d'épisode** après ExM8 : texte de Freedoom traduit en français, écrit lettre par lettre,
  puis l'image de fin (défilement et « TO BE CONTINUED » pour l'épisode 3).
- **Fondu** (le « melt » de Doom) entre deux écrans ; **pause** ; **souris capturée** en jeu.

## Sauvegarde (0.9)

Six emplacements, comme dans Doom, avec le nom qu'on tape (24 caractères) ; F6 / F9 pour la
sauvegarde et le chargement rapides. Les fichiers `doomsav0.dsg` à `doomsav5.dsg` sont dans
`~/.jdoom/saves`. Tout l'état est gardé : secteurs et mécanismes en cours (portes, ascenseurs,
lumières, interrupteurs), monstres avec leur cible, projectiles, joueur, et le hasard de Doom.
Recharger une partie sauvegardée en plein combat redonne exactement la même suite. Comme dans
Doom, une sauvegarde ne se relit qu'avec la version du jeu qui l'a écrite.

## Musique (0.10)

Chaque niveau a sa musique, celle de Freedoom (lumps `D_E1M1`…), jouée par le synthétiseur MIDI
de Java (`javax.sound.midi`), sans rien installer. Comme dans Doom : le thème du titre une fois,
la musique du niveau en boucle (une mort ou un chargement sur la même carte ne la relance pas),
celle de fin de niveau, celle de fin d'épisode puis du lapin de l'épisode 3 ; la pause l'arrête,
le menu non. Le volume se règle dans Options → Volume du son (0 à 15, 8 par défaut).

- Les morceaux au format MUS de Doom sont convertis en MIDI à la volée (ceux de Freedoom sont
  déjà en MIDI).
- Les instruments par défaut de Java sont sommaires : pour un meilleur rendu, donner une banque
  General MIDI au format SoundFont (`--soundfont fichier.sf2`, réglage `soundfont` de
  `jdoom.cfg`, ou simplement `~/.jdoom/soundfont.sf2`) — par exemple GeneralUser GS ou FluidR3_GM.
- Épisode 4 : Doom y rejouait des morceaux des épisodes 1 à 3 ; Freedoom a ses propres morceaux,
  qu'on joue.

## Combat (0.6)

Les acteurs reprennent info.c, p_enemy.c, p_pspr.c, p_inter.c et p_map.c :

- **Monstres de Doom 1** : zombie, sergent, imp, démon, spectre (flou), âme perdue, cacodémon,
  baron, cyberdémon, spider mastermind — avec leurs états, vitesses, points de vie, chances de
  douleur, sons et variantes de cris. Ils guettent (vue, bruit des tirs propagé de secteur en
  secteur), poursuivent sur 8 directions, contournent, ouvrent les portes, attaquent au corps à
  corps ou à distance, ripostent contre qui les blesse, lâchent chargeur ou fusil en mourant,
  finissent en bouillie sous un broyeur.
- **Armes** : poing, tronçonneuse, pistolet, fusil à pompe, mitrailleuse, lance-roquettes,
  plasma, BFG 9000 — cadences, dispersion, éclairs, visée automatique verticale, changement
  d'arme et choix automatique quand les munitions manquent.
- **Projectiles et explosions** : boules de feu, roquettes, plasma, BFG et son souffle de 40
  rayons, barils, dégâts de zone `128 − distance` ; le recul pousse ce qui est touché.
- **Bonus** : santé, armures (1/3 ou 1/2 absorbé), munitions, sac à dos, clés, invulnérabilité,
  berserk, invisibilité, combinaison, carte, lunettes.
- **Barre d'état** complète avec le visage (douleur, tête tournée vers l'attaquant, rage),
  palettes rouge / jaune / verte, négatif d'invulnérabilité, sols qui blessent, déclencheurs au
  tir, fin d'E1M8 quand les barons meurent. Mort : Espace pour recommencer le niveau.
- Une grille de cases de 128 unités (l'équivalent du BLOCKMAP) accélère collisions, tirs et
  lignes de vue.

## Fidélité du gameplay (0.7)

- **Hasard d'origine** : la table de 256 octets de m_random.c (`P_Random` pour le jeu, `M_Random`
  pour le visage de la barre d'état), partagée par les acteurs et les lumières, remise à zéro en
  début de partie. Deux parties jouées pareil se déroulent exactement pareil.
- **Difficultés** (`--skill 1..5`) : objets de la carte filtrés par difficulté ; *Trop jeune pour
  mourir* divise les dégâts reçus par deux ; munitions doublées en 1 et 5 ; en *Cauchemar*, démons
  deux fois plus vifs, boules de feu à 20 unités/tic, monstres sans temps de réaction qui tirent
  sans répit et réapparaissent 12 s au moins après leur mort.
- **Combats entre monstres** : un monstre blessé par un autre se retourne contre lui (sauf les
  projectiles d'une même espèce, qui explosent sans blesser) ; ses victimes comptent pour le joueur.
- **Âme perdue** : charge, morsure de 3 × (1 à 8), arrêt au premier obstacle, rebond au sol.
- **Invisibilité** : l'arme devient floue et clignote dans les 4 dernières secondes.
- **Grille des objets** façon BLOCKMAP : collisions, tirs, ramassages et explosions ne regardent
  que les cases voisines. Tous monstres réveillés, un tic d'E4M9 (359 monstres) passe de 1,0 à
  0,34 ms, et d'E2M9 de 0,48 à 0,31 ms.

## Se promener en 3D dans les cartes du WAD

```bash
java -jar target/jdoom-0.11.0.jar --map E1M1
```

Rendu 3D des 36 cartes de Freedoom par parcours de l'arbre BSP du WAD, à la manière de Doom :

- murs en biais, hauteurs de sol et de plafond libres, parties haute/basse des ouvertures,
  alignement des textures (drapeaux *upper/lower unpegged*, décalages des sidedefs) ;
- lumière par secteur combinée à la distance (tables `scalelight` / `zlight` de r_main.c),
  « fake contrast » des murs est-ouest / nord-sud ;
- ciel de l'épisode (SKY1 à SKY4), flats et textures animés (nukage, eau, lave, cascades…) ;
- textures transparentes des lignes à deux côtés (grilles, grillages, barreaux) ;
- objets de la carte (monstres, armes, bonus, décor) avec 8 rotations, découpés par les murs ;
- gravité, marches lissées (`P_CalcHeight`), balancement de la tête et de l'arme.

`Espace` (ou `E`) utilise : portes, interrupteurs. `Tab` bascule entre la vue 3D et l'automap ;
`I` masque les infos.

### Mécanismes des cartes

Les cartes vivent comme dans Doom, au rythme de 35 tics par seconde et avec les vitesses
d'origine (p_doors.c, p_plats.c, p_floor.c, p_ceilng.c, p_lights.c, p_switch.c, p_telept.c) :

- **portes** manuelles, à clé (cartes et crânes), à interrupteur, au passage ; rapides
  (*blazing*) ; qui se rouvrent si le joueur est dessous ; fermeture différée (secteurs 10 et 14) ;
- **ascenseurs** (descend, attend 3 s, remonte), plates-formes perpétuelles, le joueur est
  porté par le sol qui bouge ;
- **sols** qui montent ou descendent (vers le voisin le plus haut, le plus bas, le suivant…),
  avec changement de flat, **escaliers** qui se construisent marche par marche ;
- **plafonds** qui descendent, **broyeurs** (qui repartent vers le haut tant qu'il n'y a pas de dégâts) ;
- **interrupteurs** SW1 ↔ SW2 avec retour après 1 s pour les réutilisables, et leur son ;
- **téléporteurs**, **sorties** normales et secrètes avec l'enchaînement des niveaux de Doom ;
- **lumières** qui clignotent, stroboscopes, lueurs, flammes ; **murs défilants** ;
- **clés** ramassables et affichées en haut à droite, **secrets** comptés.

Pas encore : les déclencheurs au tir (G1/GR) et les dégâts des sols, qui viendront avec le combat.

Différences assumées avec le moteur d'origine : sols et plafonds tracés colonne par colonne plutôt
qu'en *visplanes*, et sprites découpés par une pile de fenêtres par colonne plutôt que par les
silhouettes des *drawsegs*. Le rendu est identique, le code plus court ; une image prend ~1 ms.

## Automap et règles de déplacement

```bash
java -jar target/jdoom-0.11.0.jar --map E1M1
# ou
mvn compile exec:java -Dexec.args="--map E1M1"
```

Vue de dessus des 36 cartes de Freedoom (E1M1 à E4M9), dans les couleurs de l'automap de Doom :
murs pleins en rouge, marches en brun, changements de plafond en jaune, passages plats en gris,
portes à clé dans la couleur de la clé, objets en triangles (verts = monstres, bleus = bonus,
orange = armes). Le secteur courant, trouvé en descendant l'arbre BSP du WAD, est surligné en blanc.

Déplacement avec les règles de Doom : rayon 16, marche de 24 unités au plus, 56 unités de hauteur
libre. Les portes sont donc fermées pour l'instant.

| Action | Touches |
|---|---|
| Bouger / tourner | ZQSD, flèches, Maj pour courir |
| Zoom | molette, + / − (ou E / R) |
| Carte suivante / précédente | N / P (ou Page↓ / Page↑) |
| Vue d'ensemble | F ou Tab |
| Objets / grille | T / G |

## Commandes du niveau en grille

| Action            | Touches                         |
|-------------------|---------------------------------|
| Avancer / reculer | Z / S (ou W, ↑ / ↓)             |
| Pas de côté       | Q / D (ou A / D)                |
| Tourner           | ← / →                           |
| Tirer             | Espace ou Ctrl                  |
| Courir            | Maj                             |
| Carte             | Tab                             |
| Recommencer       | R (après mort ou victoire)      |
| Quitter           | Échap                           |

## Ce qui reprend Doom

- **Rendu** : 320×200 indexé en palette, éclairage par `COLORMAP` selon la distance, « fake contrast »
  des murs, FOV 90°, murs de 128 unités et œil à 41, pixels 1,2× plus hauts (affichage 4:3).
- **Palettes** `PLAYPAL` : flash rouge quand on est touché, jaune au ramassage d'un bonus.
- **Sprites** à 8 rotations (`TROOA2A8` = rotation 2, et 8 en miroir), offsets du WAD, frames plein
  éclairage (boules de feu, explosions).
- **Pistolet** : séquence A-B-C-B en tics (1/35 s), flash `PISFA0`, dispersion au tir continu,
  balancement de l'arme et de la tête.
- **Imp** : 60 PV, painchance 200/256, boule de feu esquivable (10 unités/tic) ou griffes au contact.
- **Barils** : explosion avec dégâts de zone `128 − distance`, réactions en chaîne.
- **Barre d'état**, visage, police `STCFN`, automap, sons DMX positionnés.

## Architecture

| Classe            | Rôle |
|-------------------|------|
| `wad.Wad`         | Lecture du répertoire de lumps |
| `wad.Picture`     | Décodage du format patch (posts, tall patches) |
| `wad.Assets`      | Palettes × COLORMAP, textures composées (PNAMES/TEXTURE1), flats, sprites, sons DMX |
| `wad.Sprites`     | Frames × 8 rotations, miroirs |
| `Level` / `GameMap` | Niveau ASCII, collisions, lancer de rayon DDA |
| `Game` / `Entity` / `Player` | Logique : IA, projectiles, dégâts, bonus |
| `Renderer`        | Sol/plafond, murs, sprites, arme |
| `Hud`             | Barre d'état, messages, automap |
| `map.MapLoader` / `map.DoomMap` | Lumps de carte (THINGS, LINEDEFS, SIDEDEFS, VERTEXES, SEGS, SSECTORS, NODES, SECTORS), vérification des références, descente du BSP |
| `map.ThingTypes`  | Catalogue des types d'objets |
| `MapExplorer` / `AutomapView` | Déplacement (collisions, gravité), automap |
| `world.World` | État vivant de la carte (hauteurs, lumières, textures, clés), tics, utilisation, franchissement |
| `world.Doors` / `Plats` / `Floors` / `Ceilings` | Portes, ascenseurs, sols et escaliers, plafonds et broyeurs |
| `world.Specials` | Table des actions de lignes de Doom 1 (S1, SR, W1, WR, portes manuelles) |
| `render.RenderMap` | Vue de rendu sur le monde : segs, textures, animations, ciel, hauteurs interpolées entre deux tics |
| `render.StatusBar` | Barre d'état, visage, palettes d'écran |
| `play.Info` / `State` / `MobjType` / `Weapon` | Transcription d'info.c : états, monstres, projectiles, objets, armes |
| `play.GameLevel` | Acteurs d'un niveau : création, machine à états, tics, bruit, écrasement |
| `play.Physics` | P_CheckPosition, P_TryMove, élan, gravité, projectiles |
| `play.Combat` | Visée, tir, ligne de vue (REJECT), explosions, dégâts, morts |
| `play.Enemy` | IA des monstres et actions des boss |
| `play.Weapons` / `Pickups` | Armes du joueur, ramassage des objets |
| `play.ThingGrid` | Objets rangés par cases de 128 unités (blocklinks du BLOCKMAP) |
| `play.Skill` | Niveaux de difficulté et leurs effets |
| `world.DoomRandom` | Table P_Random / M_Random de m_random.c |
| `Window` | Fenêtre redimensionnable, plein écran, affichage 4:3, capture de la souris, cadence calée sur l'écran |
| `Bench` | Mesure de charge (`--bench`) : temps de calcul par image, monstres réveillés |
| `SaveGame` | Sauvegarde : en-tête lisible, état sérialisé et compressé |
| `DoomGame` | Déroulé d'une partie : écran titre, menu, niveau, fin de niveau, fin d'épisode, pause, fondu |
| `ui.Menu` | Menus de Doom (m_menu.c) |
| `ui.Intermission` / `ui.Finale` | Écran de fin de niveau (wi_stuff.c), fin d'épisode (f_finale.c) |
| `ui.Texts` / `ui.Pars` / `ui.Settings` | Textes en français, temps de référence, réglages enregistrés |
| `render.Screen` / `render.Wipe` | Écran des menus et pages, fondu (320×200 ou 640×400) |
| `render.BspRenderer` | Rendu 3D par BSP : murs, sols, plafonds, ciel, sprites, textures transparentes |
| `render.ThingSprites` | Apparence au repos de chaque type d'objet |
| `SoundPlayer`     | javax.sound, volume et panoramique selon la position |
| `Music` / `MusicPlayer` / `wad.Mus` | Choix du morceau (s_sound.c), lecture par javax.sound.midi et volume, conversion MUS → MIDI |

## Paliers suivants

- ~~Lecture des cartes du WAD + automap~~ (fait)
- ~~Moteur 2.5D : rendu par BSP, hauteurs de sol/plafond, lumière par secteur, ciel~~ (fait)
- ~~Portes, ascenseurs, interrupteurs, clés, sortie de niveau~~ (fait)
- ~~Armes, monstres et objets placés d'après les THINGS de la carte~~ (fait)
- ~~Fidélité du gameplay : hasard d'origine, difficultés, infighting, grille des objets~~ (fait)
- ~~Interface : écran titre, menus, fin de niveau, fin d'épisode, fondu, souris capturée~~ (fait)
- ~~Sauvegarde et chargement, musique~~ (fait)
- ~~Affichage : images entre deux tics, gamma, cadence de l'écran~~ (fait)
- Voir la feuille de route : recette et distribution

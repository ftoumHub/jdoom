# JDoom — instructions pour Claude

Clone de Doom en Java 21 / Swing pur (aucune dépendance d'exécution), build Maven. Les assets
(graphismes, sons, cartes) viennent de Freedoom (`freedoom1.wad`, licence BSD), lus au format WAD.
Langue du projet : français (commentaires, messages du jeu, README, commits).

La feuille de route à suivre, avec le prochain jalon :

@ROADMAP.md

## Commandes

```bash
mvn package                                   # télécharge Freedoom dans target/freedoom (une fois), compile, teste
java -jar target/jdoom-*.jar                  # écran titre et menu
java -jar target/jdoom-*.jar --map E2M1 --nomonsters --skill 5   # difficulté 1..5
java -jar target/jdoom-*.jar --fullscreen                         # F11 / Alt+Entrée en jeu
java -jar target/jdoom-*.jar --map E1M1 --screenshot shot.png   # rendu 640×400 sans fenêtre après ~1 s de jeu (--lowres : 320×200 ; sans --map : l'écran titre)
java -jar target/jdoom-*.jar --bench E4M9                        # ms de calcul par image, tous monstres réveillés (--lowres, --nointerp)
```

Les tests qui ont besoin du WAD (`WadLocator.find`) sont sautés s'il est absent : vérifier qu'ils
tournent vraiment (WAD dans `target/freedoom/…` ou `-Djdoom.wad=`).

## Architecture (`src/main/java/dev/hellftoum/jdoom`)

| Paquet | Rôle | Équivalent Doom |
| --- | --- | --- |
| `wad` | Lecture WAD, palettes × COLORMAP, textures, flats, sprites, sons DMX | w_wad.c, r_data.c |
| `map` | Lumps de carte, BSP, REJECT, types d'objets | p_setup.c |
| `world` | État vivant des secteurs et lignes, thinkers à 35 Hz : portes, plats, sols, plafonds, lumières, interrupteurs, téléporteurs | p_doors.c, p_plats.c, p_floor.c, p_ceilng.c, p_lights.c, p_switch.c, p_spec.c |
| `play` | Acteurs : tables d'info.c (`Info`, `State`, `MobjType`, `Weapon`), physique, combat, IA, armes, bonus | info.c, p_mobj.c, p_map.c, p_enemy.c, p_pspr.c, p_inter.c |
| `render` | Rendu BSP 320×200 indexé, sprites, barre d'état | r_*.c, st_stuff.c |
| `ui` | Menus, écran de fin de niveau, fin d'épisode, textes français, temps de référence, réglages | m_menu.c, wi_stuff.c, f_finale.c, m_misc.c |
| racine | `Main` (options), `DoomGame` (déroulé : titre, niveau, fin de niveau, fin d'épisode, pause, fondu), `Window` (fenêtre, plein écran, souris capturée, boucle), `MapExplorer` (le joueur : entrées, déplacement, enchaînement des niveaux), `AutomapView`, `SoundPlayer`, `Music`/`MusicPlayer` (musique par javax.sound.midi ; `wad.Mus` : MUS → MIDI) | g_game.c, p_user.c, am_map.c, s_sound.c |

`Game`, `Entity`, `Level`, `GameMap`, `Renderer`, `Hud` : prototype en grille du palier 1 (`--grid`), à ne plus faire évoluer.

## Conventions

- **Fidélité à Doom d'abord** : nommer et structurer comme le source d'origine (A_Chase, P_TryMove,
  T_MovePlane…), garder ses valeurs (unités par tic, tics, chances sur 256), et citer le fichier C
  d'origine dans la javadoc. Toute simplification assumée est écrite dans la javadoc.
- Unités Doom, y vers le nord, angles en radians dans le sens trigonométrique. 1 tic = 1/35 s.
- Les états d'acteurs s'écrivent dans la notation de `State.seq` : `"TROO E8 face, F8 face, G6 troopattack"`.
- Pas d'allocation dans les boucles de rendu par pixel ; mesurer (`--bench E4M9`) avant/après une optimisation.

## Méthode de travail

- Chaque mécanisme vient avec un test qui le joue sur une vraie carte (voir `world/WorldTest`,
  `play/CombatTest`) ; les tests de mécanismes de cartes utilisent `new MapExplorer(wad, map, true)`
  (sans monstres).
- Vérifier visuellement avec `--screenshot` après tout changement de rendu.
- En fin de jalon : cocher `ROADMAP.md`, mettre à jour le README (commandes, contenu, architecture),
  monter la version du `pom.xml`.

## Points d'attention connus

- Le build exige un **JDK 21** (`sdk use java 21.0.2-open` si le shell est sur un autre JDK) :
  avec le JDK 17, la compilation échoue sur `release 21`. `mvn clean install` passe (129 tests, WAD
  téléchargé). Toujours fixer la version des plugins Maven dans le pom : sans version, Maven 3.8
  prend des plugins anciens (le `maven-compiler-plugin` 3.1 ignorait `maven.compiler.release`).
- Un état de 0 tic n'est jamais affiché et son image peut manquer dans Freedoom (ex. `S_LIGHTDONE`,
  `SHTG E0`).
- Tout le hasard du jeu passe par `world.DoomRandom.pRandom()` (table de m_random.c), partagé par
  `World` et `GameLevel` : ne jamais réintroduire `java.util.Random` ni `Math.random()` dans le jeu
  (sinon les parties cessent d'être reproductibles, cf. `FidelityTest`). `mRandom()` pour l'affichage.
- Toute modification de `x`/`y` d'un `Mobj` doit être suivie de `GameLevel.moved(m)` (rangement dans
  `ThingGrid`) et toute disparition passer par `GameLevel.remove(m)`.
- La difficulté (`Skill`) est fixée à la création de `MapExplorer` ; défaut `MEDIUM`.
- `MapExplorer` seul enchaîne les niveaux à la sortie (`autoAdvance`, pour les tests) ; dans une
  partie, `DoomGame` le désactive et passe par l'écran de fin de niveau. Les tests du déroulé
  pilotent `DoomGame` au clavier avec `Input.tap` (`DoomGameTest`).
- Freedoom remplace par des images vides (1×1) les marques de la carte d'épisode (WISPLAT,
  WIURH0/1) et ses animations (WIA*) : ne pas chercher de bug si on ne les voit pas.
- Résolution : facteur `k` (1 = 320×200, 2 = 640×400, défaut 2) dans `BspRenderer`, `Screen` et
  `Wipe`. L'interface (patches, arme, textes, menus) se dessine toujours en coordonnées 320×200
  (`Screen.W/H`, `BspRenderer.W/H`), agrandie ×k ; seuls la 3D et ses tableaux par colonne
  utilisent la taille réelle (`w`, `h`, `pw`, `ph`). L'éclairage divise l'échelle par `k`.
  Tester les deux résolutions après tout changement de rendu.
- Sprites et arme affinés (`Settings.smoothSprites`, défaut vrai) : `BspRenderer.drawSprite` et
  `drawWeapon` (en 640×400) échantillonnent `Assets.smooth(pic)` (Scale2x ×2, cache par image)
  mais gardent la géométrie de l'image d'origine. Rester sur des agrandisseurs qui gardent les indices de palette (pas de bilinéaire,
  pas d'xBR qui mélange les couleurs) : sinon la lumière par COLORMAP ne s'applique plus.
- Sauvegarde (`SaveGame`) : sérialisation Java de `World` et `GameLevel` (objets, thinkers, grille
  des objets, joueur, hasard). Tout nouveau champ d'état doit être sérialisable ; ce qui se
  reconstruit (carte, aides de `GameLevel`, son, rendu, corps du joueur) est `transient` et
  rebranché par `World.restore` / `GameLevel.restore`. `MobjType` et `State` reviennent à
  l'instance d'info.c par `readResolve`. Monter `SaveGame.FORMAT` à chaque version publiée.
  `SaveGameTest` vérifie qu'une partie rechargée en plein combat se déroule à l'identique.
- Interpolation (0.11) : le jeu avance par tics, l'image est dessinée à `MapExplorer.ticFraction()`
  entre le début et la fin du dernier tic (`Mobj.prevX/Y/Z`, `World.prevFloorH/prevCeilH/
  prevSideXOffset`, `PlayerState.prevSx/Sy`, recopiés au début de chaque tic). Le dessin ne
  modifie jamais l'état du jeu ; un nouvel état mobile dessiné doit avoir sa position « prev ».
  Le joueur (`MapExplorer`) se déplace déjà par image, pas par tic.
- Gamma : `Assets.setGamma` recalcule `shade` en place (mêmes tableaux) ; les tests qui le
  changent le remettent à 0 (`Assets` est partagé).
- Tous les textes affichés passent par la police STCFN : majuscules sans accents (`ui.Texts`).
- Sous WSL, Java n'a pas de sortie son (ni ALSA ni PulseAudio) : jouer avec le Java de Windows.
- Musique : `DoomGame.updateMusic` demande à chaque pas le morceau de l'écran ; `Music.change`
  ignore le morceau déjà en cours (S_ChangeMusic). Les tests passent un enregistreur
  (`DoomGame.setMusic`) ; `MusicPlayer` travaille sur un fil à part et se coupe sans sortie audio.
- Vu une fois sous WSL : Maven coincé plus de 20 min dans `IncrementalBuildHelper` à supprimer
  `target/classes` (cause non élucidée ; un `java.exe` Windows tournait). Le tuer et relancer.

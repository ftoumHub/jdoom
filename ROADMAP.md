# JDoom — feuille de route jusqu'au jeu terminé

Mise à jour : 06/12/2026, après la version 0.11.

## État des lieux

On parcourt les 36 cartes de Freedoom en 3D comme dans Doom. Portes, ascenseurs, interrupteurs et
sorties fonctionnent. Depuis la 0.6, le combat est en place : monstres, armes, bonus et barre
d'état de Doom 1. E1M1 se joue de bout en bout. Depuis la 0.7, le jeu suit le hasard de Doom
(parties reproductibles), propose les 5 difficultés et tourne en plein écran. Depuis la 0.8, une
partie se joue sans ligne de commande : écran titre, menus, fins de niveau et d'épisode, en
640×400 avec sprites affinés. Depuis la 0.10, on sauvegarde et recharge une partie, et chaque
écran a sa musique. Depuis la 0.11, l'image suit la fréquence de l'écran (objets, portes et arme
interpolés entre deux tics) et le gamma se règle.

| Version | Contenu | Sessions |
| --- | --- | --- |
| 0.11 | Affichage : images entre deux tics (objets, sols, plafonds, murs qui défilent, arme), cadence de l'écran, gamma de Doom (F12), images/s à l'écran, mesure `--bench` | 1 |
| 0.10 | Musique : morceaux de Freedoom par javax.sound.midi, conversion MUS → MIDI, volume réglable, banque SoundFont en option ; avec la sauvegarde de la 0.9 (6 emplacements, F2/F3/F6/F9) | 1 |
| 0.8 | Déroulé d'une partie : écran titre, menus d'origine, pause, fin de niveau, fin d'épisode (textes traduits), fondu, souris capturée, réglages enregistrés ; rendu 640×400 et sprites/arme affinés par Scale2x | 1 |
| 0.7 | Fidélité : table P_Random, 5 difficultés (Nightmare complet), infighting compté, âme perdue testée, arme floue en invisibilité, grille des objets (E4M9 ×3 plus rapide), plein écran et fenêtre redimensionnable | 1 |
| 0.6 | Combat : 10 monstres de Doom 1 avec leur IA, 8 armes, projectiles et explosions, bonus, barre d'état et visage, palettes, grille d'accélération façon BLOCKMAP | 1 |
| 0.5 | Mécanismes des cartes : portes, ascenseurs, sols, escaliers, plafonds, broyeurs, interrupteurs, téléporteurs, sorties, lumières animées, secrets | 1 |
| 0.4 | Moteur 3D par BSP : murs en biais, hauteurs libres, lumière par secteur, ciel, animations, grilles transparentes, objets à 8 angles | 1 |
| 0.3 | Lecture des cartes du WAD, automap, collisions façon Doom, validation du BSP | 1 |
| 0.2 | Assets Freedoom : palette, COLORMAP, sprites, sons, barre d'état | 1 |
| 0.1 | Prototype raycaster en grille | 1 |

## Définition de « jeu terminé »

- [ ] Les 36 niveaux se finissent de bout en bout, sorties secrètes comprises
- [ ] Armes, monstres et objets de Doom 1 se comportent comme dans l'original
- [ ] Menus (nouvelle partie, difficulté, options), écrans de fin de niveau et d'épisode
- [x] Sauvegarde et chargement d'une partie en cours (reste la partie manuelle sous Windows)
- [x] Musique et sons (reste l'écoute sous Windows)
- [ ] 60 images par seconde sur un portable courant, fenêtre redimensionnable et plein écran
  (calcul mesuré à 3,3 ms par image sur E4M9 ; reste à le voir sous Windows)
- [ ] `mvn package` produit un jar exécutable sur une machine vierge, tests verts en CI

## Jalons restants (2 à 3 sessions)

1. [x] **0.6 — Combat dans le moteur** (fait, 1 session). Critère : E1M1 finissable en difficulté moyenne.
2. [x] **0.7 — Fidélité du gameplay** (fait, 1 session)
    - [x] Table P_Random d'origine (`world.DoomRandom`), parties reproductibles
    - [x] Collisions, tirs, ramassages et explosions via une grille des objets (`play.ThingGrid`)
    - [x] Difficultés 1 à 5 (`--skill`) : objets filtrés, dégâts /2 et munitions ×2, Nightmare
      (démons rapides, projectiles à 20, pas de temps de réaction, réapparition)
    - [x] Âme perdue, combats entre monstres (victimes comptées pour le joueur), embuscades
    - [x] Invisibilité : arme floue qui clignote en fin d'effet
    - [x] Mesure tous monstres réveillés : E4M9 1,0 → 0,34 ms/tic, E2M9 0,48 → 0,31 ms/tic
      (≈1 % d'un cœur ; l'estimation de 10 % était pessimiste)
    - [x] En avance sur 0.11 : plein écran (F11, Alt+Entrée, `--fullscreen`), fenêtre redimensionnable en 4:3
    - [ ] Critère : l'épisode 1 se finit en entier — pas encore confirmé par une partie complète
      (testé en jeu : son et plein écran sous Windows)
3. [x] **0.8 — Interface et déroulé d'une partie** (fait, 1 session)
    - [x] Écran titre, menus d'origine (lumps M_*), choix épisode/difficulté, pause
    - [x] Écran de fin de niveau (WI*), textes de fin d'épisode (Freedoom, traduits), fondu (wipe)
    - [x] Souris capturée, sensibilité, volume des effets, réglages gardés dans `~/.jdoom/jdoom.cfg`
    - [x] Critère vérifié par `DoomGameTest` : titre → menu → E1M1 → fin de niveau → E1M2, et
      E1M8 → fin d'épisode, au clavier, sans ligne de commande
    - [x] Partie manuelle sous Windows
    - [x] En avance sur 0.11 : rendu 640×400 par défaut (320×200 en option, F5), sprites
      et arme affinés par Scale2x (`--nosmooth`) ; l'effet CRT essayé puis retiré
    - Reportés : « Taille de l'écran » (une seule taille de vue), volume de la musique (réglé
      mais sans musique avant 0.10)
4. [x] **0.9 — Sauvegarde et chargement** (1 session ; publiée avec la 0.10)
    - [x] État complet : World (secteurs, movers, lignes), mobjs, joueur, RNG — sérialisation Java,
      références et ordre des listes conservés (`SaveGame`)
    - [x] Menus Charger / Sauvegarder de Doom (6 emplacements, nom saisi), F2/F3, F6/F9
    - [x] Critère vérifié par `SaveGameTest` : 12 s de combat en Ultra-Violence sur E1M1,
      sauvegarde, puis la partie rechargée reste identique à l'originale 15 s plus tard
    - [ ] Partie manuelle sous Windows
5. [x] **0.10 — Musique** (fait, 1 session)
    - [x] MUS → MIDI (`wad.Mus`, d'après mus2mid.c) ; les lumps de Freedoom sont déjà en MIDI
    - [x] Lecture par `javax.sound.midi` sur un fil à part (`MusicPlayer`), volume par canal
      comme I_SetMusicVolume, banque SoundFont en option (`--soundfont`, `~/.jdoom/soundfont.sf2`)
    - [x] Morceaux comme s_sound.c : titre, niveaux, fin de niveau, fin d'épisode, lapin ;
      pas relancé sur la même carte ; arrêté par la pause ; épisode 4 avec les morceaux de Freedoom
    - [x] Critère vérifié par `DoomGameTest` (morceau de chaque écran, volume par le menu) et
      `MusTest` (les 40 morceaux de Freedoom se lisent)
    - [ ] Écoute sous Windows (pas de sortie son sous WSL)
6. [x] **0.11 — Affichage et performance** (fait, 1 session)
    - [x] Interpolation entre tics : objets (`Mobj.renderX`), sols et plafonds
      (`RenderMap.interpolate`, la vue suit l'ascenseur), murs qui défilent, arme ; sauts de
      téléporteur non interpolés ; `--nointerp`. Le joueur et la souris étaient déjà par image
    - [x] Cadence calée sur la fréquence de l'écran, échéances absolues (`--fps`, `max_fps`)
    - [x] Gamma : les 5 tables de v_video.c (formule vérifiée sur les 1 280 valeurs), F12
      (F11 reste le plein écran), `usegamma`
    - [x] Mesure `--bench` tous monstres réveillés, en 640×400 : E4M9 3,3 ms/image (99 % sous
      6,6 ms), E2M9 2,6, E1M1 2,4 ; 1,4 ms sur E4M9 en 320×200. Pas d'optimisation nécessaire
    - [x] Critère vérifié par `DoomGameTest` (la partie reste identique tic pour tic avec et
      sans interpolation, sur des cadences de 60, 70, 144 Hz et irrégulières) et
      `InterpolationTest`
    - [ ] 60 images/s vues sous Windows (fenêtre et plein écran)
    - Reporté : « Taille de l'écran » (bordure autour d'une vue réduite)
7. [ ] **1.0 — Recette et distribution** (2 à 3 sessions) — PROCHAIN
    - Build Maven réel (passe en local depuis la 0.6), GitHub Actions, `jpackage`, mentions de licence Freedoom
    - Test « sortie atteignable » par niveau, partie complète des 4 épisodes
    - Critère : toutes les cases de « jeu terminé » sont cochées

## Risques

| Risque | Parade |
| --- | --- |
| Build Maven cassé par l'environnement (JDK ≠ 21, plugins sans version) — premier `mvn clean install` réussi le 29/11/2026 | `mvn package` à chaque version ; versions des plugins fixées dans le pom |
| Ressenti non testé par un humain (vitesses, difficulté) | Partie manuelle après chaque jalon |
| IA simplifiée par endroits | Comparer à p_enemy.c au jalon 0.7 |
| Cartes lourdes (E2M9, E4M9) | `--bench` à chaque jalon (0.11 : 3,3 ms par image sur E4M9 en 640×400) |

## Hors périmètre (après 1.0)

Doom 2 (super shotgun, 10 monstres), multijoueur, PWAD/DeHackEd, vue libre et saut, portages.

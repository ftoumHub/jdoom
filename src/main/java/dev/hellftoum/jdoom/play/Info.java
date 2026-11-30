package dev.hellftoum.jdoom.play;

import dev.hellftoum.jdoom.render.ThingSprites;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static dev.hellftoum.jdoom.play.MobjType.*;
import static dev.hellftoum.jdoom.play.State.LOOP;
import static dev.hellftoum.jdoom.play.State.NULL;
import static dev.hellftoum.jdoom.play.State.seq;

/**
 * Transcription d'info.c pour Doom 1 : monstres, projectiles, effets, objets et armes.
 * Valeurs d'origine (vitesses en unités par tic, durées en tics de 1/35 s).
 */
public final class Info {

    public static final Map<Integer, MobjType> BY_DOOMED_NUM = new HashMap<>();

    public static final MobjType PLAYER, POSSESSED, SHOTGUY, TROOP, SERGEANT, SHADOWS, SKULL, HEAD, BRUISER,
        CYBORG, SPIDER, BARREL, TROOPSHOT, HEADSHOT, BRUISERSHOT, ROCKET, PLASMA, BFG, EXTRABFG,
        PUFF, BLOOD, TFOG, IFOG;

    /** Types d'objets ramassables avec leur doomednum. */
    public static final int CLIP = 2007, SHOTGUN = 2001;

    private static MobjType type(String name, int doomedNum) {
        MobjType t = new MobjType(name);
        if (doomedNum > 0) {
            t.doomedNum = doomedNum;
            BY_DOOMED_NUM.put(doomedNum, t);
        }
        return t;
    }

    private static void sounds(MobjType t, String see, String attack, String pain, String death, String active) {
        t.seeSound = see;
        t.attackSound = attack;
        t.painSound = pain;
        t.deathSound = death;
        t.activeSound = active;
    }

    static {
        // ---------------------------------------------------------------- joueur
        PLAYER = type("PLAYER", -1);
        PLAYER.spawnState = seq("PLAY A-1", NULL);
        PLAYER.painState = seq("PLAY G4, G4 pain", PLAYER.spawnState);
        PLAYER.deathState = seq("PLAY H10, I10 playerscream, J10 fall, K10, L10, M10, N-1", NULL);
        PLAYER.xdeathState = seq("PLAY O5, P5 xscream, Q5 fall, R5, S5, T5, U5, V5, W-1", NULL);
        PLAYER.health = 100; PLAYER.radius = 16; PLAYER.height = 56; PLAYER.painChance = 255;
        PLAYER.flags = SOLID | SHOOTABLE | DROPOFF | PICKUP;
        PLAYER.painSound = "DSPLPAIN"; PLAYER.deathSound = "DSPLDETH";

        // ---------------------------------------------------------------- zombie
        POSSESSED = type("POSSESSED", 3004);
        POSSESSED.spawnState = seq("POSS A10 look, B10 look", LOOP);
        POSSESSED.seeState = seq("POSS A4 chase, A4 chase, B4 chase, B4 chase, C4 chase, C4 chase, D4 chase, D4 chase", LOOP);
        POSSESSED.missileState = seq("POSS E10 face, F8 posattack, E8", POSSESSED.seeState);
        POSSESSED.painState = seq("POSS G3, G3 pain", POSSESSED.seeState);
        POSSESSED.deathState = seq("POSS H5, I5 scream, J5 fall, K5, L-1", NULL);
        POSSESSED.xdeathState = seq("POSS M5, N5 xscream, O5 fall, P5, Q5, R5, S5, T5, U-1", NULL);
        POSSESSED.health = 20; POSSESSED.painChance = 200; POSSESSED.speed = 8; POSSESSED.height = 56;
        POSSESSED.flags = SOLID | SHOOTABLE | COUNTKILL;
        sounds(POSSESSED, "DSPOSIT", "DSPISTOL", "DSPOPAIN", "DSPODTH", "DSPOSACT");
        POSSESSED.seeVariants = 3; POSSESSED.deathVariants = 3;

        // ---------------------------------------------------------------- sergent
        SHOTGUY = type("SHOTGUY", 9);
        SHOTGUY.spawnState = seq("SPOS A10 look, B10 look", LOOP);
        SHOTGUY.seeState = seq("SPOS A3 chase, A3 chase, B3 chase, B3 chase, C3 chase, C3 chase, D3 chase, D3 chase", LOOP);
        SHOTGUY.missileState = seq("SPOS E10 face, F*10 sposattack, E10", SHOTGUY.seeState);
        SHOTGUY.painState = seq("SPOS G3, G3 pain", SHOTGUY.seeState);
        SHOTGUY.deathState = seq("SPOS H5, I5 scream, J5 fall, K5, L-1", NULL);
        SHOTGUY.xdeathState = seq("SPOS M5, N5 xscream, O5 fall, P5, Q5, R5, S5, T5, U-1", NULL);
        SHOTGUY.health = 30; SHOTGUY.painChance = 170; SHOTGUY.speed = 8; SHOTGUY.height = 56;
        SHOTGUY.flags = SOLID | SHOOTABLE | COUNTKILL;
        sounds(SHOTGUY, "DSPOSIT", null, "DSPOPAIN", "DSPODTH", "DSPOSACT");
        SHOTGUY.seeVariants = 3; SHOTGUY.deathVariants = 3;

        // ---------------------------------------------------------------- imp
        TROOP = type("TROOP", 3001);
        TROOP.spawnState = seq("TROO A10 look, B10 look", LOOP);
        TROOP.seeState = seq("TROO A3 chase, A3 chase, B3 chase, B3 chase, C3 chase, C3 chase, D3 chase, D3 chase", LOOP);
        TROOP.meleeState = seq("TROO E8 face, F8 face, G6 troopattack", TROOP.seeState);
        TROOP.missileState = TROOP.meleeState;
        TROOP.painState = seq("TROO H2, H2 pain", TROOP.seeState);
        TROOP.deathState = seq("TROO I8, J8 scream, K6, L6 fall, M-1", NULL);
        TROOP.xdeathState = seq("TROO N5, O5 xscream, P5, Q5 fall, R5, S5, T5, U-1", NULL);
        TROOP.health = 60; TROOP.painChance = 200; TROOP.speed = 8; TROOP.height = 56;
        TROOP.flags = SOLID | SHOOTABLE | COUNTKILL;
        sounds(TROOP, "DSBGSIT", null, "DSPOPAIN", "DSBGDTH", "DSBGACT");
        TROOP.seeVariants = 2; TROOP.deathVariants = 2;

        // ---------------------------------------------------------------- démon et spectre
        SERGEANT = type("SERGEANT", 3002);
        SHADOWS = type("SHADOWS", 58);
        for (MobjType t : new MobjType[]{SERGEANT, SHADOWS}) {
            t.spawnState = seq("SARG A10 look, B10 look", LOOP);
            t.seeState = seq("SARG A2 chase, A2 chase, B2 chase, B2 chase, C2 chase, C2 chase, D2 chase, D2 chase", LOOP);
            t.meleeState = seq("SARG E8 face, F8 face, G8 sargattack", t.seeState);
            t.painState = seq("SARG H2, H2 pain", t.seeState);
            t.deathState = seq("SARG I8, J8 scream, K4, L4 fall, M4, N-1", NULL);
            t.health = 150; t.painChance = 180; t.speed = 10; t.radius = 30; t.height = 56; t.mass = 400;
            t.flags = SOLID | SHOOTABLE | COUNTKILL;
            sounds(t, "DSSGTSIT", "DSSGTATK", "DSDMPAIN", "DSSGTDTH", "DSDMACT");
        }
        SHADOWS.flags |= SHADOW;
        // cauchemar : marche, attaque et douleur des démons deux fois plus rapides
        for (MobjType t : new MobjType[]{SERGEANT, SHADOWS}) {
            for (int i = t.seeState; i <= t.painState + 1; i++) State.get(i).fastHalf = true;
        }

        // ---------------------------------------------------------------- âme perdue
        SKULL = type("SKULL", 3006);
        SKULL.spawnState = seq("SKUL A*10 look, B*10 look", LOOP);
        SKULL.seeState = seq("SKUL A*6 chase, B*6 chase", LOOP);
        SKULL.missileState = seq("SKUL C*10 face, D*4 skullattack", NULL);
        int skullLoop = seq("SKUL C*4, D*4", LOOP);
        State.get(SKULL.missileState + 1).next = skullLoop;
        SKULL.painState = seq("SKUL E*3, E*3 pain", SKULL.seeState);
        SKULL.deathState = seq("SKUL F*6, G*6 scream, H*6, I*6 fall, J6, K6", NULL);
        SKULL.health = 100; SKULL.painChance = 256; SKULL.speed = 8; SKULL.radius = 16; SKULL.height = 56;
        SKULL.mass = 50; SKULL.damage = 3;
        SKULL.flags = SOLID | SHOOTABLE | FLOAT | NOGRAVITY;
        sounds(SKULL, null, "DSSKLATK", "DSDMPAIN", "DSFIRXPL", "DSDMACT");

        // ---------------------------------------------------------------- cacodémon
        HEAD = type("HEAD", 3005);
        HEAD.spawnState = seq("HEAD A10 look", LOOP);
        HEAD.seeState = seq("HEAD A3 chase", LOOP);
        HEAD.missileState = seq("HEAD B5 face, C5 face, D*5 headattack", HEAD.seeState);
        HEAD.painState = seq("HEAD E3, E3 pain, F6", HEAD.seeState);
        HEAD.deathState = seq("HEAD G8, H8 scream, I8, J8, K8 fall, L-1", NULL);
        HEAD.health = 400; HEAD.painChance = 128; HEAD.speed = 8; HEAD.radius = 31; HEAD.height = 56; HEAD.mass = 400;
        HEAD.flags = SOLID | SHOOTABLE | FLOAT | NOGRAVITY | COUNTKILL;
        sounds(HEAD, "DSCACSIT", null, "DSDMPAIN", "DSCACDTH", "DSDMACT");

        // ---------------------------------------------------------------- baron
        BRUISER = type("BRUISER", 3003);
        BRUISER.spawnState = seq("BOSS A10 look, B10 look", LOOP);
        BRUISER.seeState = seq("BOSS A3 chase, A3 chase, B3 chase, B3 chase, C3 chase, C3 chase, D3 chase, D3 chase", LOOP);
        BRUISER.meleeState = seq("BOSS E8 face, F8 face, G8 bruisattack", BRUISER.seeState);
        BRUISER.missileState = BRUISER.meleeState;
        BRUISER.painState = seq("BOSS H2, H2 pain", BRUISER.seeState);
        BRUISER.deathState = seq("BOSS I8, J8 scream, K8, L8 fall, M8, N8, O-1 bossdeath", NULL);
        BRUISER.health = 1000; BRUISER.painChance = 50; BRUISER.speed = 8; BRUISER.radius = 24; BRUISER.height = 64;
        BRUISER.mass = 1000;
        BRUISER.flags = SOLID | SHOOTABLE | COUNTKILL;
        sounds(BRUISER, "DSBRSSIT", null, "DSDMPAIN", "DSBRSDTH", "DSDMACT");

        // ---------------------------------------------------------------- cyberdémon
        CYBORG = type("CYBORG", 16);
        CYBORG.spawnState = seq("CYBR A10 look, B10 look", LOOP);
        CYBORG.seeState = seq("CYBR A3 hoof, A3 chase, B3 chase, B3 chase, C3 chase, C3 chase, D3 metal, D3 chase", LOOP);
        CYBORG.missileState = seq("CYBR E6 face, F*12 cyberattack, E12 face, F*12 cyberattack, E12 face, F*12 cyberattack", CYBORG.seeState);
        CYBORG.painState = seq("CYBR G10 pain", CYBORG.seeState);
        CYBORG.deathState = seq("CYBR H10, I10 scream, J10, K10, L10, M10 fall, N10, O10, P30, P-1 bossdeath", NULL);
        CYBORG.health = 4000; CYBORG.painChance = 20; CYBORG.speed = 16; CYBORG.radius = 40; CYBORG.height = 110;
        CYBORG.mass = 1000;
        CYBORG.flags = SOLID | SHOOTABLE | COUNTKILL;
        sounds(CYBORG, "DSCYBSIT", null, "DSDMPAIN", "DSCYBDTH", "DSDMACT");

        // ---------------------------------------------------------------- spider mastermind
        SPIDER = type("SPIDER", 7);
        SPIDER.spawnState = seq("SPID A10 look, B10 look", LOOP);
        SPIDER.seeState = seq("SPID A3 metal, A3 chase, B3 chase, B3 chase, C3 metal, C3 chase, D3 chase, D3 chase, "
            + "E3 metal, E3 chase, F3 chase, F3 chase", LOOP);
        SPIDER.missileState = seq("SPID A*20 face", NULL);
        int spidFire = seq("SPID G*4 sposattack, H*4 sposattack, H*1 spidrefire", NULL);
        State.get(SPIDER.missileState).next = spidFire;
        State.get(spidFire + 2).next = spidFire;
        SPIDER.painState = seq("SPID I3, I3 pain", SPIDER.seeState);
        SPIDER.deathState = seq("SPID J20 scream, K10 fall, L10, M10, N10, O10, P10, Q10, R10, S30, S-1 bossdeath", NULL);
        SPIDER.health = 3000; SPIDER.painChance = 40; SPIDER.speed = 12; SPIDER.radius = 128; SPIDER.height = 100;
        SPIDER.mass = 1000;
        SPIDER.flags = SOLID | SHOOTABLE | COUNTKILL;
        sounds(SPIDER, "DSSPISIT", "DSSHOTGN", "DSDMPAIN", "DSSPIDTH", "DSDMACT");

        // ---------------------------------------------------------------- baril
        BARREL = type("BARREL", 2035);
        BARREL.spawnState = seq("BAR1 A6, B6", LOOP);
        BARREL.deathState = seq("BEXP A*5, B*5 scream, C*5, D*10 explode, E*10", NULL);
        BARREL.health = 20; BARREL.radius = 10; BARREL.height = 42;
        BARREL.flags = SOLID | SHOOTABLE | NOBLOOD;
        BARREL.deathSound = "DSBAREXP";

        // ---------------------------------------------------------------- projectiles
        TROOPSHOT = missile("TROOPSHOT", "BAL1 A*4, B*4", "BAL1 C*6, D*6, E*6", 10, 6, 8, 3, "DSFIRSHT", "DSFIRXPL");
        HEADSHOT = missile("HEADSHOT", "BAL2 A*4, B*4", "BAL2 C*6, D*6, E*6", 10, 6, 8, 5, "DSFIRSHT", "DSFIRXPL");
        BRUISERSHOT = missile("BRUISERSHOT", "BAL7 A*4, B*4", "BAL7 C*6, D*6, E*6", 15, 6, 8, 8, "DSFIRSHT", "DSFIRXPL");
        ROCKET = missile("ROCKET", "MISL A*1", "MISL B*8 explode, C*6, D*4", 20, 11, 8, 20, "DSRLAUNC", "DSBAREXP");
        PLASMA = missile("PLASMA", "PLSS A*6, B*6", "PLSE A*4, B*4, C*4, D*4, E*4", 25, 13, 8, 5, "DSPLASMA", "DSFIRXPL");
        BFG = missile("BFG", "BFS1 A*4, B*4", "BFE1 A*8, B*8, C*8 bfgspray, D*8, E*8, F*8", 25, 13, 8, 100, null, "DSRXPLOD");
        EXTRABFG = effect("EXTRABFG", "BFE2 A*8, B*8, C*8, D*8");

        // ---------------------------------------------------------------- effets
        PUFF = effect("PUFF", "PUFF A*4, B4, C4, D4");
        BLOOD = effect("BLOOD", "BLUD C8, B8, A8");
        BLOOD.flags = 0;   // le sang tombe
        TFOG = effect("TFOG", "TFOG A*6, B*6, A*6, B*6, C*6, D*6, E*6, F*6, G*6, H*6, I*6, J*6");
        IFOG = effect("IFOG", "IFOG A*6, B*6, A*6, B*6, C*6, D*6, E*6");

        // ---------------------------------------------------------------- objets et décor
        Set<Integer> solid = Set.of(2028, 30, 31, 32, 33, 35, 36, 37, 41, 42, 43, 44, 45, 46, 47, 48, 54, 55, 56, 57,
            70, 25, 26, 27, 28, 29, 49, 50, 51, 52, 53);
        Set<Integer> pickups = Set.of(2007, 2048, 2008, 2049, 2010, 2046, 2047, 17, 8, 2011, 2012, 2014, 2015, 2018,
            2019, 2013, 2022, 2023, 2024, 2025, 2026, 2045, 5, 6, 13, 38, 39, 40, 2001, 2002, 2003, 2004, 2005, 2006);
        Set<Integer> counted = Set.of(2014, 2015, 2013, 2022, 2023, 2024, 2025, 2026, 2045);
        for (int num = 1; num < 4000; num++) {
            if (BY_DOOMED_NUM.containsKey(num)) continue;
            ThingSprites.Def d = ThingSprites.def(num);
            if (d == null) continue;
            MobjType t = type("THING" + num, num);
            StringBuilder spec = new StringBuilder(d.prefix());
            for (int i = 0; i < d.frames().length(); i++) {
                spec.append(i == 0 ? " " : ", ").append(d.frames().charAt(i)).append(d.bright() ? "*" : "").append(d.tics());
            }
            t.spawnState = seq(spec.toString(), d.tics() < 0 ? NULL : LOOP);
            t.radius = 20;
            t.height = 16;
            if (solid.contains(num)) t.flags |= SOLID;
            if (pickups.contains(num)) t.flags |= SPECIAL;
            if (counted.contains(num)) t.flags |= COUNTITEM;
            if (d.hanging()) t.flags |= SPAWNCEILING | NOGRAVITY;
            if (num == 2028 || (num >= 30 && num <= 37) || num == 48 || num == 54 || num == 70) t.radius = 16;
        }
    }

    private static MobjType missile(String name, String fly, String death, int speed, int radius, int height,
                                    int damage, String see, String deathSound) {
        MobjType t = type(name, -1);
        t.spawnState = seq(fly, LOOP);
        t.deathState = seq(death, NULL);
        t.speed = speed;
        t.radius = radius;
        t.height = height;
        t.damage = damage;
        t.flags = NOBLOCKMAP | MISSILE | DROPOFF | NOGRAVITY;
        t.seeSound = see;
        t.deathSound = deathSound;
        return t;
    }

    private static MobjType effect(String name, String spec) {
        MobjType t = type(name, -1);
        t.spawnState = seq(spec, NULL);
        t.flags = NOBLOCKMAP | NOGRAVITY;
        return t;
    }

    private Info() { }

    /** Force l'initialisation des tables. */
    public static void init() { }
}

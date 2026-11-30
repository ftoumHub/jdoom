package dev.hellftoum.jdoom.play;

/** Fonctions d'action appelées à l'entrée d'un état (les A_xxx de Doom). */
public enum Action {
    NONE,
    // monstres (p_enemy.c)
    LOOK, CHASE, FACE, POS_ATTACK, SPOS_ATTACK, TROOP_ATTACK, SARG_ATTACK, HEAD_ATTACK, BRUIS_ATTACK,
    SKULL_ATTACK, CYBER_ATTACK, SPID_REFIRE, HOOF, METAL, PAIN, SCREAM, XSCREAM, FALL, EXPLODE,
    BOSS_DEATH, PLAYER_SCREAM, BFG_SPRAY,
    // armes (p_pspr.c)
    WEAPON_READY, LOWER, RAISE, REFIRE, GUN_FLASH, LIGHT0, LIGHT1, LIGHT2, PUNCH, SAW, FIRE_PISTOL,
    FIRE_SHOTGUN, FIRE_CGUN, FIRE_MISSILE, FIRE_PLASMA, FIRE_BFG, BFG_SOUND;

    static Action parse(String word) {
        return switch (word) {
            case "look" -> LOOK;
            case "chase" -> CHASE;
            case "face" -> FACE;
            case "posattack" -> POS_ATTACK;
            case "sposattack" -> SPOS_ATTACK;
            case "troopattack" -> TROOP_ATTACK;
            case "sargattack" -> SARG_ATTACK;
            case "headattack" -> HEAD_ATTACK;
            case "bruisattack" -> BRUIS_ATTACK;
            case "skullattack" -> SKULL_ATTACK;
            case "cyberattack" -> CYBER_ATTACK;
            case "spidrefire" -> SPID_REFIRE;
            case "hoof" -> HOOF;
            case "metal" -> METAL;
            case "pain" -> PAIN;
            case "scream" -> SCREAM;
            case "xscream" -> XSCREAM;
            case "fall" -> FALL;
            case "explode" -> EXPLODE;
            case "bossdeath" -> BOSS_DEATH;
            case "playerscream" -> PLAYER_SCREAM;
            case "bfgspray" -> BFG_SPRAY;
            case "ready" -> WEAPON_READY;
            case "lower" -> LOWER;
            case "raise" -> RAISE;
            case "refire" -> REFIRE;
            case "gunflash" -> GUN_FLASH;
            case "light0" -> LIGHT0;
            case "light1" -> LIGHT1;
            case "light2" -> LIGHT2;
            case "punch" -> PUNCH;
            case "saw" -> SAW;
            case "firepistol" -> FIRE_PISTOL;
            case "fireshotgun" -> FIRE_SHOTGUN;
            case "firecgun" -> FIRE_CGUN;
            case "firemissile" -> FIRE_MISSILE;
            case "fireplasma" -> FIRE_PLASMA;
            case "firebfg" -> FIRE_BFG;
            case "bfgsound" -> BFG_SOUND;
            default -> throw new IllegalArgumentException("Action inconnue : " + word);
        };
    }
}

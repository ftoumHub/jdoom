package dev.hellftoum.jdoom.play;

import dev.hellftoum.jdoom.map.DoomMap;

/**
 * Niveaux de difficulté (skill_t de doomdef.h, effets dispersés dans g_game.c, p_mobj.c,
 * p_inter.c et p_enemy.c).
 * <ul>
 *   <li>{@link #BABY} : dégâts reçus divisés par deux, munitions doublées ;</li>
 *   <li>{@link #NIGHTMARE} : munitions doublées, monstres rapides (démons deux fois plus vifs,
 *   boules de feu à 20 unités/tic), sans temps de réaction, qui tirent sans répit et
 *   réapparaissent (P_NightmareRespawn).</li>
 * </ul>
 */
public enum Skill {
    BABY("TROP JEUNE POUR MOURIR"),
    EASY("PAS TROP FORT"),
    MEDIUM("FAIS-MOI MAL"),
    HARD("ULTRA-VIOLENCE"),
    NIGHTMARE("CAUCHEMAR !");

    public final String title;

    Skill(String title) {
        this.title = title;
    }

    /** Bit des options d'un objet de la carte (MTF_EASY, MTF_NORMAL, MTF_HARD) : P_SpawnMapThing. */
    public int thingFlag() {
        return switch (this) {
            case BABY, EASY -> DoomMap.Thing.SKILL_EASY;
            case MEDIUM -> DoomMap.Thing.SKILL_MEDIUM;
            case HARD, NIGHTMARE -> DoomMap.Thing.SKILL_HARD;
        };
    }

    /** Monstres rapides (fastparm ou cauchemar) : G_InitNew. */
    public boolean fast() {
        return this == NIGHTMARE;
    }

    /** Monstres qui réapparaissent (respawnparm ou cauchemar). */
    public boolean respawn() {
        return this == NIGHTMARE;
    }

    /** Munitions doublées : P_GiveAmmo. */
    public boolean doubleAmmo() {
        return this == BABY || this == NIGHTMARE;
    }

    /** Option {@code --skill 1..5}, comme -skill de Doom. */
    public static Skill fromNumber(int n) {
        return values()[Math.clamp(n, 1, 5) - 1];
    }
}

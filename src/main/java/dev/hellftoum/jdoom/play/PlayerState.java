package dev.hellftoum.jdoom.play;

import dev.hellftoum.jdoom.play.Weapon.Ammo;

/** État du joueur (player_t) : santé, armure, armes, munitions, sprites d'arme, compteurs. */
public final class PlayerState implements java.io.Serializable {

    public static final int WEAPON_TOP = 32, WEAPON_BOTTOM = 128;

    public int health = 100;
    public int armor;
    /** 0 aucune, 1 verte (absorbe 1/3), 2 bleue (absorbe 1/2). */
    public int armorType;
    public final int[] ammo = new int[4];
    public final int[] maxAmmo = new int[4];
    public final boolean[] owned = new boolean[Weapon.values().length];
    public boolean backpack;
    public Weapon readyWeapon = Weapon.PISTOL;
    /** null = pas de changement en cours. */
    public Weapon pendingWeapon;

    // sprites d'arme (pspdef_t) : l'arme et son éclair
    public State weaponState;
    public int weaponTics;
    public double sx = 1, sy = WEAPON_TOP;
    /** Position de l'arme au début du tic en cours, pour la dessiner entre deux tics. */
    public double prevSx = 1, prevSy = WEAPON_TOP;
    public State flashState;
    public int flashTics;

    public boolean attackDown;
    public int refire;
    public int extraLight;
    public int damageCount;
    public int bonusCount;
    public Mobj attacker;

    /** Durées restantes des bonus, en tics (0 = inactif) ; berserk : >0 actif jusqu'à la fin du niveau. */
    public int invulnerability, strength, invisibility, ironFeet, infrared;
    public boolean allMap;

    public int kills, items, secrets;
    public String message = "";
    public int messageTics;

    public PlayerState() {
        for (Ammo a : Ammo.values()) if (a != Ammo.NONE) maxAmmo[a.ordinal()] = a.max;
        owned[Weapon.FIST.ordinal()] = true;
        owned[Weapon.PISTOL.ordinal()] = true;
        ammo[Ammo.CLIP.ordinal()] = 50;
    }

    public int ammoOf(Weapon w) {
        return w.ammo == Ammo.NONE ? 0 : ammo[w.ammo.ordinal()];
    }

    public boolean has(Weapon w) {
        return owned[w.ordinal()];
    }

    public void say(String msg) {
        message = msg;
        messageTics = 4 * 35;
    }

    /** Début d'un tic : la position de l'arme devient celle de départ. */
    void savePrevious() {
        prevSx = sx;
        prevSy = sy;
    }
}

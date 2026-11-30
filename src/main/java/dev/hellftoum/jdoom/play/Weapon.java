package dev.hellftoum.jdoom.play;

import static dev.hellftoum.jdoom.play.State.LOOP;
import static dev.hellftoum.jdoom.play.State.NULL;
import static dev.hellftoum.jdoom.play.State.seq;

/** Armes de Doom 1 (weaponinfo de d_items.c) : munition, états de l'arme et de son éclair. */
public enum Weapon {
    FIST(Ammo.NONE, 1), PISTOL(Ammo.CLIP, 2), SHOTGUN(Ammo.SHELL, 3), CHAINGUN(Ammo.CLIP, 4),
    MISSILE(Ammo.MISSILE, 5), PLASMA(Ammo.CELL, 6), BFG(Ammo.CELL, 7), CHAINSAW(Ammo.NONE, 1);

    public enum Ammo {
        CLIP(200, 10), SHELL(50, 4), CELL(300, 20), MISSILE(50, 1), NONE(0, 0);

        public final int max;
        /** Quantité d'un petit ramassage (chargeur, 4 cartouches…). */
        public final int clip;

        Ammo(int max, int clip) {
            this.max = max;
            this.clip = clip;
        }
    }

    public final Ammo ammo;
    /** Touche de sélection (1 à 7). */
    public final int slot;
    public int up, down, ready, attack, flash = NULL;

    Weapon(Ammo ammo, int slot) {
        this.ammo = ammo;
        this.slot = slot;
    }

    public int ammoPerShot() {
        return this == BFG ? 40 : ammo == Ammo.NONE ? 0 : 1;
    }

    /** Fin d'éclair : éclairage remis à zéro, puis plus rien. */
    public static final int LIGHT_DONE;

    static {
        LIGHT_DONE = seq("SHTG E0 light0", NULL);

        FIST.ready = seq("PUNG A1 ready", LOOP);
        FIST.down = seq("PUNG A1 lower", LOOP);
        FIST.up = seq("PUNG A1 raise", LOOP);
        FIST.attack = seq("PUNG B4, C4 punch, D5, C4, B5 refire", FIST.ready);

        PISTOL.ready = seq("PISG A1 ready", LOOP);
        PISTOL.down = seq("PISG A1 lower", LOOP);
        PISTOL.up = seq("PISG A1 raise", LOOP);
        PISTOL.attack = seq("PISG A4, B6 firepistol, C4, B5 refire", PISTOL.ready);
        PISTOL.flash = seq("PISF A*7 light1", LIGHT_DONE);

        SHOTGUN.ready = seq("SHTG A1 ready", LOOP);
        SHOTGUN.down = seq("SHTG A1 lower", LOOP);
        SHOTGUN.up = seq("SHTG A1 raise", LOOP);
        SHOTGUN.attack = seq("SHTG A3, A7 fireshotgun, B5, C5, D4, C5, B5, A3, A7 refire", SHOTGUN.ready);
        SHOTGUN.flash = seq("SHTF A*4 light1, B*3 light2", LIGHT_DONE);

        CHAINGUN.ready = seq("CHGG A1 ready", LOOP);
        CHAINGUN.down = seq("CHGG A1 lower", LOOP);
        CHAINGUN.up = seq("CHGG A1 raise", LOOP);
        CHAINGUN.attack = seq("CHGG A4 firecgun, B4 firecgun, B0 refire", CHAINGUN.ready);
        CHAINGUN.flash = seq("CHGF A*5 light1", LIGHT_DONE);
        seq("CHGF B*5 light2", LIGHT_DONE);                    // flash + 1, pour le second tir

        MISSILE.ready = seq("MISG A1 ready", LOOP);
        MISSILE.down = seq("MISG A1 lower", LOOP);
        MISSILE.up = seq("MISG A1 raise", LOOP);
        MISSILE.attack = seq("MISG B8 gunflash, B12 firemissile, B0 refire", MISSILE.ready);
        MISSILE.flash = seq("MISF A*3 light1, B*4, C*4 light2, D*4 light2", LIGHT_DONE);

        PLASMA.ready = seq("PLSG A1 ready", LOOP);
        PLASMA.down = seq("PLSG A1 lower", LOOP);
        PLASMA.up = seq("PLSG A1 raise", LOOP);
        PLASMA.attack = seq("PLSG A3 fireplasma, B20 refire", PLASMA.ready);
        PLASMA.flash = seq("PLSF A*4 light1", LIGHT_DONE);
        seq("PLSF B*4 light1", LIGHT_DONE);                    // flash + 1

        BFG.ready = seq("BFGG A1 ready", LOOP);
        BFG.down = seq("BFGG A1 lower", LOOP);
        BFG.up = seq("BFGG A1 raise", LOOP);
        BFG.attack = seq("BFGG A20 bfgsound, B10 gunflash, B10 firebfg, B20 refire", BFG.ready);
        BFG.flash = seq("BFGF A*11 light1, B*6 light2", LIGHT_DONE);

        CHAINSAW.ready = seq("SAWG C4 ready, D4 ready", LOOP);
        CHAINSAW.down = seq("SAWG C1 lower", LOOP);
        CHAINSAW.up = seq("SAWG C1 raise", LOOP);
        CHAINSAW.attack = seq("SAWG A4 saw, B4 saw, B0 refire", CHAINSAW.ready);
    }

    public static Weapon bySlot(int slot, Weapon current, boolean[] owned) {
        if (slot == 1) {
            // 1 bascule entre poing et tronçonneuse, comme dans Doom
            if (owned[CHAINSAW.ordinal()] && current != CHAINSAW) return CHAINSAW;
            return FIST;
        }
        for (Weapon w : values()) if (w.slot == slot && w != FIST && w != CHAINSAW) return w;
        return null;
    }
}

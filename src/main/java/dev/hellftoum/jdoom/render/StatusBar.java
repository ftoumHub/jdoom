package dev.hellftoum.jdoom.render;

import dev.hellftoum.jdoom.play.GameLevel;
import dev.hellftoum.jdoom.play.Mobj;
import dev.hellftoum.jdoom.play.PlayerState;
import dev.hellftoum.jdoom.play.Weapon;
import dev.hellftoum.jdoom.play.Weapon.Ammo;
import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.Picture;
import dev.hellftoum.jdoom.world.World;

/**
 * Barre d'état de Doom (st_stuff.c) : munitions, santé, armes possédées, visage, armure, clés,
 * tableau des munitions ; plus la palette d'écran (rouge, jaune, verte) de ST_doPaletteStuff.
 */
public final class StatusBar {

    public static final int HEIGHT = 32;
    private static final int Y = BspRenderer.H - HEIGHT;

    private final Assets assets;
    private final BspRenderer r;
    private int faceIndex;
    private int faceCount;
    private int lastHealth = -1;
    private int oldHealth = -1;
    private int lastAttackDown = -1;
    private final boolean[] oldWeapons = new boolean[Weapon.values().length];
    private int priority;

    public StatusBar(Assets assets, BspRenderer renderer) {
        this.assets = assets;
        this.r = renderer;
    }

    /** ST_doPaletteStuff. */
    public static int palette(PlayerState ps) {
        int cnt = ps.damageCount;
        if (ps.strength > 0) {
            int bzc = 12 - (ps.strength >> 6);
            if (bzc > cnt) cnt = bzc;
        }
        if (cnt > 0) return 1 + Math.min(7, (cnt + 7) >> 3);
        if (ps.bonusCount > 0) return 9 + Math.min(3, (ps.bonusCount + 7) >> 3);
        if (ps.ironFeet > 4 * 32 || (ps.ironFeet & 8) != 0) return 13;
        return 0;
    }

    public void draw(GameLevel g) {
        PlayerState ps = g.ps;
        patch("STBAR", 0, Y);
        patch("STARMS", 104, Y);
        Weapon w = ps.readyWeapon;
        if (w.ammo != Ammo.NONE) bigNumber(ps.ammoOf(w), 44, Y + 3);
        bigNumber(ps.health, 90, Y + 3);
        patch("STTPRCNT", 90, Y + 3);
        bigNumber(ps.armor, 221, Y + 3);
        patch("STTPRCNT", 221, Y + 3);
        // armes 2 à 7 : jaune si possédée
        for (int slot = 2; slot <= 7; slot++) {
            boolean has = false;
            for (Weapon x : Weapon.values()) if (x.slot == slot && ps.has(x)) has = true;
            patch((has ? "STYSNUM" : "STGNUM") + slot, 111 + (slot - 2) % 3 * 12, Y + 4 + (slot - 2) / 3 * 10);
        }
        patch(face(g), 143, Y);
        // clés : cartes 0-2, crânes 3-5
        int[][] keySlots = {{0, 3}, {1, 4}, {2, 5}};
        for (World.Key k : g.world.keys) {
            int idx = keySlots[k.ordinal()][0];
            patch("STKEYS" + idx, 239, Y + 3 + k.ordinal() * 10);
        }
        // tableau des munitions : balles, cartouches, roquettes, cellules
        Ammo[] order = {Ammo.CLIP, Ammo.SHELL, Ammo.MISSILE, Ammo.CELL};
        for (int i = 0; i < 4; i++) {
            smallNumber(ps.ammo[order[i].ordinal()], 288, Y + 5 + i * 6);
            smallNumber(ps.maxAmmo[order[i].ordinal()], 314, Y + 5 + i * 6);
        }
    }

    // ================================================================== visage (ST_updateFaceWidget)

    private String face(GameLevel g) {
        PlayerState ps = g.ps;
        int pain = Math.min(4, (100 - Math.min(100, ps.health)) * 5 / 101);
        if (ps.health <= 0) return "STFDEAD0";
        if (ps.invulnerability > 0) return "STFGOD0";

        String result = null;
        // nouvelle arme : sourire mauvais
        boolean newWeapon = false;
        for (Weapon w : Weapon.values()) {
            if (ps.has(w) && !oldWeapons[w.ordinal()]) newWeapon = true;
            oldWeapons[w.ordinal()] = ps.has(w);
        }
        if (newWeapon && lastHealth >= 0) { priority = 8; faceCount = 35; result = "STFEVL" + pain; }
        // touché par quelqu'un : tête tournée vers l'attaquant, grimace si gros dégâts
        if (ps.damageCount > 0 && ps.attacker != null && ps.attacker != g.player && priority < 7) {
            if (oldHealth - ps.health > 20) {
                priority = 7;
                faceCount = 35;
                result = "STFOUCH" + pain;
            } else {
                Mobj a = ps.attacker;
                double an = Math.atan2(a.y - g.player.y, a.x - g.player.x) - g.player.angle;
                an = Math.atan2(Math.sin(an), Math.cos(an));
                priority = 7;
                faceCount = 35;
                result = Math.abs(an) < Math.PI / 4 ? "STFKILL" + pain : an > 0 ? "STFTL" + pain + "0" : "STFTR" + pain + "0";
            }
        } else if (ps.damageCount > 0 && priority < 6) {
            priority = 6;
            faceCount = 35;
            result = oldHealth - ps.health > 20 ? "STFOUCH" + pain : "STFKILL" + pain;
        }
        // tir continu : rage
        if (g.fireHeld && priority < 5) {
            if (lastAttackDown < 0) lastAttackDown = 2 * 35;
            else if (--lastAttackDown == 0) { priority = 5; faceCount = 1; lastAttackDown = 1; result = "STFKILL" + pain; }
        } else if (!g.fireHeld) {
            lastAttackDown = -1;
        }
        oldHealth = ps.health;
        lastHealth = ps.health;

        if (result != null) {
            current = result;
            return current;
        }
        if (--faceCount <= 0 || current == null) {
            priority = 0;
            faceCount = 17;
            faceIndex = g.rng.mRandom() % 3;            // M_Random : sans effet sur le jeu
            current = "STFST" + pain + faceIndex;
        }
        return current;
    }

    private String current;

    // ================================================================== chiffres et images

    private void bigNumber(int value, int right, int y) {
        number(value, right, y, "STTNUM");
    }

    private void smallNumber(int value, int right, int y) {
        number(value, right, y, "STYSNUM");
    }

    private void number(int value, int right, int y, String font) {
        String s = Integer.toString(Math.max(0, value));
        int x = right;
        for (int i = s.length() - 1; i >= 0; i--) {
            String lump = font + s.charAt(i);
            if (!assets.hasPicture(lump)) return;
            Picture d = assets.picture(lump);
            x -= d.width();
            r.drawPatch(lump, x, y);
        }
    }

    private void patch(String lump, int x, int y) {
        r.drawPatch(lump, x, y);
    }
}

package dev.hellftoum.jdoom.play;

import dev.hellftoum.jdoom.play.Weapon.Ammo;
import dev.hellftoum.jdoom.world.World;

/** Ramassage des objets (P_TouchSpecialThing de p_inter.c). Messages de Doom, en français. */
final class Pickups {

    private final GameLevel g;
    private final PlayerState ps;

    Pickups(GameLevel g) {
        this.g = g;
        this.ps = g.ps;
    }

    /** Touche tout objet spécial que le joueur chevauche. */
    void touch() {
        if (ps.health <= 0) return;
        Mobj p = g.player;
        double r = p.radius;
        g.things.box(p.x - r, p.y - r, p.x + r, p.y + r, m -> {
            if (!m.has(MobjType.SPECIAL)) return true;
            double block = m.radius + p.radius;
            if (Math.abs(m.x - p.x) >= block || Math.abs(m.y - p.y) >= block) return true;
            double delta = m.z - p.z;
            if (delta > p.height || delta < -8) return true;
            take(m);
            return ps.health > 0;
        });
    }

    private void take(Mobj m) {
        int num = m.type.doomedNum;
        boolean dropped = m.has(MobjType.DROPPED);
        String sound = "DSITEMUP";
        String msg;
        switch (num) {
            // armure
            case 2018 -> { if (!giveArmor(1)) return; msg = "VOUS AVEZ PRIS L'ARMURE."; }
            case 2019 -> { if (!giveArmor(2)) return; msg = "VOUS AVEZ PRIS LA MEGA-ARMURE !"; }
            case 2015 -> {
                ps.armor = Math.min(200, ps.armor + 1);
                if (ps.armorType == 0) ps.armorType = 1;
                msg = "BONUS D'ARMURE.";
            }
            // santé
            case 2014 -> { ps.health = Math.min(200, ps.health + 1); msg = "BONUS DE SANTE."; }
            case 2013 -> {
                ps.health = Math.min(200, ps.health + 100);
                msg = "SURCHARGE !";
                sound = "DSGETPOW";
            }
            case 2011 -> { if (!heal(10)) return; msg = "VOUS AVEZ PRIS UN STIMPACK."; }
            case 2012 -> {
                boolean needed = ps.health < 25;
                if (!heal(25)) return;
                msg = needed ? "UN MEDIKIT DONT VOUS AVIEZ BIEN BESOIN !" : "VOUS AVEZ PRIS UN MEDIKIT.";
            }
            // clés
            case 5, 6, 13, 38, 39, 40 -> {
                World.Key k = World.keyOf(num);
                if (!g.world.keys.add(k)) return;
                msg = World.keyMessage(num);
            }
            // munitions
            case 2007 -> { if (!giveAmmo(Ammo.CLIP, dropped ? 5 : 10)) return; msg = "VOUS AVEZ PRIS UN CHARGEUR."; }
            case 2048 -> { if (!giveAmmo(Ammo.CLIP, 50)) return; msg = "VOUS AVEZ PRIS UNE BOITE DE BALLES."; }
            case 2008 -> { if (!giveAmmo(Ammo.SHELL, 4)) return; msg = "VOUS AVEZ PRIS 4 CARTOUCHES."; }
            case 2049 -> { if (!giveAmmo(Ammo.SHELL, 20)) return; msg = "VOUS AVEZ PRIS UNE BOITE DE CARTOUCHES."; }
            case 2010 -> { if (!giveAmmo(Ammo.MISSILE, 1)) return; msg = "VOUS AVEZ PRIS UNE ROQUETTE."; }
            case 2046 -> { if (!giveAmmo(Ammo.MISSILE, 5)) return; msg = "VOUS AVEZ PRIS UNE CAISSE DE ROQUETTES."; }
            case 2047 -> { if (!giveAmmo(Ammo.CELL, 20)) return; msg = "VOUS AVEZ PRIS UNE CELLULE D'ENERGIE."; }
            case 17 -> { if (!giveAmmo(Ammo.CELL, 100)) return; msg = "VOUS AVEZ PRIS UN PACK DE CELLULES."; }
            case 8 -> {
                if (!ps.backpack) {
                    for (Ammo a : Ammo.values()) if (a != Ammo.NONE) ps.maxAmmo[a.ordinal()] *= 2;
                    ps.backpack = true;
                }
                for (Ammo a : Ammo.values()) if (a != Ammo.NONE) giveAmmo(a, a.clip);
                msg = "VOUS AVEZ PRIS UN SAC A DOS PLEIN DE MUNITIONS !";
            }
            // armes
            case 2001 -> { if (!giveWeapon(Weapon.SHOTGUN, dropped ? 4 : 8)) return; msg = "VOUS AVEZ PRIS LE FUSIL A POMPE !"; sound = "DSWPNUP"; }
            case 2002 -> { if (!giveWeapon(Weapon.CHAINGUN, dropped ? 10 : 20)) return; msg = "VOUS AVEZ PRIS LA MITRAILLEUSE !"; sound = "DSWPNUP"; }
            case 2003 -> { if (!giveWeapon(Weapon.MISSILE, 2)) return; msg = "VOUS AVEZ PRIS LE LANCE-ROQUETTES !"; sound = "DSWPNUP"; }
            case 2004 -> { if (!giveWeapon(Weapon.PLASMA, 40)) return; msg = "VOUS AVEZ PRIS LE FUSIL A PLASMA !"; sound = "DSWPNUP"; }
            case 2005 -> { if (!giveWeapon(Weapon.CHAINSAW, 0)) return; msg = "UNE TRONCONNEUSE ! TROUVEZ DE LA VIANDE !"; sound = "DSWPNUP"; }
            case 2006 -> { if (!giveWeapon(Weapon.BFG, 40)) return; msg = "VOUS AVEZ PRIS LE BFG9000 ! OH OUI."; sound = "DSWPNUP"; }
            // bonus spéciaux
            case 2022 -> { ps.invulnerability = 30 * 35; msg = "INVULNERABILITE !"; sound = "DSGETPOW"; }
            case 2023 -> {
                ps.strength = 1;
                ps.health = Math.max(ps.health, 100);
                if (ps.readyWeapon != Weapon.FIST) ps.pendingWeapon = Weapon.FIST;
                msg = "BERSERK !";
                sound = "DSGETPOW";
            }
            case 2024 -> { ps.invisibility = 60 * 35; g.player.flags |= MobjType.SHADOW; msg = "INVISIBILITE PARTIELLE"; sound = "DSGETPOW"; }
            case 2025 -> { ps.ironFeet = 60 * 35; msg = "COMBINAISON ANTI-RADIATIONS"; sound = "DSGETPOW"; }
            case 2026 -> { ps.allMap = true; msg = "CARTE INFORMATIQUE"; sound = "DSGETPOW"; }
            case 2045 -> { ps.infrared = 120 * 35; msg = "LUNETTES A AMPLIFICATION DE LUMIERE"; sound = "DSGETPOW"; }
            default -> { return; }
        }
        if (m.type.has(MobjType.COUNTITEM)) ps.items++;
        g.remove(m);
        ps.bonusCount = Math.min(ps.bonusCount + 6, 24);
        ps.say(msg);
        g.sound(sound, g.player);
    }

    private boolean heal(int amount) {
        if (ps.health >= 100) return false;
        ps.health = Math.min(100, ps.health + amount);
        return true;
    }

    private boolean giveArmor(int type) {
        int amount = type * 100;
        if (ps.armor >= amount) return false;
        ps.armorType = type;
        ps.armor = amount;
        return true;
    }

    /** P_GiveAmmo : doublé en BABY et NIGHTMARE ; à court de munitions, on passe sur une meilleure arme, comme dans Doom. */
    boolean giveAmmo(Ammo a, int amount) {
        int i = a.ordinal();
        if (ps.ammo[i] >= ps.maxAmmo[i]) return false;
        if (g.skill.doubleAmmo()) amount <<= 1;           // trop jeune pour mourir, cauchemar
        int old = ps.ammo[i];
        ps.ammo[i] = Math.min(ps.maxAmmo[i], ps.ammo[i] + amount);
        if (old == 0) {
            Weapon r = ps.readyWeapon;
            switch (a) {
                case CLIP -> {
                    if (r == Weapon.FIST) ps.pendingWeapon = ps.has(Weapon.CHAINGUN) ? Weapon.CHAINGUN : Weapon.PISTOL;
                }
                case SHELL -> {
                    if ((r == Weapon.FIST || r == Weapon.PISTOL) && ps.has(Weapon.SHOTGUN)) ps.pendingWeapon = Weapon.SHOTGUN;
                }
                case CELL -> {
                    if ((r == Weapon.FIST || r == Weapon.PISTOL) && ps.has(Weapon.PLASMA)) ps.pendingWeapon = Weapon.PLASMA;
                }
                case MISSILE -> {
                    if (r == Weapon.FIST && ps.has(Weapon.MISSILE)) ps.pendingWeapon = Weapon.MISSILE;
                }
                default -> { }
            }
        }
        return true;
    }

    private boolean giveWeapon(Weapon w, int ammo) {
        boolean gaveAmmo = w.ammo != Ammo.NONE && ammo > 0 && giveAmmo(w.ammo, ammo);
        boolean gaveWeapon = !ps.has(w);
        if (gaveWeapon) {
            ps.owned[w.ordinal()] = true;
            ps.pendingWeapon = w;
        }
        return gaveWeapon || gaveAmmo;
    }
}

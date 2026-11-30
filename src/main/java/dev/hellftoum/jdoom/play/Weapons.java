package dev.hellftoum.jdoom.play;

import dev.hellftoum.jdoom.play.Weapon.Ammo;

/**
 * Armes du joueur (p_pspr.c) : sprite d'arme et éclair, montée et descente, tir, rechargement
 * de la cadence, choix automatique d'une autre arme quand les munitions manquent.
 */
final class Weapons {

    private static final double LOWER_SPEED = 6, RAISE_SPEED = 6;
    /** (P_Random()-P_Random())<<18 en radians. */
    private static final double SPREAD = Math.PI / 8192;

    private final GameLevel g;
    private final PlayerState ps;

    Weapons(GameLevel g) {
        this.g = g;
        this.ps = g.ps;
    }

    void setup() {
        ps.pendingWeapon = ps.readyWeapon;
        bringUp();
    }

    // ================================================================== sprites d'arme

    private void setWeaponState(int stateIndex) {
        while (true) {
            if (stateIndex == State.NULL) {
                ps.weaponState = null;
                return;
            }
            State st = State.get(stateIndex);
            ps.weaponState = st;
            ps.weaponTics = st.tics;
            if (st.action != Action.NONE) action(st.action);
            if (ps.weaponState != st) return;            // l'action a changé d'état
            if (ps.weaponTics != 0) return;
            stateIndex = st.next;
        }
    }

    private void setFlashState(int stateIndex) {
        while (true) {
            if (stateIndex == State.NULL) {
                ps.flashState = null;
                return;
            }
            State st = State.get(stateIndex);
            ps.flashState = st;
            ps.flashTics = st.tics;
            if (st.action != Action.NONE) action(st.action);
            if (ps.flashState != st) return;
            if (ps.flashTics != 0) return;
            stateIndex = st.next;
        }
    }

    /** P_MovePsprites. */
    void tick() {
        if (g.wantedWeapon != null && ps.health > 0) {
            Weapon w = g.wantedWeapon;
            g.wantedWeapon = null;
            if (ps.has(w) && w != ps.readyWeapon) ps.pendingWeapon = w;
        }
        if (ps.weaponState != null && ps.weaponTics != -1 && --ps.weaponTics <= 0) setWeaponState(ps.weaponState.next);
        if (ps.flashState != null && ps.flashTics != -1 && --ps.flashTics <= 0) setFlashState(ps.flashState.next);
    }

    private void action(Action a) {
        Mobj p = g.player;
        switch (a) {
            case WEAPON_READY -> weaponReady();
            case LOWER -> lower();
            case RAISE -> raise();
            case REFIRE -> refire();
            case GUN_FLASH -> setFlashState(ps.readyWeapon.flash);
            case LIGHT0 -> ps.extraLight = 0;
            case LIGHT1 -> ps.extraLight = 1;
            case LIGHT2 -> ps.extraLight = 2;
            case PUNCH -> punch(p);
            case SAW -> saw(p);
            case FIRE_PISTOL -> {
                g.sound("DSPISTOL", p);
                use(Ammo.CLIP, 1);
                setFlashState(Weapon.PISTOL.flash);
                gunShot(p, ps.refire == 0, g.combat.bulletSlope(p, p.angle));
            }
            case FIRE_SHOTGUN -> {
                g.sound("DSSHOTGN", p);
                use(Ammo.SHELL, 1);
                setFlashState(Weapon.SHOTGUN.flash);
                double slope = g.combat.bulletSlope(p, p.angle);
                for (int i = 0; i < 7; i++) gunShot(p, false, slope);
            }
            case FIRE_CGUN -> {
                g.sound("DSPISTOL", p);
                if (ps.ammo[Ammo.CLIP.ordinal()] == 0) return;
                use(Ammo.CLIP, 1);
                // éclair A pour le premier tir, B pour le second
                setFlashState(Weapon.CHAINGUN.flash + (ps.weaponState.index - Weapon.CHAINGUN.attack));
                gunShot(p, ps.refire == 0, g.combat.bulletSlope(p, p.angle));
            }
            case FIRE_MISSILE -> {
                use(Ammo.MISSILE, 1);
                g.combat.spawnPlayerMissile(p, Info.ROCKET);
            }
            case FIRE_PLASMA -> {
                use(Ammo.CELL, 1);
                setFlashState(Weapon.PLASMA.flash + (g.random() & 1));
                g.combat.spawnPlayerMissile(p, Info.PLASMA);
            }
            case FIRE_BFG -> {
                use(Ammo.CELL, 40);
                g.combat.spawnPlayerMissile(p, Info.BFG);
            }
            case BFG_SOUND -> g.sound("DSBFG", p);
            default -> { }
        }
    }

    private void use(Ammo a, int n) {
        ps.ammo[a.ordinal()] = Math.max(0, ps.ammo[a.ordinal()] - n);
    }

    // ================================================================== états de l'arme

    /** A_WeaponReady : balancement, changement d'arme, tir. */
    private void weaponReady() {
        if (ps.readyWeapon == Weapon.CHAINSAW && ps.weaponState.index == Weapon.CHAINSAW.ready) g.sound("DSSAWIDL", g.player);
        if (ps.pendingWeapon != null || ps.health <= 0) {
            setWeaponState(ps.readyWeapon.down);
            return;
        }
        if (g.fireHeld) {
            if (!ps.attackDown || (ps.readyWeapon != Weapon.MISSILE && ps.readyWeapon != Weapon.BFG)) {
                ps.attackDown = true;
                fire();
                return;
            }
        } else {
            ps.attackDown = false;
        }
    }

    private void fire() {
        if (!checkAmmo()) return;
        setWeaponState(ps.readyWeapon.attack);
        g.noiseAlert(g.player);
    }

    /** A_ReFire : on garde le doigt sur la gâchette. */
    private void refire() {
        if (g.fireHeld && ps.pendingWeapon == null && ps.health > 0) {
            ps.refire++;
            fire();
        } else {
            ps.refire = 0;
            checkAmmo();
        }
    }

    private void lower() {
        ps.sy += LOWER_SPEED;
        if (ps.sy < PlayerState.WEAPON_BOTTOM) return;
        if (ps.health <= 0) {
            ps.sy = PlayerState.WEAPON_BOTTOM;
            ps.weaponTics = -1;                      // l'arme reste baissée
            return;
        }
        ps.readyWeapon = ps.pendingWeapon;
        bringUp();
    }

    private void raise() {
        ps.sy -= RAISE_SPEED;
        if (ps.sy > PlayerState.WEAPON_TOP) return;
        ps.sy = PlayerState.WEAPON_TOP;
        setWeaponState(ps.readyWeapon.ready);
    }

    /** P_BringUpWeapon. */
    private void bringUp() {
        if (ps.pendingWeapon == null) ps.pendingWeapon = ps.readyWeapon;
        if (ps.pendingWeapon == Weapon.CHAINSAW) g.sound("DSSAWUP", g.player);
        ps.readyWeapon = ps.pendingWeapon;
        ps.pendingWeapon = null;
        ps.sy = PlayerState.WEAPON_BOTTOM;
        setWeaponState(ps.readyWeapon.up);
    }

    /** P_CheckAmmo : sinon, passe à la meilleure arme disponible. */
    boolean checkAmmo() {
        Weapon w = ps.readyWeapon;
        if (w.ammo == Ammo.NONE || ps.ammoOf(w) >= w.ammoPerShot()) return true;
        int clip = ps.ammo[Ammo.CLIP.ordinal()], shells = ps.ammo[Ammo.SHELL.ordinal()];
        int cells = ps.ammo[Ammo.CELL.ordinal()], rockets = ps.ammo[Ammo.MISSILE.ordinal()];
        if (ps.has(Weapon.PLASMA) && cells > 0) ps.pendingWeapon = Weapon.PLASMA;
        else if (ps.has(Weapon.CHAINGUN) && clip > 0) ps.pendingWeapon = Weapon.CHAINGUN;
        else if (ps.has(Weapon.SHOTGUN) && shells > 0) ps.pendingWeapon = Weapon.SHOTGUN;
        else if (clip > 0) ps.pendingWeapon = Weapon.PISTOL;
        else if (ps.has(Weapon.CHAINSAW)) ps.pendingWeapon = Weapon.CHAINSAW;
        else if (ps.has(Weapon.MISSILE) && rockets > 0) ps.pendingWeapon = Weapon.MISSILE;
        else if (ps.has(Weapon.BFG) && cells > 40) ps.pendingWeapon = Weapon.BFG;
        else ps.pendingWeapon = Weapon.FIST;
        setWeaponState(ps.readyWeapon.down);
        return false;
    }

    // ================================================================== attaques

    private void gunShot(Mobj p, boolean accurate, double slope) {
        int damage = 5 * (g.random() % 3 + 1);
        double angle = p.angle;
        if (!accurate) angle += (g.random() - g.random()) * SPREAD;
        g.combat.lineAttack(p, angle, Combat.MISSILE_RANGE, slope, damage);
    }

    private void punch(Mobj p) {
        int damage = (g.random() % 10 + 1) << 1;
        if (ps.strength > 0) damage *= 10;
        double angle = p.angle + (g.random() - g.random()) * SPREAD;
        double slope = g.combat.aim(p, angle, Combat.MELEE_RANGE);
        g.combat.lineAttack(p, angle, Combat.MELEE_RANGE, slope, damage);
        Mobj t = g.combat.lineTarget;
        if (t != null) {
            g.sound("DSPUNCH", p);
            turnTo(t);
        }
    }

    private void saw(Mobj p) {
        int damage = 2 * (g.random() % 10 + 1);
        double angle = p.angle + (g.random() - g.random()) * SPREAD;
        double slope = g.combat.aim(p, angle, Combat.MELEE_RANGE + 1);
        g.combat.lineAttack(p, angle, Combat.MELEE_RANGE + 1, slope, damage);
        Mobj t = g.combat.lineTarget;
        if (t == null) {
            g.sound("DSSAWFUL", p);
            return;
        }
        g.sound("DSSAWHIT", p);
        turnTo(t);
    }

    /** Le poing et la tronçonneuse tournent le joueur vers ce qu'ils frappent. */
    private void turnTo(Mobj t) {
        double a = Math.atan2(t.y - g.player.y, t.x - g.player.x);
        g.turnPlayer = a;
    }
}

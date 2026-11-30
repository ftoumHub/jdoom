package dev.hellftoum.jdoom.play;

/**
 * Intelligence des monstres (p_enemy.c) : guet, poursuite sur 8 directions, attaques,
 * cris, et actions des boss.
 */
final class Enemy {

    static final int EAST = 0, NORTHEAST = 1, NORTH = 2, NORTHWEST = 3, WEST = 4, SOUTHWEST = 5, SOUTH = 6,
        SOUTHEAST = 7, NODIR = 8;
    private static final int[] OPPOSITE = {WEST, SOUTHWEST, SOUTH, SOUTHEAST, EAST, NORTHEAST, NORTH, NORTHWEST, NODIR};
    private static final int[] DIAGS = {NORTHWEST, NORTHEAST, SOUTHWEST, SOUTHEAST};
    private static final double D = 0.7071067811865476;
    private static final double[] XSPEED = {1, D, 0, -D, -1, -D, 0, D};
    private static final double[] YSPEED = {0, D, 1, D, 0, -D, -1, -D};
    private static final double SKULL_SPEED = 20;

    private final GameLevel g;

    Enemy(GameLevel g) {
        this.g = g;
    }

    /** P_AproxDistance. */
    static double approxDistance(double dx, double dy) {
        dx = Math.abs(dx);
        dy = Math.abs(dy);
        return dx + dy - Math.min(dx, dy) / 2;
    }

    private static double angleDiff(double a) {
        a = a % (2 * Math.PI);
        if (a > Math.PI) a -= 2 * Math.PI;
        if (a < -Math.PI) a += 2 * Math.PI;
        return a;
    }

    // ================================================================== guet

    /** P_LookForPlayers : le joueur est-il visible (et devant, sauf s'il est tout près) ? */
    private boolean lookForPlayers(Mobj actor, boolean allAround) {
        Mobj p = g.player;
        if (p.health <= 0 || g.ps.health <= 0) return false;
        if (!g.combat.checkSight(actor, p)) return false;
        if (!allAround) {
            double an = angleDiff(Math.atan2(p.y - actor.y, p.x - actor.x) - actor.angle);
            if (Math.abs(an) > Math.PI / 2) {
                if (approxDistance(p.x - actor.x, p.y - actor.y) > Combat.MELEE_RANGE) return false;
            }
        }
        actor.target = p;
        return true;
    }

    /** A_Look. */
    void look(Mobj actor) {
        actor.threshold = 0;
        Mobj heard = g.soundTarget[actor.sector];
        boolean seen = false;
        if (heard != null && heard.has(MobjType.SHOOTABLE)) {
            actor.target = heard;
            seen = !actor.has(MobjType.AMBUSH) || g.combat.checkSight(actor, heard);
        }
        if (!seen && !lookForPlayers(actor, false)) return;
        MobjType t = actor.type;
        if (t.seeSound != null) {
            String snd = t.seeVariants > 1 ? t.seeSound + (1 + g.random() % t.seeVariants) : t.seeSound;
            g.sound(snd, actor);
        }
        g.setState(actor, t.seeState);
    }

    // ================================================================== poursuite

    /** A_Chase. */
    void chase(Mobj actor) {
        if (actor.reactionTime > 0) actor.reactionTime--;
        if (actor.threshold > 0) {
            if (actor.target == null || actor.target.health <= 0) actor.threshold = 0;
            else actor.threshold--;
        }
        // tourne vers la direction de marche, par pas de 45°
        if (actor.moveDir < 8) {
            actor.angle = Math.round(actor.angle / (Math.PI / 4)) * (Math.PI / 4);
            double delta = angleDiff(actor.angle - actor.moveDir * Math.PI / 4);
            if (delta > 1e-6) actor.angle -= Math.PI / 4;
            else if (delta < -1e-6) actor.angle += Math.PI / 4;
        }
        if (actor.target == null || !actor.target.has(MobjType.SHOOTABLE)) {
            if (lookForPlayers(actor, true)) return;
            g.setState(actor, actor.type.spawnState);
            return;
        }
        if (actor.has(MobjType.JUSTATTACKED)) {
            actor.flags &= ~MobjType.JUSTATTACKED;
            if (!g.skill.fast()) newChaseDir(actor);        // en cauchemar, il reste face à sa cible
            return;
        }
        if (actor.type.meleeState != State.NULL && checkMeleeRange(actor)) {
            g.sound(actor.type.attackSound, actor);
            g.setState(actor, actor.type.meleeState);
            return;
        }
        // en cauchemar, il tire sans attendre la fin de son pas (movecount)
        if (actor.type.missileState != State.NULL && (g.skill.fast() || actor.moveCount == 0) && checkMissileRange(actor)) {
            g.setState(actor, actor.type.missileState);
            actor.flags |= MobjType.JUSTATTACKED;
            return;
        }
        if (--actor.moveCount < 0 || !move(actor)) newChaseDir(actor);
        if (actor.type.activeSound != null && g.random() < 3) g.sound(actor.type.activeSound, actor);
    }

    private boolean checkMeleeRange(Mobj actor) {
        Mobj t = actor.target;
        if (t == null) return false;
        double dist = approxDistance(t.x - actor.x, t.y - actor.y);
        if (dist >= Combat.MELEE_RANGE - 20 + t.radius) return false;
        return g.combat.checkSight(actor, t);
    }

    /** P_CheckMissileRange : plus la cible est loin, moins le monstre tire souvent. */
    private boolean checkMissileRange(Mobj actor) {
        Mobj t = actor.target;
        if (!g.combat.checkSight(actor, t)) return false;
        if (actor.has(MobjType.JUSTHIT)) {
            actor.flags &= ~MobjType.JUSTHIT;           // il vient d'être touché : riposte
            return true;
        }
        if (actor.reactionTime > 0) return false;
        int dist = (int) (approxDistance(actor.x - t.x, actor.y - t.y) - 64);
        if (actor.type.meleeState == State.NULL) dist -= 128;
        if (actor.type == Info.CYBORG || actor.type == Info.SPIDER || actor.type == Info.SKULL) dist >>= 1;
        dist = Math.min(dist, 200);
        if (actor.type == Info.CYBORG && dist > 160) dist = 160;
        return g.random() >= dist;
    }

    /** P_Move : un pas dans la direction de marche ; ouvre les portes au passage. */
    private boolean move(Mobj actor) {
        if (actor.moveDir == NODIR) return false;
        double tx = actor.x + actor.type.speed * XSPEED[actor.moveDir];
        double ty = actor.y + actor.type.speed * YSPEED[actor.moveDir];
        Physics ph = g.physics;
        if (!ph.tryMove(actor, tx, ty)) {
            // un monstre volant monte ou descend pour passer
            if (actor.has(MobjType.FLOAT) && ph.blockThing == null && ph.tmCeil - ph.tmFloor >= actor.height) {
                actor.z += actor.z < ph.tmFloor ? Physics.FLOAT_SPEED : -Physics.FLOAT_SPEED;
                actor.flags |= MobjType.INFLOAT;
                return true;
            }
            if (ph.specHit.isEmpty()) return false;
            actor.moveDir = NODIR;
            boolean good = false;
            for (int line : java.util.List.copyOf(ph.specHit)) if (g.world.monsterUseLine(line)) good = true;
            return good;
        }
        actor.flags &= ~MobjType.INFLOAT;
        if (!actor.has(MobjType.FLOAT)) actor.z = actor.floorZ;
        return true;
    }

    private boolean tryWalk(Mobj actor) {
        if (!move(actor)) return false;
        actor.moveCount = g.random() & 15;
        return true;
    }

    /** P_NewChaseDir : direction vers la cible, avec contournements et un peu de hasard. */
    private void newChaseDir(Mobj actor) {
        Mobj t = actor.target;
        if (t == null) return;
        int oldDir = actor.moveDir;
        int turnaround = OPPOSITE[oldDir];
        double dx = t.x - actor.x, dy = t.y - actor.y;
        int d1 = dx > 10 ? EAST : dx < -10 ? WEST : NODIR;
        int d2 = dy < -10 ? SOUTH : dy > 10 ? NORTH : NODIR;

        if (d1 != NODIR && d2 != NODIR) {
            actor.moveDir = DIAGS[((dy < 0) ? 2 : 0) + ((dx > 0) ? 1 : 0)];
            if (actor.moveDir != turnaround && tryWalk(actor)) return;
        }
        if (g.random() > 200 || Math.abs(dy) > Math.abs(dx)) {
            int tmp = d1;
            d1 = d2;
            d2 = tmp;
        }
        if (d1 == turnaround) d1 = NODIR;
        if (d2 == turnaround) d2 = NODIR;
        if (d1 != NODIR) {
            actor.moveDir = d1;
            if (tryWalk(actor)) return;
        }
        if (d2 != NODIR) {
            actor.moveDir = d2;
            if (tryWalk(actor)) return;
        }
        if (oldDir != NODIR) {
            actor.moveDir = oldDir;
            if (tryWalk(actor)) return;
        }
        if ((g.random() & 1) != 0) {
            for (int dir = EAST; dir <= SOUTHEAST; dir++) {
                if (dir == turnaround) continue;
                actor.moveDir = dir;
                if (tryWalk(actor)) return;
            }
        } else {
            for (int dir = SOUTHEAST; dir >= EAST; dir--) {
                if (dir == turnaround) continue;
                actor.moveDir = dir;
                if (tryWalk(actor)) return;
            }
        }
        if (turnaround != NODIR) {
            actor.moveDir = turnaround;
            if (tryWalk(actor)) return;
        }
        actor.moveDir = NODIR;
    }

    // ================================================================== attaques

    /** A_FaceTarget : le spectre (flou) se trompe d'angle. */
    void faceTarget(Mobj actor) {
        if (actor.target == null) return;
        actor.flags &= ~MobjType.AMBUSH;
        actor.angle = Math.atan2(actor.target.y - actor.y, actor.target.x - actor.x);
        if (actor.target.has(MobjType.SHADOW)) actor.angle += (g.random() - g.random()) * Math.PI / 1024;   // <<21
    }

    private double spread() {
        return (g.random() - g.random()) * Math.PI / 2048;         // (P_Random()-P_Random())<<20
    }

    void posAttack(Mobj actor) {
        if (actor.target == null) return;
        faceTarget(actor);
        double angle = actor.angle;
        double slope = g.combat.aim(actor, angle, Combat.MISSILE_RANGE);
        g.sound("DSPISTOL", actor);
        g.combat.lineAttack(actor, angle + spread(), Combat.MISSILE_RANGE, slope, (g.random() % 5 + 1) * 3);
    }

    void sposAttack(Mobj actor) {
        if (actor.target == null) return;
        g.sound("DSSHOTGN", actor);
        faceTarget(actor);
        double base = actor.angle;
        double slope = g.combat.aim(actor, base, Combat.MISSILE_RANGE);
        for (int i = 0; i < 3; i++) {
            g.combat.lineAttack(actor, base + spread(), Combat.MISSILE_RANGE, slope, (g.random() % 5 + 1) * 3);
        }
    }

    void troopAttack(Mobj actor) {
        if (actor.target == null) return;
        faceTarget(actor);
        if (checkMeleeRange(actor)) {
            g.sound("DSCLAW", actor);
            g.combat.damage(actor.target, actor, actor, (g.random() % 8 + 1) * 3);
            return;
        }
        g.combat.spawnMissile(actor, actor.target, Info.TROOPSHOT);
    }

    void sargAttack(Mobj actor) {
        if (actor.target == null) return;
        faceTarget(actor);
        if (checkMeleeRange(actor)) g.combat.damage(actor.target, actor, actor, (g.random() % 10 + 1) * 4);
    }

    void headAttack(Mobj actor) {
        if (actor.target == null) return;
        faceTarget(actor);
        if (checkMeleeRange(actor)) {
            g.combat.damage(actor.target, actor, actor, (g.random() % 6 + 1) * 10);
            return;
        }
        g.combat.spawnMissile(actor, actor.target, Info.HEADSHOT);
    }

    void bruisAttack(Mobj actor) {
        if (actor.target == null) return;
        if (checkMeleeRange(actor)) {
            g.sound("DSCLAW", actor);
            g.combat.damage(actor.target, actor, actor, (g.random() % 8 + 1) * 10);
            return;
        }
        g.combat.spawnMissile(actor, actor.target, Info.BRUISERSHOT);
    }

    /** A_SkullAttack : l'âme perdue fonce sur sa cible. */
    void skullAttack(Mobj actor) {
        Mobj t = actor.target;
        if (t == null) return;
        actor.flags |= MobjType.SKULLFLY;
        g.sound(actor.type.attackSound, actor);
        faceTarget(actor);
        actor.momX = SKULL_SPEED * Math.cos(actor.angle);
        actor.momY = SKULL_SPEED * Math.sin(actor.angle);
        double dist = Math.max(1, approxDistance(t.x - actor.x, t.y - actor.y) / SKULL_SPEED);
        actor.momZ = (t.z + t.height / 2 - actor.z) / dist;
    }

    void cyberAttack(Mobj actor) {
        if (actor.target == null) return;
        faceTarget(actor);
        g.combat.spawnMissile(actor, actor.target, Info.ROCKET);
    }

    void spidRefire(Mobj actor) {
        faceTarget(actor);
        if (g.random() < 10) return;
        if (actor.target == null || actor.target.health <= 0 || !g.combat.checkSight(actor, actor.target)) {
            g.setState(actor, actor.type.seeState);
        }
    }

    // ================================================================== mort

    void scream(Mobj actor) {
        MobjType t = actor.type;
        if (t.deathSound == null) return;
        g.sound(t.deathVariants > 1 ? t.deathSound + (1 + g.random() % t.deathVariants) : t.deathSound, actor);
    }

    /**
     * A_BossDeath : quand le dernier boss du type meurt.
     * E1M8 (barons) et E4M8 (spider) abaissent le sol 666, E4M6 (cyberdémon) ouvre la porte 666,
     * E2M8 et E3M8 terminent le niveau.
     */
    void bossDeath(Mobj actor) {
        String map = g.map.name();
        boolean applies = switch (map) {
            case "E1M8" -> actor.type == Info.BRUISER;
            case "E2M8", "E4M6" -> actor.type == Info.CYBORG;
            case "E3M8", "E4M8" -> actor.type == Info.SPIDER;
            default -> false;
        };
        if (!applies || g.ps.health <= 0) return;
        for (Mobj m : g.mobjs) if (m != actor && m.type == actor.type && m.health > 0 && !m.removed) return;
        switch (map) {
            case "E1M8", "E4M8" -> g.world.bossLowerFloor666();
            case "E4M6" -> g.world.bossOpenDoor666();
            default -> g.world.exitNow(false);
        }
    }
}

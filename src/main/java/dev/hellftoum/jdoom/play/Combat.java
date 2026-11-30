package dev.hellftoum.jdoom.play;

import dev.hellftoum.jdoom.map.DoomMap;
import dev.hellftoum.jdoom.map.DoomMap.Linedef;
import dev.hellftoum.jdoom.map.DoomMap.Vertex;
import dev.hellftoum.jdoom.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Tir, visée, ligne de vue, explosions et dégâts (p_map.c, p_sight.c, p_inter.c).
 * Les tracés énumèrent les lignes et les objets coupés par le rayon, triés par distance,
 * comme P_PathTraverse.
 */
final class Combat {

    static final double MISSILE_RANGE = 2048, MELEE_RANGE = 64;
    private static final double MAX_SLOPE = 100.0 / 160;

    private final GameLevel g;
    private final World w;
    private final DoomMap map;

    /** Cible trouvée par le dernier aim (linetarget). */
    Mobj lineTarget;

    Combat(GameLevel g) {
        this.g = g;
        this.w = g.world;
        this.map = g.map;
    }

    // ================================================================== tracés

    private record Hit(double frac, int line, Mobj thing) { }

    private List<Hit> trace(double x0, double y0, double x1, double y1, Mobj ignore) {
        List<Hit> hits = new ArrayList<>();
        List<Linedef> lines = map.linedefs();
        g.grid.segment(x0, y0, x1, y1, i -> {
            Linedef l = lines.get(i);
            Vertex a = map.v1(l), b = map.v2(l);
            double t = segment(x0, y0, x1, y1, a.x(), a.y(), b.x(), b.y());
            if (t >= 0) hits.add(new Hit(t, i, null));
            return true;
        });
        double dx = x1 - x0, dy = y1 - y0, len = Math.hypot(dx, dy);
        g.things.segment(x0, y0, x1, y1, th -> {
            if (th == ignore || !th.has(MobjType.SHOOTABLE)) return true;
            // entrée du rayon dans le cercle de l'objet
            double fx = th.x - x0, fy = th.y - y0;
            double along = (fx * dx + fy * dy) / len;
            if (along < 0) return true;
            double perp2 = fx * fx + fy * fy - along * along;
            double r2 = th.radius * th.radius;
            if (perp2 > r2) return true;
            double t = (along - Math.sqrt(r2 - perp2)) / len;
            if (t <= 1) hits.add(new Hit(Math.max(0, t), -1, th));
            return true;
        });
        hits.sort((p, q) -> Double.compare(p.frac, q.frac));
        return hits;
    }

    private static double segment(double x0, double y0, double x1, double y1, double ax, double ay, double bx, double by) {
        double rx = x1 - x0, ry = y1 - y0, sx = bx - ax, sy = by - ay;
        double den = rx * sy - ry * sx;
        if (den == 0) return -1;
        double t = ((ax - x0) * sy - (ay - y0) * sx) / den;
        double u = ((ax - x0) * ry - (ay - y0) * rx) / den;
        return t >= 0 && t <= 1 && u >= 0 && u <= 1 ? t : -1;
    }

    private double shootZ(Mobj m) {
        return m.z + m.height / 2 + 8;
    }

    // ================================================================== visée (P_AimLineAttack)

    /** Pente vers la première cible tirable dans cette direction ; renseigne {@link #lineTarget}. */
    double aim(Mobj shooter, double angle, double range) {
        lineTarget = null;
        double x1 = shooter.x + Math.cos(angle) * range, y1 = shooter.y + Math.sin(angle) * range;
        double sz = shootZ(shooter);
        double top = MAX_SLOPE, bottom = -MAX_SLOPE;
        for (Hit h : trace(shooter.x, shooter.y, x1, y1, shooter)) {
            double dist = Math.max(1, range * h.frac);
            if (h.thing == null) {
                Linedef l = map.linedefs().get(h.line);
                if (!l.twoSided()) return 0;
                int fs = w.frontSectorOf(h.line), bs = w.backSectorOf(h.line);
                double openTop = Math.min(w.ceilH[fs], w.ceilH[bs]), openBottom = Math.max(w.floorH[fs], w.floorH[bs]);
                if (openBottom >= openTop) return 0;
                if (w.floorH[fs] != w.floorH[bs]) bottom = Math.max(bottom, (openBottom - sz) / dist);
                if (w.ceilH[fs] != w.ceilH[bs]) top = Math.min(top, (openTop - sz) / dist);
                if (top <= bottom) return 0;
                continue;
            }
            Mobj th = h.thing;
            double thTop = (th.z + th.height - sz) / dist;
            if (thTop < bottom) continue;
            double thBottom = (th.z - sz) / dist;
            if (thBottom > top) continue;
            thTop = Math.min(thTop, top);
            thBottom = Math.max(thBottom, bottom);
            lineTarget = th;
            return (thTop + thBottom) / 2;
        }
        return 0;
    }

    /** P_BulletSlope : visée automatique verticale, avec deux essais à ±5,6°. */
    double bulletSlope(Mobj shooter, double angle) {
        double slope = aim(shooter, angle, 1024);
        if (lineTarget == null) slope = aim(shooter, angle + Math.PI / 32, 1024);
        if (lineTarget == null) slope = aim(shooter, angle - Math.PI / 32, 1024);
        return lineTarget == null ? 0 : slope;
    }

    // ================================================================== tir (P_LineAttack)

    void lineAttack(Mobj shooter, double angle, double range, double slope, int damage) {
        double x1 = shooter.x + Math.cos(angle) * range, y1 = shooter.y + Math.sin(angle) * range;
        double sz = shootZ(shooter);
        for (Hit h : trace(shooter.x, shooter.y, x1, y1, shooter)) {
            double dist = range * h.frac;
            if (h.thing == null) {
                int line = h.line;
                if (w.lineSpecial[line] != 0) w.shootLine(line);
                Linedef l = map.linedefs().get(line);
                boolean hit = !l.twoSided();
                if (!hit) {
                    int fs = w.frontSectorOf(line), bs = w.backSectorOf(line);
                    double openTop = Math.min(w.ceilH[fs], w.ceilH[bs]), openBottom = Math.max(w.floorH[fs], w.floorH[bs]);
                    double d = Math.max(1, dist);
                    if (w.floorH[fs] != w.floorH[bs] && (openBottom - sz) / d > slope) hit = true;
                    if (w.ceilH[fs] != w.ceilH[bs] && (openTop - sz) / d < slope) hit = true;
                }
                if (!hit) continue;
                // impact sur le mur, 4 unités devant
                double f = Math.max(0, h.frac - 4 / range);
                double px = shooter.x + (x1 - shooter.x) * f, py = shooter.y + (y1 - shooter.y) * f;
                double pz = sz + slope * f * range;
                int fs = w.frontSectorOf(line);
                if (w.isSky(fs) && pz > w.ceilH[fs]) return;           // tir dans le ciel
                int bs = w.backSectorOf(line);
                if (bs >= 0 && w.isSky(bs) && pz > w.ceilH[bs]) return;
                spawnPuff(px, py, pz, range == MELEE_RANGE || range == MELEE_RANGE + 1);
                return;
            }
            Mobj th = h.thing;
            double d = Math.max(1, dist);
            if ((th.z + th.height - sz) / d < slope) continue;          // passe au-dessus
            if ((th.z - sz) / d > slope) continue;                      // passe en dessous
            double f = Math.max(0, h.frac - 10 / range);
            double px = shooter.x + (x1 - shooter.x) * f, py = shooter.y + (y1 - shooter.y) * f;
            double pz = sz + slope * f * range;
            if (th.has(MobjType.NOBLOOD)) spawnPuff(px, py, pz, false);
            else spawnBlood(px, py, pz, damage);
            if (damage > 0) damage(th, shooter, shooter, damage);
            lineTarget = th;
            return;
        }
    }

    void spawnPuff(double x, double y, double z, boolean melee) {
        Mobj p = g.spawn(Info.PUFF, x, y, z + (g.random() - g.random()) / 64.0);
        p.momZ = 1;
        p.tics = Math.max(1, p.tics - (g.random() & 3));
        if (melee) g.setState(p, Info.PUFF.spawnState + 2);
    }

    void spawnBlood(double x, double y, double z, int damage) {
        Mobj b = g.spawn(Info.BLOOD, x, y, z + (g.random() - g.random()) / 64.0);
        b.momZ = 2;
        b.tics = Math.max(1, b.tics - (g.random() & 3));
        if (damage <= 12 && damage >= 9) g.setState(b, Info.BLOOD.spawnState + 1);
        else if (damage < 9) g.setState(b, Info.BLOOD.spawnState + 2);
    }

    // ================================================================== ligne de vue (P_CheckSight)

    boolean checkSight(Mobj from, Mobj to) {
        if (map.rejected(from.sector, to.sector)) return false;
        double eye = from.z + from.height - from.height / 4;
        sightTop = to.z + to.height - eye;
        sightBottom = to.z - eye;
        List<Linedef> lines = map.linedefs();
        return g.grid.segment(from.x, from.y, to.x, to.y, i -> {
            Linedef l = lines.get(i);
            Vertex a = map.v1(l), b = map.v2(l);
            double t = segment(from.x, from.y, to.x, to.y, a.x(), a.y(), b.x(), b.y());
            if (t < 0) return true;
            if (!l.twoSided()) return false;
            int fs = w.frontSectorOf(i), bs = w.backSectorOf(i);
            if (w.floorH[fs] == w.floorH[bs] && w.ceilH[fs] == w.ceilH[bs]) return true;
            double openTop = Math.min(w.ceilH[fs], w.ceilH[bs]), openBottom = Math.max(w.floorH[fs], w.floorH[bs]);
            if (openBottom >= openTop) return false;
            double frac = Math.max(t, 1e-6);
            if (w.floorH[fs] != w.floorH[bs]) sightBottom = Math.max(sightBottom, (openBottom - eye) / frac);
            if (w.ceilH[fs] != w.ceilH[bs]) sightTop = Math.min(sightTop, (openTop - eye) / frac);
            return sightTop > sightBottom;
        });
    }

    private double sightTop, sightBottom;

    // ================================================================== explosions

    /** P_RadiusAttack : dégâts = rayon - distance, si l'objet voit le centre de l'explosion. */
    void radiusAttack(Mobj spot, Mobj source, int damage) {
        List<Mobj> near = new ArrayList<>();
        g.things.box(spot.x - damage, spot.y - damage, spot.x + damage, spot.y + damage, near::add);
        for (Mobj th : near) {
            if (th.removed || !th.has(MobjType.SHOOTABLE)) continue;
            if (th.type == Info.CYBORG || th.type == Info.SPIDER) continue;
            double dist = Math.max(Math.abs(th.x - spot.x), Math.abs(th.y - spot.y)) - th.radius;
            if (dist < 0) dist = 0;
            if (dist >= damage) continue;
            if (checkSight(th, spot)) damage(th, spot, source, (int) (damage - dist));
        }
    }

    /** A_BFGSpray : 40 rayons sur 90° devant le tireur, 15 tirages de 1 à 8 chacun. */
    void bfgSpray(Mobj ball) {
        Mobj shooter = ball.owner;
        if (shooter == null) return;
        for (int i = 0; i < 40; i++) {
            double an = ball.angle - Math.PI / 4 + Math.PI / 2 / 40 * i;
            aim(shooter, an, 1024);
            if (lineTarget == null) continue;
            Mobj t = lineTarget;
            g.spawn(Info.EXTRABFG, t.x, t.y, t.z + t.height / 4);
            int dmg = 0;
            for (int j = 0; j < 15; j++) dmg += (g.random() & 7) + 1;
            damage(t, shooter, shooter, dmg);
        }
    }

    // ================================================================== projectiles

    /** P_SpawnMissile : d'un monstre vers sa cible. */
    Mobj spawnMissile(Mobj source, Mobj dest, MobjType type) {
        Mobj m = g.spawn(type, source.x, source.y, source.z + 32);
        g.sound(type.seeSound, m);
        m.owner = source;
        double an = Math.atan2(dest.y - source.y, dest.x - source.x);
        if (dest.has(MobjType.SHADOW)) an += (g.random() - g.random()) * Math.PI / 2048;
        m.angle = an;
        double speed = missileSpeed(type);
        m.momX = speed * Math.cos(an);
        m.momY = speed * Math.sin(an);
        double dist = Math.max(1, Enemy.approxDistance(dest.x - source.x, dest.y - source.y) / speed);
        m.momZ = (dest.z - source.z) / dist;
        checkMissileSpawn(m);
        return m;
    }

    /** Vitesse d'un projectile : en cauchemar, les boules de feu filent à 20 unités/tic (G_InitNew). */
    double missileSpeed(MobjType type) {
        if (g.skill.fast() && (type == Info.TROOPSHOT || type == Info.HEADSHOT || type == Info.BRUISERSHOT)) return 20;
        return type.speed;
    }

    /** P_SpawnPlayerMissile : avec la visée automatique verticale. */
    Mobj spawnPlayerMissile(Mobj source, MobjType type) {
        double an = source.angle;
        double slope = bulletSlope(source, an);
        if (lineTarget != null) an = Math.atan2(lineTarget.y - source.y, lineTarget.x - source.x);
        if (lineTarget == null) an = source.angle;
        Mobj m = g.spawn(type, source.x, source.y, source.z + 32);
        g.sound(type.seeSound, m);
        m.owner = source;
        m.angle = an;
        m.momX = type.speed * Math.cos(an);
        m.momY = type.speed * Math.sin(an);
        m.momZ = type.speed * slope;
        checkMissileSpawn(m);
        return m;
    }

    private void checkMissileSpawn(Mobj m) {
        m.tics = Math.max(1, m.tics - (g.random() & 3));
        m.x += m.momX / 2;
        m.y += m.momY / 2;
        m.z += m.momZ / 2;
        if (!g.physics.tryMove(m, m.x, m.y)) g.physics.explodeMissile(m);
    }

    // ================================================================== dégâts (P_DamageMobj)

    void damage(Mobj target, Mobj inflictor, Mobj source, int damage) {
        if (!target.has(MobjType.SHOOTABLE) || target.health <= 0) return;
        if (target.has(MobjType.SKULLFLY)) target.momX = target.momY = target.momZ = 0;
        if (target.isPlayer && g.skill == Skill.BABY) damage >>= 1;      // dégâts reçus divisés par deux

        // poussée
        boolean chainsaw = source != null && source.isPlayer && g.ps.readyWeapon == Weapon.CHAINSAW;
        if (inflictor != null && !target.has(MobjType.NOCLIP) && !chainsaw) {
            double ang = Math.atan2(target.y - inflictor.y, target.x - inflictor.x);
            double thrust = damage * 12.5 / target.type.mass;
            if (damage < 40 && damage > target.health && target.z - inflictor.z > 64 && (g.random() & 1) != 0) {
                ang += Math.PI;
                thrust *= 4;
            }
            target.momX += thrust * Math.cos(ang);
            target.momY += thrust * Math.sin(ang);
        }

        if (target.isPlayer) {
            PlayerState ps = g.ps;
            // fin d'E1M8 : le secteur 11 ne peut pas tuer, il termine le niveau
            if (w.special[target.sector] == 11 && damage >= target.health) damage = target.health - 1;
            if (ps.invulnerability > 0 && damage < 1000) return;
            if (ps.armorType != 0) {
                int saved = ps.armorType == 1 ? damage / 3 : damage / 2;
                if (ps.armor <= saved) {
                    saved = ps.armor;
                    ps.armorType = 0;
                }
                ps.armor -= saved;
                damage -= saved;
            }
            ps.health = Math.max(0, ps.health - damage);
            ps.attacker = source;
            ps.damageCount = Math.min(100, ps.damageCount + damage);
        }

        target.health -= damage;
        if (target.health <= 0) {
            kill(source, target);
            return;
        }
        if (g.random() < target.type.painChance && !target.has(MobjType.SKULLFLY)) {
            target.flags |= MobjType.JUSTHIT;
            g.setState(target, target.type.painState);
        }
        target.reactionTime = 0;
        if (target.threshold == 0 && source != null && source != target && !target.isPlayer) {
            target.target = source;
            target.threshold = 100;
            if (target.state.index == target.type.spawnState && target.type.seeState != State.NULL) {
                g.setState(target, target.type.seeState);
            }
        }
    }

    /** P_KillMobj. */
    void kill(Mobj source, Mobj target) {
        target.flags &= ~(MobjType.SHOOTABLE | MobjType.FLOAT | MobjType.SKULLFLY);
        if (target.type != Info.SKULL) target.flags &= ~MobjType.NOGRAVITY;
        target.flags |= MobjType.CORPSE | MobjType.DROPOFF;
        target.height /= 4;
        // en solo, les monstres tués par d'autres monstres comptent aussi pour le joueur
        if (target.type.has(MobjType.COUNTKILL)) g.ps.kills++;
        if (target.isPlayer) {
            target.flags &= ~MobjType.SOLID;
            g.ps.health = 0;
            g.ps.extraLight = 0;
        }
        int state = target.health < -target.type.health && target.type.xdeathState != State.NULL
            ? target.type.xdeathState : target.type.deathState;
        g.setState(target, state);
        if (!target.removed) target.tics = Math.max(1, target.tics - (g.random() & 3));

        MobjType drop = target.type == Info.POSSESSED ? Info.BY_DOOMED_NUM.get(Info.CLIP)
            : target.type == Info.SHOTGUY ? Info.BY_DOOMED_NUM.get(Info.SHOTGUN) : null;
        if (drop != null) {
            Mobj d = g.spawn(drop, target.x, target.y, Double.NaN);
            d.flags |= MobjType.DROPPED;
        }
    }
}

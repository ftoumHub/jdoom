package dev.hellftoum.jdoom.play;

import dev.hellftoum.jdoom.map.DoomMap;
import dev.hellftoum.jdoom.map.DoomMap.Linedef;
import dev.hellftoum.jdoom.map.DoomMap.Vertex;
import dev.hellftoum.jdoom.world.Body;
import dev.hellftoum.jdoom.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Déplacements et collisions des objets (p_map.c, p_mobj.c) : P_CheckPosition, P_TryMove,
 * P_XYMovement, P_ZMovement. Comme dans Doom 1, les objets ont une hauteur infinie pour se
 * bloquer entre eux ; seuls les projectiles tiennent compte de la hauteur.
 */
final class Physics {

    static final double MAX_STEP = 24, FLOAT_SPEED = 4, GRAVITY = 1, FRICTION = 0xe800 / 65536.0,
        STOP_SPEED = 0x1000 / 65536.0, MAX_MOVE = 30;

    private final GameLevel g;
    private final World w;
    private final DoomMap map;
    private final double[] lax, lay, lbx, lby;
    private final int lineCount;

    // résultat du dernier checkPosition (tmfloorz, tmceilingz, tmdropoffz, ceilingline, spechit)
    double tmFloor, tmCeil, tmDropoff;
    int blockLine = -1;
    Mobj blockThing;
    final List<Integer> specHit = new ArrayList<>();

    Physics(GameLevel g) {
        this.g = g;
        this.w = g.world;
        this.map = g.map;
        lineCount = map.linedefs().size();
        lax = new double[lineCount]; lay = new double[lineCount]; lbx = new double[lineCount]; lby = new double[lineCount];
        for (int i = 0; i < lineCount; i++) {
            Linedef l = map.linedefs().get(i);
            Vertex a = map.v1(l), b = map.v2(l);
            lax[i] = a.x(); lay[i] = a.y(); lbx[i] = b.x(); lby[i] = b.y();
        }
    }

    // ================================================================== géométrie

    private boolean near(int i, double x, double y, double r) {
        if (Math.min(lax[i], lbx[i]) > x + r || Math.max(lax[i], lbx[i]) < x - r
            || Math.min(lay[i], lby[i]) > y + r || Math.max(lay[i], lby[i]) < y - r) return false;
        double dx = lbx[i] - lax[i], dy = lby[i] - lay[i], len2 = dx * dx + dy * dy;
        double t = len2 == 0 ? 0 : Math.clamp(((x - lax[i]) * dx + (y - lay[i]) * dy) / len2, 0, 1);
        return Math.hypot(x - lax[i] - t * dx, y - lay[i] - t * dy) < r;
    }

    int side(int line, double x, double y) {
        double cross = (lbx[line] - lax[line]) * (y - lay[line]) - (lby[line] - lay[line]) * (x - lax[line]);
        return cross <= 0 ? 0 : 1;
    }

    private double hf, hc;

    /** Sol le plus haut et plafond le plus bas sous l'objet. */
    void updateHeights(Mobj m) {
        m.sector = map.sectorIndexAt(m.x, m.y);
        hf = w.floorH[m.sector];
        hc = w.ceilH[m.sector];
        double r = m.radius;
        g.grid.box(m.x - r, m.y - r, m.x + r, m.y + r, i -> {
            if (!near(i, m.x, m.y, r)) return true;
            Linedef l = map.linedefs().get(i);
            if (!l.twoSided()) return true;
            int fs = w.frontSectorOf(i), bs = w.backSectorOf(i);
            hf = Math.max(hf, Math.max(w.floorH[fs], w.floorH[bs]));
            hc = Math.min(hc, Math.min(w.ceilH[fs], w.ceilH[bs]));
            return true;
        });
        m.floorZ = hf;
        m.ceilingZ = hc;
    }

    boolean touches(Mobj m, int sector) {
        if (m.sector == sector) return true;
        for (int l : w.sectorLines(sector)) if (near(l, m.x, m.y, Math.max(m.radius, 1))) return true;
        return false;
    }

    // ================================================================== P_CheckPosition

    boolean checkPosition(Mobj m, double x, double y) {
        int sec = map.sectorIndexAt(x, y);
        tmFloor = tmDropoff = w.floorH[sec];
        tmCeil = w.ceilH[sec];
        blockLine = -1;
        blockThing = null;
        specHit.clear();
        if (m.has(MobjType.NOCLIP)) return true;

        // objets des cases voisines (P_BlockThingsIterator / PIT_CheckThing)
        double r = m.radius;
        boolean free = g.things.box(x - r, y - r, x + r, y + r, th -> {
            if (th == m) return true;
            if (!th.has(MobjType.SOLID | MobjType.SPECIAL | MobjType.SHOOTABLE)) return true;
            double block = th.radius + r;
            if (Math.abs(th.x - x) >= block || Math.abs(th.y - y) >= block) return true;
            if (checkThing(m, th)) return true;
            blockThing = th;
            return false;
        });
        if (!free) return false;
        // lignes
        boolean missile = m.has(MobjType.MISSILE);
        return g.grid.box(x - r, y - r, x + r, y + r, i -> {
            if (!near(i, x, y, r)) return true;
            Linedef l = map.linedefs().get(i);
            if (!l.twoSided()) { blockLine = i; return false; }
            if (!missile) {
                if (l.has(Linedef.BLOCKING)) { blockLine = i; return false; }
                if (!m.isPlayer && l.has(Linedef.BLOCK_MONSTERS)) { blockLine = i; return false; }
            }
            int fs = w.frontSectorOf(i), bs = w.backSectorOf(i);
            double openTop = Math.min(w.ceilH[fs], w.ceilH[bs]);
            double openBottom = Math.max(w.floorH[fs], w.floorH[bs]);
            double lowFloor = Math.min(w.floorH[fs], w.floorH[bs]);
            if (openTop < tmCeil) { tmCeil = openTop; blockLine = i; }
            if (openBottom > tmFloor) tmFloor = openBottom;
            if (lowFloor < tmDropoff) tmDropoff = lowFloor;
            if (w.lineSpecial[i] != 0) specHit.add(i);
            return true;
        });
    }

    /** PIT_CheckThing : vrai si {@code m} peut passer malgré {@code th}. */
    private boolean checkThing(Mobj m, Mobj th) {
        if (m.has(MobjType.SKULLFLY)) {                         // l'âme perdue percute
            int damage = (g.random() % 8 + 1) * m.type.damage;
            g.combat.damage(th, m, m, damage);
            m.flags &= ~MobjType.SKULLFLY;
            m.momX = m.momY = m.momZ = 0;
            g.setState(m, m.type.spawnState);
            return false;
        }
        if (m.has(MobjType.MISSILE)) {
            if (m.z > th.z + th.height || m.z + m.height < th.z) return true;   // passe dessus ou dessous
            if (m.owner != null && (m.owner.type == th.type)) {
                if (th == m.owner) return true;
                if (!th.isPlayer) return false;                  // explose sans blesser un congénère
            }
            if (!th.has(MobjType.SHOOTABLE)) return !th.has(MobjType.SOLID);
            int damage = (g.random() % 8 + 1) * m.type.damage;
            g.combat.damage(th, m, m.owner, damage);
            return false;
        }
        if (th.has(MobjType.SPECIAL)) return !th.has(MobjType.SOLID);   // ramassé par Pickups
        return !th.has(MobjType.SOLID);
    }

    /** Objet solide qui empêche {@code self} d'être en (x, y). */
    Mobj thingAt(Mobj self, double x, double y) {
        found = null;
        double r = self.radius;
        g.things.box(x - r, y - r, x + r, y + r, th -> {
            if (th == self || !th.has(MobjType.SOLID)) return true;
            double block = th.radius + r;
            if (Math.abs(th.x - x) >= block || Math.abs(th.y - y) >= block) return true;
            found = th;
            return false;
        });
        return found;
    }

    private Mobj found;

    // ================================================================== P_TryMove

    boolean tryMove(Mobj m, double x, double y) {
        if (!checkPosition(m, x, y)) return false;
        if (!m.has(MobjType.NOCLIP)) {
            if (tmCeil - tmFloor < m.height) return false;
            if (tmCeil - m.z < m.height) return false;
            if (tmFloor - m.z > MAX_STEP) return false;
            if (!m.has(MobjType.DROPOFF | MobjType.FLOAT) && tmFloor - tmDropoff > MAX_STEP) return false;
        }
        double ox = m.x, oy = m.y;
        m.x = x;
        m.y = y;
        m.floorZ = tmFloor;
        m.ceilingZ = tmCeil;
        m.sector = map.sectorIndexAt(x, y);
        g.moved(m);
        if (!m.has(MobjType.NOCLIP) && !m.has(MobjType.MISSILE) && !m.isPlayer) {
            for (int line : List.copyOf(specHit)) {
                int before = side(line, ox, oy), after = side(line, x, y);
                if (before != after) w.monsterCrossLine(line, before, body(m));
            }
        }
        return true;
    }

    /** Vue d'un monstre comme {@link Body}, pour les téléporteurs. */
    Body body(Mobj m) {
        return new Body() {
            public double x() { return m.x; }
            public double y() { return m.y; }
            public double z() { return m.z; }
            public double angle() { return m.angle; }
            public void teleport(double nx, double ny, double nz, double na) {
                m.x = nx;
                m.y = ny;
                m.z = nz;
                m.angle = na;
                m.momX = m.momY = m.momZ = 0;
                m.reactionTime = 18;
                updateHeights(m);
                g.moved(m);
            }
        };
    }

    // ================================================================== mouvements

    /** P_XYMovement : avance selon l'élan, explose les projectiles bloqués, frotte au sol. */
    void xyMovement(Mobj m) {
        if (m.momX == 0 && m.momY == 0) {
            if (m.has(MobjType.SKULLFLY)) {
                m.flags &= ~MobjType.SKULLFLY;
                m.momZ = 0;
                g.setState(m, m.type.spawnState);
            }
            return;
        }
        m.momX = Math.clamp(m.momX, -MAX_MOVE, MAX_MOVE);
        m.momY = Math.clamp(m.momY, -MAX_MOVE, MAX_MOVE);
        double xmove = m.momX, ymove = m.momY;
        do {
            double px, py;
            if (Math.abs(xmove) > MAX_MOVE / 2 || Math.abs(ymove) > MAX_MOVE / 2) {
                px = m.x + xmove / 2;
                py = m.y + ymove / 2;
                xmove /= 2;
                ymove /= 2;
            } else {
                px = m.x + xmove;
                py = m.y + ymove;
                xmove = ymove = 0;
            }
            if (!tryMove(m, px, py)) {
                if (m.has(MobjType.MISSILE)) {
                    // un projectile qui touche le ciel disparaît sans exploser
                    if (blockLine >= 0 && blockThing == null) {
                        int bs = w.backSectorOf(blockLine);
                        if (bs >= 0 && w.isSky(bs) && m.z > w.ceilH[bs]) { g.remove(m); return; }
                    }
                    explodeMissile(m);
                } else {
                    m.momX = m.momY = 0;
                }
                return;
            }
        } while (xmove != 0 || ymove != 0);

        if (m.has(MobjType.MISSILE | MobjType.SKULLFLY)) return;
        if (m.z > m.floorZ) return;                                  // en l'air : pas de frottement
        if (Math.abs(m.momX) < STOP_SPEED && Math.abs(m.momY) < STOP_SPEED) {
            m.momX = m.momY = 0;
        } else {
            m.momX *= FRICTION;
            m.momY *= FRICTION;
        }
    }

    /** P_ZMovement : gravité, vol des monstres volants, projectiles qui touchent sol ou plafond. */
    void zMovement(Mobj m) {
        m.z += m.momZ;
        if (m.has(MobjType.FLOAT) && m.target != null && !m.has(MobjType.SKULLFLY) && !m.has(MobjType.INFLOAT)) {
            double dist = Enemy.approxDistance(m.x - m.target.x, m.y - m.target.y);
            double delta = m.target.z + m.height / 2 - m.z;
            if (delta < 0 && dist < -delta * 3) m.z -= FLOAT_SPEED;
            else if (delta > 0 && dist < delta * 3) m.z += FLOAT_SPEED;
        }
        if (m.z <= m.floorZ) {
            if (m.has(MobjType.SKULLFLY)) m.momZ = -m.momZ;
            if (m.momZ < 0) m.momZ = 0;
            m.z = m.floorZ;
            if (m.has(MobjType.MISSILE)) { explodeMissile(m); return; }
        } else if (!m.has(MobjType.NOGRAVITY)) {
            m.momZ = m.momZ == 0 ? -GRAVITY * 2 : m.momZ - GRAVITY;
        }
        if (m.z + m.height > m.ceilingZ) {
            if (m.momZ > 0) m.momZ = 0;
            m.z = m.ceilingZ - m.height;
            if (m.has(MobjType.SKULLFLY)) m.momZ = -m.momZ;
            if (m.has(MobjType.MISSILE)) {
                if (w.isSky(m.sector)) { g.remove(m); return; }
                explodeMissile(m);
            }
        }
    }

    /** P_ExplodeMissile. */
    void explodeMissile(Mobj m) {
        m.momX = m.momY = m.momZ = 0;
        g.setState(m, m.type.deathState);
        if (m.removed) return;
        m.tics = Math.max(1, m.tics - (g.random() & 3));
        m.flags &= ~MobjType.MISSILE;
        g.sound(m.type.deathSound, m);
    }
}

package dev.hellftoum.jdoom.world;

import dev.hellftoum.jdoom.Game;
import dev.hellftoum.jdoom.map.DoomMap;
import dev.hellftoum.jdoom.map.DoomMap.Linedef;
import dev.hellftoum.jdoom.map.DoomMap.Sector;
import dev.hellftoum.jdoom.map.DoomMap.Sidedef;
import dev.hellftoum.jdoom.map.DoomMap.Thing;
import dev.hellftoum.jdoom.map.DoomMap.Vertex;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * État vivant d'une carte : hauteurs, lumières et flats des secteurs, textures et décalages des
 * côtés, objets ramassables, clés, et tous les mécanismes de Doom (p_doors.c, p_plats.c,
 * p_floor.c, p_ceilng.c, p_lights.c, p_switch.c, p_spec.c, p_telept.c).
 * <p>
 * Le monde avance par tics de 1/35 s, comme Doom : les vitesses et durées sont celles d'origine
 * (porte : 2 unités/tic et 150 tics d'attente, ascenseur : 4 unités/tic et 3 s, etc.).
 * <p>
 * Sauvegarde (p_saveg.c) : tout l'état vivant, thinkers compris, est sérialisé ; la carte, le
 * joueur et les liens vers le son, le rendu et les acteurs sont {@code transient} et rebranchés
 * par {@link #restore}.
 */
public final class World implements java.io.Serializable {

    public static final double TIC = 1.0 / 35;

    // vitesses de Doom, en unités par tic
    static final int VDOORSPEED = 2, VDOORWAIT = 150;
    static final int PLATSPEED = 1, PLATWAIT = 3;
    static final int FLOORSPEED = 1, CEILSPEED = 1;

    public enum Key { BLUE, YELLOW, RED }

    public enum Exit { NONE, NORMAL, SECRET }

    /** Notifié quand une texture ou un flat change (interrupteur, sol qui change d'aspect). */
    public interface Listener {
        void sidedefChanged(int sidedef);
        void sectorChanged(int sector);
        Listener NONE = new Listener() {
            public void sidedefChanged(int sidedef) { }
            public void sectorChanged(int sector) { }
        };
    }

    /**
     * Qui occupe un secteur qui bouge (P_ChangeSector) : tout tient-il encore entre sol et plafond ?
     * Avec {@code crush}, ce qui ne tient pas est écrasé (dégâts) au lieu de bloquer.
     */
    public interface Occupancy {
        boolean fits(int sector, boolean crush);
    }

    /** Objet de la carte tel que posé dans le WAD (sert aux téléporteurs). */
    public static final class WorldThing implements java.io.Serializable {
        public final double x, y, angle;
        public final int type, sector;
        public boolean removed;

        WorldThing(double x, double y, double angle, int type, int sector) {
            this.x = x;
            this.y = y;
            this.angle = angle;
            this.type = type;
            this.sector = sector;
        }
    }

    /** La carte du WAD : relue au chargement d'une sauvegarde, pas enregistrée. */
    public transient DoomMap map;
    public final int[] floorH, ceilH, light, special, tag;
    public final String[] floorPic, ceilPic;
    public final int[] sideXOffset;
    /**
     * Hauteurs et décalages au début du tic en cours, pour dessiner entre deux tics (voir
     * {@code RenderMap.interpolate}) ; recopiés au début de chaque {@link #tick}.
     */
    public final int[] prevFloorH, prevCeilH, prevSideXOffset;
    public final String[] sideUpper, sideMiddle, sideLower;
    public final int[] lineSpecial;
    public final List<WorldThing> things = new ArrayList<>();
    public final Set<Key> keys = EnumSet.noneOf(Key.class);

    final int[][] sectorLines;
    final Mover[] sectorMover;
    private final List<Thinker> thinkers = new ArrayList<>();
    private final List<Thinker> added = new ArrayList<>();
    private final List<Integer> scrollers = new ArrayList<>();
    private transient Body player;
    /** Le hasard du jeu (P_Random), partagé avec les acteurs du niveau. */
    public final DoomRandom rng;

    private transient Game.Sfx sfx = Game.Sfx.NONE;
    private transient Listener listener = Listener.NONE;
    private transient Occupancy occupancy = (s, crush) -> playerFitsAfterChange(s);
    private double accumulator;
    public int tics;
    public String message = "";
    public double messageTime;
    public Exit exit = Exit.NONE;
    public int secretsFound;
    public final int secretsTotal;
    private Set<Integer> touched = Set.of();

    public World(DoomMap map, Body player) {
        this(map, player, new DoomRandom());
    }

    public World(DoomMap map, Body player, DoomRandom rng) {
        this.rng = rng;
        this.map = map;
        this.player = player;
        List<Sector> secs = map.sectors();
        int ns = secs.size();
        floorH = new int[ns]; ceilH = new int[ns]; light = new int[ns]; special = new int[ns]; tag = new int[ns];
        floorPic = new String[ns]; ceilPic = new String[ns];
        for (int i = 0; i < ns; i++) {
            Sector s = secs.get(i);
            floorH[i] = s.floor(); ceilH[i] = s.ceiling(); light[i] = s.light();
            special[i] = s.special(); tag[i] = s.tag();
            floorPic[i] = s.floorFlat(); ceilPic[i] = s.ceilingFlat();
        }
        List<Sidedef> sides = map.sidedefs();
        sideXOffset = new int[sides.size()];
        sideUpper = new String[sides.size()]; sideMiddle = new String[sides.size()]; sideLower = new String[sides.size()];
        for (int i = 0; i < sides.size(); i++) {
            Sidedef s = sides.get(i);
            sideXOffset[i] = s.xOffset();
            sideUpper[i] = s.upper(); sideMiddle[i] = s.middle(); sideLower[i] = s.lower();
        }
        prevFloorH = floorH.clone();
        prevCeilH = ceilH.clone();
        prevSideXOffset = sideXOffset.clone();
        List<Linedef> lines = map.linedefs();
        lineSpecial = new int[lines.size()];
        List<List<Integer>> byS = new ArrayList<>();
        for (int i = 0; i < ns; i++) byS.add(new ArrayList<>());
        for (int i = 0; i < lines.size(); i++) {
            Linedef l = lines.get(i);
            lineSpecial[i] = l.special();
            int f = sides.get(l.front()).sector();
            byS.get(f).add(i);
            if (l.twoSided()) {
                int b = sides.get(l.back()).sector();
                if (b != f) byS.get(b).add(i);
            }
            if (l.special() == 48) scrollers.add(l.front());
        }
        sectorLines = new int[ns][];
        for (int i = 0; i < ns; i++) sectorLines[i] = byS.get(i).stream().mapToInt(Integer::intValue).toArray();
        sectorMover = new Mover[ns];

        for (Thing t : map.things()) {
            if (!t.inSinglePlayer(Thing.SKILL_MEDIUM) || t.type() <= 4 || t.type() == 11) continue;
            things.add(new WorldThing(t.x(), t.y(), Math.toRadians(t.angle()), t.type(), map.sectorIndexAt(t.x(), t.y())));
        }
        int secrets = 0;
        for (int i = 0; i < ns; i++) {
            spawnSectorSpecial(i);
            if (special[i] == 9) secrets++;
        }
        secretsTotal = secrets;
    }

    /** Après le chargement d'une sauvegarde : la carte relue et le joueur, liens remis par défaut. */
    public void restore(DoomMap map, Body player) {
        this.map = map;
        this.player = player;
        sfx = Game.Sfx.NONE;
        listener = Listener.NONE;
        occupancy = (s, crush) -> playerFitsAfterChange(s);
        teleportListener = null;
    }

    public void setSfx(Game.Sfx sfx) { this.sfx = sfx; }
    public void setListener(Listener l) { this.listener = l; }
    public void setOccupancy(Occupancy o) { this.occupancy = o; }

    void sound(String lump, int sector) {
        // son placé au centre approximatif du secteur : premier sommet d'une de ses lignes
        int[] ls = sectorLines[sector];
        if (ls.length == 0) { sfx.play(lump, player.x(), player.y()); return; }
        Vertex v = map.v1(map.linedefs().get(ls[0]));
        sfx.play(lump, v.x(), v.y());
    }

    void say(String msg) {
        message = msg;
        messageTime = 3;
    }

    // ================================================================== temps

    /** Avance le monde du temps écoulé, par tics entiers. */
    private void savePrevious() {
        System.arraycopy(floorH, 0, prevFloorH, 0, floorH.length);
        System.arraycopy(ceilH, 0, prevCeilH, 0, ceilH.length);
        System.arraycopy(sideXOffset, 0, prevSideXOffset, 0, sideXOffset.length);
    }

    public void update(double dt) {
        messageTime = Math.max(0, messageTime - dt);
        accumulator += dt;
        while (accumulator >= TIC) {
            accumulator -= TIC;
            tick();
        }
    }

    public void tick() {
        savePrevious();
        tics++;
        touched = touchedSectors(player.x(), player.y());
        for (Iterator<Thinker> it = thinkers.iterator(); it.hasNext(); ) {
            Thinker t = it.next();
            if (t.tick()) {
                it.remove();
                if (t instanceof Mover m && sectorMover[m.sector] == m) sectorMover[m.sector] = null;
            }
        }
        thinkers.addAll(added);
        added.clear();
        for (int side : scrollers) sideXOffset[side]++;
        playerInSector();
    }

    void add(Thinker t) {
        added.add(t);
        if (t instanceof Mover m) sectorMover[m.sector] = m;
    }

    private void playerInSector() {
        int sec = map.sectorIndexAt(player.x(), player.y());
        if (special[sec] == 9 && player.z() <= floorH[sec]) {
            special[sec] = 0;
            secretsFound++;
            say("PASSAGE SECRET !");
            sfx.play("DSITEMUP", player.x(), player.y());
        }
    }

    public static Key keyOf(int type) {
        return switch (type) {
            case 5, 40 -> Key.BLUE;
            case 6, 39 -> Key.YELLOW;
            case 13, 38 -> Key.RED;
            default -> null;
        };
    }

    public static String keyMessage(int type) {
        return switch (type) {
            case 5 -> "CARTE D'ACCES BLEUE RAMASSEE.";
            case 6 -> "CARTE D'ACCES JAUNE RAMASSEE.";
            case 13 -> "CARTE D'ACCES ROUGE RAMASSEE.";
            case 40 -> "CRANE BLEU RAMASSE.";
            case 39 -> "CRANE JAUNE RAMASSE.";
            default -> "CRANE ROUGE RAMASSE.";
        };
    }

    // ================================================================== géométrie

    /** Lignes qui bordent un secteur. */
    public int[] sectorLines(int sector) {
        return sectorLines[sector];
    }

    public boolean isSky(int sector) {
        return "F_SKY1".equals(ceilPic[sector]);
    }

    public int otherSector(int line, int sector) {
        Linedef l = map.linedefs().get(line);
        if (!l.twoSided()) return -1;
        int f = map.sidedefs().get(l.front()).sector(), b = map.sidedefs().get(l.back()).sector();
        return f == sector ? b : f;
    }

    public int frontSectorOf(int line) {
        return map.sidedefs().get(map.linedefs().get(line).front()).sector();
    }

    public int backSectorOf(int line) {
        Linedef l = map.linedefs().get(line);
        return l.twoSided() ? map.sidedefs().get(l.back()).sector() : -1;
    }

    int lowestFloorSurrounding(int s) {
        int h = floorH[s];
        for (int l : sectorLines[s]) { int o = otherSector(l, s); if (o >= 0) h = Math.min(h, floorH[o]); }
        return h;
    }

    int highestFloorSurrounding(int s) {
        int h = -500;
        for (int l : sectorLines[s]) { int o = otherSector(l, s); if (o >= 0) h = Math.max(h, floorH[o]); }
        return h;
    }

    int nextHighestFloor(int s, int current) {
        int best = Integer.MAX_VALUE;
        for (int l : sectorLines[s]) {
            int o = otherSector(l, s);
            if (o >= 0 && floorH[o] > current) best = Math.min(best, floorH[o]);
        }
        return best == Integer.MAX_VALUE ? current : best;
    }

    int lowestCeilingSurrounding(int s) {
        int h = Integer.MAX_VALUE;
        for (int l : sectorLines[s]) { int o = otherSector(l, s); if (o >= 0) h = Math.min(h, ceilH[o]); }
        return h == Integer.MAX_VALUE ? ceilH[s] : h;
    }

    int highestCeilingSurrounding(int s) {
        int h = 0;
        for (int l : sectorLines[s]) { int o = otherSector(l, s); if (o >= 0) h = Math.max(h, ceilH[o]); }
        return h;
    }

    int minSurroundingLight(int s, int max) {
        int min = max;
        for (int l : sectorLines[s]) { int o = otherSector(l, s); if (o >= 0) min = Math.min(min, light[o]); }
        return min;
    }

    int shortestLowerTexture(int s) {
        // approximation sans les textures : 64 si rien de mieux (raiseToTexture est rare dans Doom 1)
        return 64;
    }

    /** Secteurs touchés par le cercle du joueur (centre + lignes à moins d'un rayon). */
    public Set<Integer> touchedSectors(double x, double y) {
        Set<Integer> out = new HashSet<>();
        out.add(map.sectorIndexAt(x, y));
        List<Linedef> lines = map.linedefs();
        for (Linedef l : lines) {
            Vertex a = map.v1(l), b = map.v2(l);
            if (Math.min(a.x(), b.x()) > x + Body.RADIUS || Math.max(a.x(), b.x()) < x - Body.RADIUS
                || Math.min(a.y(), b.y()) > y + Body.RADIUS || Math.max(a.y(), b.y()) < y - Body.RADIUS) continue;
            if (distanceToSegment(x, y, a.x(), a.y(), b.x(), b.y()) >= Body.RADIUS) continue;
            out.add(map.sidedefs().get(l.front()).sector());
            if (l.twoSided()) out.add(map.sidedefs().get(l.back()).sector());
        }
        return out;
    }

    /** Sol sous le joueur : le plus haut des secteurs touchés (tmfloorz de Doom). */
    public int floorUnder(double x, double y) {
        int f = Integer.MIN_VALUE;
        for (int s : touchedSectors(x, y)) f = Math.max(f, floorH[s]);
        return f;
    }

    public int ceilingAbove(double x, double y) {
        int c = Integer.MAX_VALUE;
        for (int s : touchedSectors(x, y)) c = Math.min(c, ceilH[s]);
        return c;
    }

    /** Le joueur tient-il encore entre le sol et le plafond des secteurs qu'il touche ? */
    boolean playerFitsAfterChange(int sector) {
        if (!touched.contains(sector)) return true;
        int f = Integer.MIN_VALUE, c = Integer.MAX_VALUE;
        for (int s : touched) { f = Math.max(f, floorH[s]); c = Math.min(c, ceilH[s]); }
        return c - f >= Body.HEIGHT;
    }

    static double distanceToSegment(double px, double py, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay, len2 = dx * dx + dy * dy;
        double t = len2 == 0 ? 0 : Math.clamp(((px - ax) * dx + (py - ay) * dy) / len2, 0, 1);
        return Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
    }

    /** P_PointOnLineSide : 0 = devant (à droite de v1→v2), 1 = derrière. */
    public int side(int line, double x, double y) {
        Linedef l = map.linedefs().get(line);
        Vertex a = map.v1(l), b = map.v2(l);
        double cross = (b.x() - a.x()) * (y - a.y()) - (b.y() - a.y()) * (x - a.x());
        return cross <= 0 ? 0 : 1;
    }

    // ================================================================== déplacement de plans (T_MovePlane)

    enum Result { OK, CRUSHED, PASTDEST }

    Result moveFloor(int s, int speed, int dest, boolean down) {
        return moveFloor(s, speed, dest, down, false);
    }

    /** T_MovePlane pour un sol : en montant, ce qui ne tient plus bloque (ou est écrasé si crush). */
    Result moveFloor(int s, int speed, int dest, boolean down, boolean crush) {
        int old = floorH[s];
        if (down) {
            floorH[s] = Math.max(dest, old - speed);
            occupancy.fits(s, false);
        } else {
            floorH[s] = Math.min(dest, old + speed);
            if (!occupancy.fits(s, crush)) {
                if (crush) return Result.CRUSHED;
                floorH[s] = old;
                occupancy.fits(s, false);
                return Result.CRUSHED;
            }
        }
        return floorH[s] == dest ? Result.PASTDEST : Result.OK;
    }

    Result moveCeiling(int s, int speed, int dest, boolean down) {
        return moveCeiling(s, speed, dest, down, false);
    }

    Result moveCeiling(int s, int speed, int dest, boolean down, boolean crush) {
        int old = ceilH[s];
        if (down) {
            ceilH[s] = Math.max(dest, old - speed);
            if (!occupancy.fits(s, crush)) {
                if (crush) return Result.CRUSHED;
                ceilH[s] = old;
                occupancy.fits(s, false);
                return Result.CRUSHED;
            }
        } else {
            ceilH[s] = Math.min(dest, old + speed);
            occupancy.fits(s, false);
        }
        return ceilH[s] == dest ? Result.PASTDEST : Result.OK;
    }

    void changeFloorPic(int s, String pic) {
        floorPic[s] = pic;
        listener.sectorChanged(s);
    }

    // ================================================================== activation

    /** Secteurs portant l'étiquette de la ligne. */
    List<Integer> tagged(int line) {
        return taggedBy(map.linedefs().get(line).tag());
    }

    List<Integer> taggedBy(int t) {
        List<Integer> out = new ArrayList<>();
        if (t == 0) return out;
        for (int i = 0; i < tag.length; i++) if (tag[i] == t) out.add(i);
        return out;
    }

    /**
     * Touche "utiliser" (P_UseLines) : on suit un rayon de 64 unités ; la première ligne à action
     * l'emporte, une ligne sans action mais infranchissable fait "oof".
     */
    public void use() {
        double x0 = player.x(), y0 = player.y();
        double x1 = x0 + Math.cos(player.angle()) * 64, y1 = y0 + Math.sin(player.angle()) * 64;
        int best = -1;
        double bestT = Double.MAX_VALUE;
        List<Linedef> lines = map.linedefs();
        List<double[]> hits = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            Linedef l = lines.get(i);
            Vertex a = map.v1(l), b = map.v2(l);
            double t = intersect(x0, y0, x1, y1, a.x(), a.y(), b.x(), b.y());
            if (t >= 0) hits.add(new double[]{t, i});
        }
        hits.sort((p, q) -> Double.compare(p[0], q[0]));
        for (double[] h : hits) {
            int i = (int) h[1];
            if (lineSpecial[i] == 0) {
                Linedef l = lines.get(i);
                if (!l.twoSided() || openRange(i) <= 0) {
                    sfx.play("DSNOWAY", x0, y0);
                    return;
                }
                continue;
            }
            useLine(i, side(i, x0, y0));
            return;
        }
    }

    private int openRange(int line) {
        int f = frontSectorOf(line), b = backSectorOf(line);
        return Math.min(ceilH[f], ceilH[b]) - Math.max(floorH[f], floorH[b]);
    }

    /** Paramètre t (0..1) d'intersection du segment P0P1 avec AB, ou -1. */
    static double intersect(double x0, double y0, double x1, double y1, double ax, double ay, double bx, double by) {
        double rx = x1 - x0, ry = y1 - y0, sx = bx - ax, sy = by - ay;
        double den = rx * sy - ry * sx;
        if (den == 0) return -1;
        double t = ((ax - x0) * sy - (ay - y0) * sx) / den;
        double u = ((ax - x0) * ry - (ay - y0) * rx) / den;
        return t >= 0 && t <= 1 && u >= 0 && u <= 1 ? t : -1;
    }

    /** Le déplacement P0→P1 franchit-il le segment AB ? (départ exactement sur la ligne exclu) */
    public static boolean segmentsCross(double x0, double y0, double x1, double y1,
                                        double ax, double ay, double bx, double by) {
        double t = intersect(x0, y0, x1, y1, ax, ay, bx, by);
        return t > 0;
    }

    /** Lignes à déclenchement au passage (W1/WR), pour le test de franchissement. */
    public boolean isWalkSpecial(int line) {
        return Specials.isWalk(lineSpecial[line]);
    }

    /** Le joueur a franchi une ligne en venant du côté {@code fromSide}. */
    public void crossLine(int line, int fromSide) {
        Specials.cross(this, line, fromSide);
    }

    void useLine(int line, int side) {
        if (side != 0 && lineSpecial[line] != 124) return;   // presque tout s'active de face
        Specials.use(this, line);
    }

    boolean hasKey(Key k) {
        return keys.contains(k);
    }

    // ================================================================== interrupteurs (p_switch.c)

    /** Bascule SW1xxx ↔ SW2xxx sur le côté avant ; retour automatique après 1 s si réutilisable. */
    void changeSwitchTexture(int line, boolean useAgain) {
        int side = map.linedefs().get(line).front();
        String sound = lineSpecial[line] == 11 || lineSpecial[line] == 51 ? "DSSWTCHX" : "DSSWTCHN";
        if (!useAgain) lineSpecial[line] = 0;
        String[][] parts = {sideUpper, sideMiddle, sideLower};
        for (String[] part : parts) {
            String other = switchPartner(part[side]);
            if (other == null) continue;
            String original = part[side];
            part[side] = other;
            listener.sidedefChanged(side);
            Vertex v = map.v1(map.linedefs().get(line));
            sfx.play(sound, v.x(), v.y());
            if (useAgain) add(new Button(part, side, original, v.x(), v.y()));
            return;
        }
    }

    /** button_t : un interrupteur réutilisable revient à sa texture d'origine au bout d'une seconde. */
    final class Button implements Thinker {
        final String[] part;
        final int side;
        final String original;
        final double x, y;
        int count = 35;

        Button(String[] part, int side, String original, double x, double y) {
            this.part = part;
            this.side = side;
            this.original = original;
            this.x = x;
            this.y = y;
        }

        public boolean tick() {
            if (--count > 0) return false;
            part[side] = original;
            listener.sidedefChanged(side);
            sfx.play("DSSWTCHN", x, y);
            return true;
        }
    }

    static String switchPartner(String tex) {
        if (tex == null) return null;
        if (tex.startsWith("SW1")) return "SW2" + tex.substring(3);
        if (tex.startsWith("SW2")) return "SW1" + tex.substring(3);
        return null;
    }

    // ================================================================== téléporteurs, sorties

    void teleport(int line, int fromSide) {
        teleport(line, fromSide, player);
    }

    /** EV_Teleport : vers le repère (objet 14) du secteur étiqueté ; seulement depuis l'avant. */
    boolean teleport(int line, int fromSide, Body who) {
        if (fromSide != 0) return false;
        for (int s : tagged(line)) {
            for (WorldThing t : things) {
                if (t.type != 14 || t.sector != s) continue;
                double ox = who.x(), oy = who.y();
                who.teleport(t.x, t.y, floorH[s], t.angle);
                if (teleportListener != null) teleportListener.teleported(ox, oy, t.x, t.y, t.angle);
                sfx.play("DSTELEPT", t.x, t.y);
                return true;
            }
        }
        return false;
    }

    /** Pour faire apparaître le brouillard de téléportation aux deux bouts. */
    public interface TeleportListener {
        void teleported(double fromX, double fromY, double toX, double toY, double angle);
    }

    private transient TeleportListener teleportListener;

    public void setTeleportListener(TeleportListener l) {
        this.teleportListener = l;
    }

    /** P_CrossSpecialLine pour un monstre : seules quelques lignes lui sont permises. */
    public void monsterCrossLine(int line, int fromSide, Body monster) {
        switch (lineSpecial[line]) {
            case 39 -> { if (teleport(line, fromSide, monster)) lineSpecial[line] = 0; }
            case 97, 125, 126 -> teleport(line, fromSide, monster);
            case 4 -> { Doors.doDoor(this, line, Doors.Type.NORMAL); lineSpecial[line] = 0; }
            case 10 -> { Plats.doPlat(this, line, Plats.Type.DOWN_WAIT_UP_STAY, 0); lineSpecial[line] = 0; }
            case 88 -> Plats.doPlat(this, line, Plats.Type.DOWN_WAIT_UP_STAY, 0);
            default -> { }
        }
    }

    /** Un monstre bloqué par une porte manuelle l'ouvre (P_Move → P_UseSpecialLine). */
    public boolean monsterUseLine(int line) {
        Linedef l = map.linedefs().get(line);
        if (l.has(Linedef.SECRET) || lineSpecial[line] != 1) return false;
        Doors.verticalDoor(this, line);
        return true;
    }

    /** P_ShootSpecialLine : lignes déclenchées par une balle (G1 / GR). */
    public void shootLine(int line) {
        switch (lineSpecial[line]) {
            case 24 -> { if (Floors.doFloor(this, line, Floors.Type.RAISE_FLOOR)) changeSwitchTexture(line, false); }
            case 46 -> { if (Doors.doDoor(this, line, Doors.Type.OPEN)) changeSwitchTexture(line, true); }
            case 47 -> { if (Plats.doPlat(this, line, Plats.Type.RAISE_TO_NEAREST_AND_CHANGE, 0)) changeSwitchTexture(line, false); }
            default -> { }
        }
    }

    /** A_BossDeath : ce qui se passe quand le dernier boss d'un niveau meurt. */
    public void bossLowerFloor666() {
        Floors.doFloorTag(this, 666, Floors.Type.LOWER_TO_LOWEST);
    }

    public void bossOpenDoor666() {
        Doors.doDoorTag(this, 666, Doors.Type.BLAZE_OPEN);
    }

    public void exitNow(boolean secret) {
        exitLevel(secret);
    }

    void exitLevel(boolean secret) {
        exit = secret ? Exit.SECRET : Exit.NORMAL;
    }

    // ================================================================== thinkers

    /** Un "thinker" de Doom : appelé à chaque tic, renvoie vrai quand il a fini. */
    interface Thinker extends java.io.Serializable {
        boolean tick();
    }

    /** Thinker attaché à un secteur (un seul mouvement à la fois par secteur, comme specialdata). */
    abstract static class Mover implements Thinker {
        final int sector;

        Mover(int sector) {
            this.sector = sector;
        }
    }

    boolean busy(int s) {
        return sectorMover[s] != null;
    }

    Mover moverOf(int s) {
        return sectorMover[s];
    }

    // ------------------------------------------------------------------ lumières des secteurs (p_lights.c)

    private void spawnSectorSpecial(int s) {
        switch (special[s]) {
            case 1 -> add(new LightFlash(s));
            case 2, 4 -> add(new StrobeFlash(s, 15, false));
            case 3 -> add(new StrobeFlash(s, 35, false));
            case 8 -> add(new Glow(s));
            case 12 -> add(new StrobeFlash(s, 35, true));
            case 13 -> add(new StrobeFlash(s, 15, true));
            case 17 -> add(new FireFlicker(s));
            case 10 -> add(Doors.closeIn30(this, s));
            case 14 -> add(Doors.raiseIn5Minutes(this, s));
            default -> { }
        }
    }

    final class LightFlash implements Thinker {
        final int s, max, min;
        int count;

        LightFlash(int s) {
            this.s = s;
            max = light[s];
            min = minSurroundingLight(s, max);
            count = (rng.pRandom() & 64) + 1;
        }

        public boolean tick() {
            if (--count > 0) return false;
            if (light[s] == max) { light[s] = min; count = (rng.pRandom() & 7) + 1; }
            else { light[s] = max; count = (rng.pRandom() & 64) + 1; }
            return false;
        }
    }

    final class StrobeFlash implements Thinker {
        final int s, max, min, dark;
        int count;

        StrobeFlash(int s, int darkTime, boolean inSync) {
            this.s = s;
            dark = darkTime;
            max = light[s];
            int m = minSurroundingLight(s, max);
            min = m == max ? 0 : m;
            count = inSync ? 1 : (rng.pRandom() & 7) + 1;
        }

        public boolean tick() {
            if (--count > 0) return false;
            if (light[s] == min) { light[s] = max; count = 5; }
            else { light[s] = min; count = dark; }
            return false;
        }
    }

    final class Glow implements Thinker {
        final int s, max, min;
        int dir = -1;

        Glow(int s) {
            this.s = s;
            max = light[s];
            min = minSurroundingLight(s, max);
        }

        public boolean tick() {
            light[s] += dir * 8;
            if (light[s] <= min) { light[s] = min; dir = 1; }
            if (light[s] >= max) { light[s] = max; dir = -1; }
            return false;
        }
    }

    final class FireFlicker implements Thinker {
        final int s, max, min;
        int count = 4;

        FireFlicker(int s) {
            this.s = s;
            max = light[s];
            min = minSurroundingLight(s, max) + 16;
        }

        public boolean tick() {
            if (--count > 0) return false;
            int amount = (rng.pRandom() & 3) * 16;
            light[s] = Math.max(max - amount, min);
            count = 4;
            return false;
        }
    }

    /** Clignotement lancé par une ligne (spécial 17). */
    void startStrobing(int line) {
        for (int s : tagged(line)) {
            thinkers.removeIf(t -> t instanceof StrobeFlash f && f.s == s);
            add(new StrobeFlash(s, 35, false));
        }
    }

    /** Spéciaux 12, 13, 35, 79-81, 138, 139 : 0 = lumière max des voisins. */
    void lightTurnOn(int line, int bright) {
        for (int s : tagged(line)) {
            int b = bright;
            if (b == 0) for (int l : sectorLines[s]) { int o = otherSector(l, s); if (o >= 0) b = Math.max(b, light[o]); }
            light[s] = b;
        }
    }

    /** Spécial 104 : lumière min des voisins. */
    void lightsOff(int line) {
        for (int s : tagged(line)) light[s] = minSurroundingLight(s, light[s]);
    }

    // ------------------------------------------------------------------ outils pour les tests

    public boolean hasActiveMover(int sector) {
        return busy(sector);
    }

    public int thinkerCount() {
        return thinkers.size() + added.size();
    }

    public boolean playerTouches(Predicate<Integer> sectorTest) {
        return touched.stream().anyMatch(sectorTest);
    }
}

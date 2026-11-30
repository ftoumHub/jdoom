package dev.hellftoum.jdoom.map;

import java.util.List;

/**
 * Carte au format Doom, telle que stockée dans le WAD. Unités Doom, y vers le nord.
 * <p>
 * Le côté "front" d'une ligne est à droite quand on va de v1 vers v2.
 */
public record DoomMap(String name,
                      List<Vertex> vertices,
                      List<Linedef> linedefs,
                      List<Sidedef> sidedefs,
                      List<Sector> sectors,
                      List<Thing> things,
                      List<Seg> segs,
                      List<Subsector> subsectors,
                      List<Node> nodes,
                      byte[] reject) {

    public static final int NO_SIDE = -1;
    /** Bit indiquant qu'un enfant de nœud BSP est un sous-secteur. */
    public static final int SUBSECTOR_FLAG = 0x8000;

    public record Vertex(int x, int y) { }

    public record Linedef(int v1, int v2, int flags, int special, int tag, int front, int back) {
        public static final int BLOCKING = 1;
        public static final int BLOCK_MONSTERS = 2;
        public static final int TWO_SIDED = 4;
        public static final int SECRET = 32;
        public static final int DONT_DRAW = 128;

        public boolean twoSided() { return back != NO_SIDE; }
        public boolean has(int flag) { return (flags & flag) != 0; }
    }

    public record Sidedef(int xOffset, int yOffset, String upper, String lower, String middle, int sector) { }

    public record Sector(int floor, int ceiling, String floorFlat, String ceilingFlat, int light, int special, int tag) { }

    /** angle en degrés (0 = est, sens trigonométrique). */
    public record Thing(int x, int y, int angle, int type, int flags) implements java.io.Serializable {
        public static final int SKILL_EASY = 1, SKILL_MEDIUM = 2, SKILL_HARD = 4, DEAF = 8, MULTIPLAYER = 16;

        public boolean inSinglePlayer(int skillFlag) {
            return (flags & skillFlag) != 0 && (flags & MULTIPLAYER) == 0;
        }
    }

    /** Morceau de linedef produit par le constructeur de BSP. side 0 = front, 1 = back. */
    public record Seg(int v1, int v2, int angle, int linedef, int side, int offset) { }

    public record Subsector(int segCount, int firstSeg) { }

    /** Partition (x, y, dx, dy) ; enfants droit/gauche, avec le bit {@link #SUBSECTOR_FLAG}. */
    public record Node(int x, int y, int dx, int dy, int[] rightBox, int[] leftBox, int right, int left) {

        /** R_PointOnSide : 0 = devant (à droite de la partition), 1 = derrière. */
        public int side(double px, double py) {
            double ddx = px - x, ddy = py - y;
            double leftCross = dy * ddx;
            double rightCross = ddy * dx;
            return rightCross < leftCross ? 0 : 1;
        }
    }

    // ================================================================== requêtes

    public Sector frontSector(Linedef l) {
        return sectors.get(sidedefs.get(l.front()).sector());
    }

    public Sector backSector(Linedef l) {
        return l.twoSided() ? sectors.get(sidedefs.get(l.back()).sector()) : null;
    }

    public Vertex v1(Linedef l) { return vertices.get(l.v1()); }
    public Vertex v2(Linedef l) { return vertices.get(l.v2()); }

    /** Descente de l'arbre BSP jusqu'au sous-secteur qui contient le point (R_PointInSubsector). */
    public int subsectorAt(double x, double y) {
        if (nodes.isEmpty()) return 0;
        int n = nodes.size() - 1;
        while ((n & SUBSECTOR_FLAG) == 0) {
            Node node = nodes.get(n);
            n = node.side(x, y) == 0 ? node.right() : node.left();
        }
        return n & ~SUBSECTOR_FLAG;
    }

    public int sectorIndexOfSubsector(int ss) {
        Seg seg = segs.get(subsectors.get(ss).firstSeg());
        Linedef l = linedefs.get(seg.linedef());
        return sidedefs.get(seg.side() == 0 ? l.front() : l.back()).sector();
    }

    public int sectorIndexAt(double x, double y) {
        return sectorIndexOfSubsector(subsectorAt(x, y));
    }

    public Sector sectorAt(double x, double y) {
        return sectors.get(sectorIndexAt(x, y));
    }

    /** Table REJECT : vrai si aucun point du secteur a ne peut voir le secteur b (null si absente). */
    public boolean rejected(int a, int b) {
        if (reject == null) return false;
        int bit = a * sectors.size() + b;
        int idx = bit >> 3;
        return idx < reject.length && (reject[idx] & (1 << (bit & 7))) != 0;
    }

    public Thing playerStart() {
        return things.stream().filter(t -> t.type() == 1).findFirst()
            .orElseThrow(() -> new IllegalStateException("Pas de départ joueur dans " + name));
    }

    /** {minX, minY, maxX, maxY} */
    public int[] bounds() {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
        for (Vertex v : vertices) {
            minX = Math.min(minX, v.x()); maxX = Math.max(maxX, v.x());
            minY = Math.min(minY, v.y()); maxY = Math.max(maxY, v.y());
        }
        return new int[]{minX, minY, maxX, maxY};
    }
}

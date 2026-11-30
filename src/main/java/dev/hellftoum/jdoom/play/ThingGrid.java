package dev.hellftoum.jdoom.play;

import dev.hellftoum.jdoom.map.DoomMap;

import java.util.function.Predicate;

/**
 * Les objets rangés dans des cases de 128 unités, comme les listes {@code blocklinks} du
 * BLOCKMAP de Doom (P_SetThingPosition / P_UnsetThingPosition de p_maputl.c) : chaque objet
 * est chaîné dans la case qui contient son centre ; collisions, tirs, ramassages et explosions
 * ne parcourent que les cases voisines au lieu de tous les objets du niveau.
 * <p>
 * Comme dans Doom, les objets {@link MobjType#NOBLOCKMAP} (projectiles, effets) n'y sont pas.
 * Différence assumée : Doom élargit la recherche de MAXRADIUS (32) seulement, si bien que le
 * spider mastermind (rayon 128) se laisse traverser ; ici la marge est le plus grand rayon
 * présent dans la grille.
 */
final class ThingGrid implements java.io.Serializable {

    static final int CELL = 128;

    private final int x0, y0, cols, rows;
    private final Mobj[] heads;
    private final int[] stamp;
    private int pass;
    private double maxRadius = 32;

    ThingGrid(DoomMap map) {
        int[] b = map.bounds();
        x0 = b[0] - 8;
        y0 = b[1] - 8;
        cols = (b[2] - x0) / CELL + 2;
        rows = (b[3] - y0) / CELL + 2;
        heads = new Mobj[cols * rows];
        stamp = new int[cols * rows];
    }

    private int col(double x) {
        return Math.clamp((int) Math.floor((x - x0) / CELL), 0, cols - 1);
    }

    private int row(double y) {
        return Math.clamp((int) Math.floor((y - y0) / CELL), 0, rows - 1);
    }

    // ================================================================== chaînage

    /** P_SetThingPosition (partie blockmap) : à appeler après tout changement de x, y. */
    void link(Mobj m) {
        if (m.has(MobjType.NOBLOCKMAP) || m.removed) {
            unlink(m);
            return;
        }
        int cell = row(m.y) * cols + col(m.x);
        if (cell == m.blockCell) return;
        unlink(m);
        m.blockCell = cell;
        m.bnext = heads[cell];
        m.bprev = null;
        if (heads[cell] != null) heads[cell].bprev = m;
        heads[cell] = m;
        if (m.radius > maxRadius) maxRadius = m.radius;
    }

    /** P_UnsetThingPosition (partie blockmap). */
    void unlink(Mobj m) {
        if (m.blockCell < 0) return;
        if (m.bnext != null) m.bnext.bprev = m.bprev;
        if (m.bprev != null) m.bprev.bnext = m.bnext;
        else heads[m.blockCell] = m.bnext;
        m.bnext = m.bprev = null;
        m.blockCell = -1;
    }

    // ================================================================== parcours

    /**
     * Objets dont la boîte peut recouvrir celle donnée (P_BlockThingsIterator sur les cases
     * concernées) ; {@code visit} renvoie faux pour arrêter. Le suivant est lu avant la visite,
     * si bien qu'une visite peut retirer l'objet visité.
     */
    boolean box(double minX, double minY, double maxX, double maxY, Predicate<Mobj> visit) {
        int c0 = col(minX - maxRadius), c1 = col(maxX + maxRadius);
        int r0 = row(minY - maxRadius), r1 = row(maxY + maxRadius);
        for (int r = r0; r <= r1; r++) {
            for (int c = c0; c <= c1; c++) {
                if (!visitCell(r * cols + c, visit)) return false;
            }
        }
        return true;
    }

    /** Objets des cases traversées par le segment, élargies du plus grand rayon (pour les tirs). */
    boolean segment(double ax, double ay, double bx, double by, Predicate<Mobj> visit) {
        pass++;
        int margin = (int) Math.ceil(maxRadius / CELL);
        int cx = col(ax), cy = row(ay), ex = col(bx), ey = row(by);
        double dx = bx - ax, dy = by - ay;
        int stepX = dx > 0 ? 1 : -1, stepY = dy > 0 ? 1 : -1;
        double tDeltaX = dx == 0 ? Double.MAX_VALUE : CELL / Math.abs(dx);
        double tDeltaY = dy == 0 ? Double.MAX_VALUE : CELL / Math.abs(dy);
        double nextX = x0 + (cx + (dx > 0 ? 1 : 0)) * (double) CELL, nextY = y0 + (cy + (dy > 0 ? 1 : 0)) * (double) CELL;
        double tMaxX = dx == 0 ? Double.MAX_VALUE : (nextX - ax) / dx;
        double tMaxY = dy == 0 ? Double.MAX_VALUE : (nextY - ay) / dy;
        for (int guard = 0; guard < cols + rows + 4; guard++) {
            for (int oy = -margin; oy <= margin; oy++) {
                for (int ox = -margin; ox <= margin; ox++) {
                    int c = cx + ox, r = cy + oy;
                    if (c < 0 || r < 0 || c >= cols || r >= rows) continue;
                    int cell = r * cols + c;
                    if (stamp[cell] == pass) continue;
                    stamp[cell] = pass;
                    if (!visitCell(cell, visit)) return false;
                }
            }
            if (cx == ex && cy == ey) break;
            if (tMaxX < tMaxY) { tMaxX += tDeltaX; cx += stepX; } else { tMaxY += tDeltaY; cy += stepY; }
            if (cx < 0 || cy < 0 || cx >= cols || cy >= rows) break;
        }
        return true;
    }

    private boolean visitCell(int cell, Predicate<Mobj> visit) {
        Mobj m = heads[cell];
        while (m != null) {
            Mobj next = m.bnext;
            if (!m.removed && !visit.test(m)) return false;
            m = next;
        }
        return true;
    }
}

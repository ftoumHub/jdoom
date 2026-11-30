package dev.hellftoum.jdoom.play;

import dev.hellftoum.jdoom.map.DoomMap;
import dev.hellftoum.jdoom.map.DoomMap.Linedef;
import dev.hellftoum.jdoom.map.DoomMap.Vertex;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Grille de cases de 128 unités listant les lignes qui les traversent : l'équivalent du BLOCKMAP
 * de Doom, pour ne tester que les lignes proches lors des collisions, tirs et lignes de vue.
 */
final class LineGrid {

    static final int CELL = 128;

    private final int x0, y0, cols, rows;
    private final int[][] cells;
    private final int[] stamp;
    private int pass;

    LineGrid(DoomMap map) {
        int[] b = map.bounds();
        x0 = b[0] - 8;
        y0 = b[1] - 8;
        cols = (b[2] - x0) / CELL + 2;
        rows = (b[3] - y0) / CELL + 2;
        List<List<Integer>> tmp = new ArrayList<>(cols * rows);
        for (int i = 0; i < cols * rows; i++) tmp.add(new ArrayList<>());
        List<Linedef> lines = map.linedefs();
        for (int i = 0; i < lines.size(); i++) {
            Linedef l = lines.get(i);
            Vertex a = map.v1(l), c = map.v2(l);
            // cases traversées par le segment (échantillonnage fin, plus une case de marge en bord)
            double len = Math.hypot(c.x() - a.x(), c.y() - a.y());
            int steps = (int) Math.ceil(len / (CELL / 4.0)) + 1;
            for (int k = 0; k <= steps; k++) {
                double t = (double) k / steps;
                int cx = col(a.x() + (c.x() - a.x()) * t), cy = row(a.y() + (c.y() - a.y()) * t);
                List<Integer> cell = tmp.get(cy * cols + cx);
                if (cell.isEmpty() || cell.getLast() != i) cell.add(i);
            }
        }
        cells = new int[cols * rows][];
        for (int i = 0; i < cells.length; i++) cells[i] = tmp.get(i).stream().mapToInt(Integer::intValue).distinct().toArray();
        stamp = new int[lines.size()];
    }

    private int col(double x) {
        return Math.clamp((int) Math.floor((x - x0) / CELL), 0, cols - 1);
    }

    private int row(double y) {
        return Math.clamp((int) Math.floor((y - y0) / CELL), 0, rows - 1);
    }

    /** Lignes des cases qui recouvrent la boîte ; {@code visit} renvoie faux pour arrêter. */
    boolean box(double minX, double minY, double maxX, double maxY, IntPredicate visit) {
        pass++;
        int c0 = col(minX), c1 = col(maxX), r0 = row(minY), r1 = row(maxY);
        for (int r = r0; r <= r1; r++) {
            for (int c = c0; c <= c1; c++) {
                for (int line : cells[r * cols + c]) {
                    if (stamp[line] == pass) continue;
                    stamp[line] = pass;
                    if (!visit.test(line)) return false;
                }
            }
        }
        return true;
    }

    /** Lignes des cases traversées par le segment (parcours case par case). */
    boolean segment(double ax, double ay, double bx, double by, IntPredicate visit) {
        pass++;
        int cx = col(ax), cy = row(ay), ex = col(bx), ey = row(by);
        double dx = bx - ax, dy = by - ay;
        int stepX = dx > 0 ? 1 : -1, stepY = dy > 0 ? 1 : -1;
        double tDeltaX = dx == 0 ? Double.MAX_VALUE : CELL / Math.abs(dx);
        double tDeltaY = dy == 0 ? Double.MAX_VALUE : CELL / Math.abs(dy);
        double nextX = x0 + (cx + (dx > 0 ? 1 : 0)) * (double) CELL, nextY = y0 + (cy + (dy > 0 ? 1 : 0)) * (double) CELL;
        double tMaxX = dx == 0 ? Double.MAX_VALUE : (nextX - ax) / dx;
        double tMaxY = dy == 0 ? Double.MAX_VALUE : (nextY - ay) / dy;
        for (int guard = 0; guard < cols + rows + 4; guard++) {
            // la case et ses 8 voisines : une ligne qui longe une frontière de case n'échappe pas au test
            for (int oy = -1; oy <= 1; oy++) {
                for (int ox = -1; ox <= 1; ox++) {
                    int c = cx + ox, r = cy + oy;
                    if (c < 0 || r < 0 || c >= cols || r >= rows) continue;
                    for (int line : cells[r * cols + c]) {
                        if (stamp[line] == pass) continue;
                        stamp[line] = pass;
                        if (!visit.test(line)) return false;
                    }
                }
            }
            if (cx == ex && cy == ey) break;
            if (tMaxX < tMaxY) { tMaxX += tDeltaX; cx += stepX; } else { tMaxY += tDeltaY; cy += stepY; }
            if (cx < 0 || cy < 0 || cx >= cols || cy >= rows) break;
        }
        return true;
    }
}

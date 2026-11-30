package dev.hellftoum.jdoom;

/**
 * Grille 2D du niveau. 0 = vide, n > 0 = mur utilisant la texture (n - 1) du niveau.
 * Hors limites = mur, pour qu'aucun rayon ne s'échappe. 1 case = 64 unités Doom.
 */
public final class GameMap {

    /** Résultat d'un lancer de rayon : distance (en longueurs de vecteur rayon), face touchée (0 = x, 1 = y), case. */
    public record Hit(double dist, int side, int cellX, int cellY, int cell) { }

    private final int width;
    private final int height;
    private final int[] cells;

    public GameMap(int width, int height, int[] cells) {
        if (cells.length != width * height) {
            throw new IllegalArgumentException("cells.length != width * height");
        }
        this.width = width;
        this.height = height;
        this.cells = cells.clone();
    }

    public int width() { return width; }
    public int height() { return height; }

    public int get(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) return 1;
        return cells[y * width + x];
    }

    public boolean isWall(int x, int y) {
        return get(x, y) != 0;
    }

    public boolean isWall(double x, double y) {
        return isWall((int) Math.floor(x), (int) Math.floor(y));
    }

    /** Vrai si un carré de demi-côté r centré en (x, y) touche un mur. */
    public boolean collides(double x, double y, double r) {
        return isWall(x - r, y - r) || isWall(x + r, y - r)
            || isWall(x - r, y + r) || isWall(x + r, y + r);
    }

    public boolean lineOfSight(double x0, double y0, double x1, double y1) {
        double dx = x1 - x0, dy = y1 - y0;
        double dist = Math.hypot(dx, dy);
        if (dist < 1e-9) return true;
        Hit h = cast(x0, y0, dx / dist, dy / dist);
        return h.dist() >= dist;
    }

    /**
     * DDA. Avec un vecteur rayon unitaire, la distance renvoyée est euclidienne ;
     * avec dir + plane*cameraX (rendu), c'est la distance perpendiculaire au plan caméra.
     */
    public Hit cast(double ox, double oy, double rdx, double rdy) {
        int mx = (int) Math.floor(ox), my = (int) Math.floor(oy);
        double ddx = rdx == 0 ? 1e30 : Math.abs(1 / rdx);
        double ddy = rdy == 0 ? 1e30 : Math.abs(1 / rdy);
        int stepX, stepY;
        double sdx, sdy;
        if (rdx < 0) { stepX = -1; sdx = (ox - mx) * ddx; } else { stepX = 1; sdx = (mx + 1.0 - ox) * ddx; }
        if (rdy < 0) { stepY = -1; sdy = (oy - my) * ddy; } else { stepY = 1; sdy = (my + 1.0 - oy) * ddy; }
        int side = 0;
        for (int guard = 0; guard < 512; guard++) {
            if (sdx < sdy) { sdx += ddx; mx += stepX; side = 0; }
            else           { sdy += ddy; my += stepY; side = 1; }
            if (isWall(mx, my)) break;
        }
        double dist = side == 0 ? sdx - ddx : sdy - ddy;
        return new Hit(Math.max(dist, 1e-4), side, mx, my, get(mx, my));
    }
}

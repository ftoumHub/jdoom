package dev.hellftoum.jdoom;

import dev.hellftoum.jdoom.map.DoomMap;
import dev.hellftoum.jdoom.map.DoomMap.Linedef;
import dev.hellftoum.jdoom.map.DoomMap.Sector;
import dev.hellftoum.jdoom.map.DoomMap.Thing;
import dev.hellftoum.jdoom.map.DoomMap.Vertex;
import dev.hellftoum.jdoom.map.ThingTypes;
import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.Picture;
import dev.hellftoum.jdoom.play.Mobj;
import dev.hellftoum.jdoom.play.MobjType;
import dev.hellftoum.jdoom.world.World;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Locale;

/**
 * Automap façon Doom (am_map.c) en 640×400 : murs pleins en rouge, changements de hauteur de sol
 * en brun, de plafond en jaune, passages plats en gris, portes à clé dans la couleur de la clé.
 * Le secteur où se trouve le joueur (trouvé via le BSP) est surligné en blanc.
 */
public final class AutomapView {

    public static final int W = 640;
    public static final int H = 400;
    /** Pixels 1,2× plus hauts que larges une fois affichés en 4:3. */
    private static final double ASPECT = 1.2;

    public final BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
    private final int[] fb = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    private final Assets assets;
    private final int[] pal;

    private final int wallColor, floorStepColor, ceilStepColor, flatColor, gridColor, highlight, background;
    private final int monsterColor, itemColor, weaponColor, decorColor, blueKey, yellowKey, redKey;

    private double camX, camY, scale;

    public AutomapView(Assets assets) {
        this.assets = assets;
        this.pal = assets.shade[0][0];
        wallColor = pal[176];
        floorStepColor = pal[64];
        ceilStepColor = pal[231];
        flatColor = pal[106];
        gridColor = pal[107];
        highlight = pal[209];
        background = pal[0];
        monsterColor = nearest(120, 255, 120);
        itemColor = nearest(110, 170, 255);
        weaponColor = nearest(255, 160, 40);
        decorColor = nearest(110, 110, 110);
        blueKey = nearest(60, 90, 255);
        yellowKey = nearest(255, 240, 60);
        redKey = nearest(255, 40, 40);
    }

    private int nearest(int r, int g, int b) {
        int best = 0;
        long bestD = Long.MAX_VALUE;
        for (int c : pal) {
            long d = sq(((c >> 16) & 255) - r) + sq(((c >> 8) & 255) - g) + sq((c & 255) - b);
            if (d < bestD) { bestD = d; best = c; }
        }
        return best;
    }

    private static long sq(long v) { return v * v; }

    // ================================================================== rendu

    public void render(MapExplorer ex) {
        DoomMap m = ex.map;
        java.util.Arrays.fill(fb, background);
        if (ex.overview) {
            int[] b = m.bounds();
            camX = (b[0] + b[2]) / 2.0;
            scale = Math.min((W - 40.0) / (b[2] - b[0]), (H - 60.0) * ASPECT / (b[3] - b[1]));
            // centré dans la bande libre entre l'en-tête (30 px) et l'aide (16 px)
            camY = (b[1] + b[3]) / 2.0 + (30 - 16) / 2.0 * ASPECT / scale;
        } else {
            camX = ex.x;
            camY = ex.y;
            scale = ex.zoom;
        }
        if (ex.showGrid) drawGrid();

        for (Linedef l : m.linedefs()) {
            if (l.has(Linedef.DONT_DRAW)) continue;
            Vertex a = m.v1(l), b = m.v2(l);
            line(sx(a.x()), sy(a.y()), sx(b.x()), sy(b.y()), colorOf(ex.world, l));
        }
        // contour du secteur courant : valide visuellement la descente du BSP
        for (Linedef l : m.linedefs()) {
            int front = m.sidedefs().get(l.front()).sector();
            int back = l.twoSided() ? m.sidedefs().get(l.back()).sector() : -1;
            if (front != ex.sectorIndex && back != ex.sectorIndex) continue;
            Vertex a = m.v1(l), b = m.v2(l);
            line(sx(a.x()), sy(a.y()), sx(b.x()), sy(b.y()), highlight);
        }
        if (ex.showThings) {
            for (Mobj th : ex.level.mobjs) {
                if (th.removed || th.isPlayer || th.type.doomedNum < 0) continue;
                if (th.health <= 0 && th.type.has(MobjType.COUNTKILL)) continue;     // cadavres : rien
                ThingTypes.Info info = ThingTypes.info(th.type.doomedNum);
                triangle(th.x, th.y, th.angle, Math.max(info.radius(), 12), thingColor(th.type.doomedNum, info));
            }
        }
        arrow(ex.x, ex.y, ex.angle, highlight);
        drawInfo(ex);
    }

    private int colorOf(World w, Linedef l) {
        String key = switch (l.special()) {
            case 26, 32, 99, 133 -> "BLUE";
            case 27, 34, 136, 137 -> "YELLOW";
            case 28, 33, 134, 135 -> "RED";
            default -> null;
        };
        if (key != null) return keyColor(key);
        if (!l.twoSided() || l.has(Linedef.SECRET)) return wallColor;
        int f = w.map.sidedefs().get(l.front()).sector(), b = w.map.sidedefs().get(l.back()).sector();
        if (w.floorH[f] != w.floorH[b]) return floorStepColor;
        if (w.ceilH[f] != w.ceilH[b]) return ceilStepColor;
        return flatColor;
    }

    private int keyColor(String key) {
        return switch (key) {
            case "BLUE" -> blueKey;
            case "YELLOW" -> yellowKey;
            default -> redKey;
        };
    }

    private int thingColor(int type, ThingTypes.Info info) {
        String key = ThingTypes.keyColor(type);
        if (key != null) return keyColor(key);
        return switch (info.category()) {
            case MONSTER -> monsterColor;
            case WEAPON -> weaponColor;
            case DECOR -> decorColor;
            default -> itemColor;
        };
    }

    private void drawGrid() {
        double left = camX - W / 2.0 / scale, right = camX + W / 2.0 / scale;
        double bottom = camY - H / 2.0 * ASPECT / scale, top = camY + H / 2.0 * ASPECT / scale;
        for (double gx = Math.floor(left / 128) * 128; gx <= right; gx += 128) {
            line(sx(gx), 0, sx(gx), H - 1, gridColor);
        }
        for (double gy = Math.floor(bottom / 128) * 128; gy <= top; gy += 128) {
            line(0, sy(gy), W - 1, sy(gy), gridColor);
        }
    }

    private int sx(double wx) {
        return (int) Math.round(W / 2.0 + (wx - camX) * scale);
    }

    private int sy(double wy) {
        return (int) Math.round(H / 2.0 - (wy - camY) * scale / ASPECT);
    }

    /** thintriangle_guy de am_map.c. */
    private void triangle(double x, double y, double a, double r, int color) {
        double[][] pts = {{-0.5, -0.7}, {1, 0}, {-0.5, 0.7}};
        int[] px = new int[3], py = new int[3];
        double c = Math.cos(a), s = Math.sin(a);
        for (int i = 0; i < 3; i++) {
            double lx = pts[i][0] * r, ly = pts[i][1] * r;
            px[i] = sx(x + lx * c - ly * s);
            py[i] = sy(y + lx * s + ly * c);
        }
        for (int i = 0; i < 3; i++) line(px[i], py[i], px[(i + 1) % 3], py[(i + 1) % 3], color);
    }

    /** player_arrow de am_map.c. */
    private void arrow(double x, double y, double a, int color) {
        double r = Math.max(16, 9 / scale);
        double[][] segs = {
            {-0.875, 0, 1, 0}, {1, 0, 0.5, 0.25}, {1, 0, 0.5, -0.25},
            {-0.875, 0, -1.125, 0.25}, {-0.875, 0, -1.125, -0.25},
            {-0.625, 0, -0.875, 0.25}, {-0.625, 0, -0.875, -0.25}};
        double c = Math.cos(a), s = Math.sin(a);
        for (double[] sg : segs) {
            double x0 = sg[0] * r, y0 = sg[1] * r, x1 = sg[2] * r, y1 = sg[3] * r;
            line(sx(x + x0 * c - y0 * s), sy(y + x0 * s + y0 * c), sx(x + x1 * c - y1 * s), sy(y + x1 * s + y1 * c), color);
        }
    }

    private void drawInfo(MapExplorer ex) {
        World w = ex.world;
        int s = ex.sectorIndex;
        text(ex.map.name(), 6, 6, 2);
        text(String.format(Locale.ROOT, "SECTEUR %d   SOL %d   PLAFOND %d   LUMIERE %d   %s / %s",
            s, w.floorH[s], w.ceilH[s], w.light[s], w.floorPic[s], w.ceilPic[s]), 60, 6, 1);
        text(String.format(Locale.ROOT, "SOUS-SECTEUR %d   X %d   Y %d   SECRETS %d/%d   CLES %s",
            ex.subsectorIndex, (int) ex.x, (int) ex.y, w.secretsFound, w.secretsTotal, w.keys), 60, 16, 1);
        if (w.messageTime > 0) text(w.message, 6, 30, 1);
        text("ZQSD BOUGER   CTRL TIRER   ESPACE UTILISER   1-7 ARMES   MOLETTE ZOOM   F ENSEMBLE   TAB 3D",
            6, H - 12, 1);
    }

    // ================================================================== primitives

    private void line(int ax, int ay, int bx, int by, int rgb) {
        // découpage Liang-Barsky sur l'écran
        double t0 = 0, t1 = 1, ddx = bx - ax, ddy = by - ay;
        double[] p = {-ddx, ddx, -ddy, ddy};
        double[] q = {ax, W - 1 - ax, ay, H - 1 - ay};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0) {
                if (q[i] < 0) return;
            } else {
                double t = q[i] / p[i];
                if (p[i] < 0) { if (t > t1) return; t0 = Math.max(t0, t); }
                else          { if (t < t0) return; t1 = Math.min(t1, t); }
            }
        }
        int x0 = (int) Math.round(ax + t0 * ddx), y0 = (int) Math.round(ay + t0 * ddy);
        int x1 = (int) Math.round(ax + t1 * ddx), y1 = (int) Math.round(ay + t1 * ddy);
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0);
        int stepX = x0 < x1 ? 1 : -1, stepY = y0 < y1 ? 1 : -1, err = dx + dy;
        while (true) {
            if (x0 >= 0 && x0 < W && y0 >= 0 && y0 < H) fb[y0 * W + x0] = rgb;
            if (x0 == x1 && y0 == y1) return;
            int e2 = 2 * err;
            if (e2 >= dy) { err += dy; x0 += stepX; }
            if (e2 <= dx) { err += dx; y0 += stepY; }
        }
    }

    /** Police STCFN, agrandie d'un facteur entier. */
    private void text(String s, int x, int y, int k) {
        for (char ch : s.toCharArray()) {
            String name = String.format("STCFN%03d", (int) Character.toUpperCase(ch));
            if (ch == ' ' || !assets.hasPicture(name)) {
                x += 4 * k;
                continue;
            }
            Picture p = assets.picture(name);
            for (int i = 0; i < p.width() * k; i++) {
                for (int j = 0; j < p.height() * k; j++) {
                    int c = p.at(i / k, j / k);
                    int px = x + i, py = y + j;
                    if (c >= 0 && px >= 0 && px < W && py >= 0 && py < H) fb[py * W + px] = pal[c];
                }
            }
            x += p.width() * k;
        }
    }
}

package dev.hellftoum.jdoom.render;

import dev.hellftoum.jdoom.map.DoomMap;
import dev.hellftoum.jdoom.play.Mobj;
import dev.hellftoum.jdoom.play.MobjType;
import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.Picture;
import dev.hellftoum.jdoom.wad.Sprites;
import dev.hellftoum.jdoom.wad.WallTexture;
import dev.hellftoum.jdoom.world.World;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Rendu 3D d'une carte Doom par parcours de l'arbre BSP, de l'avant vers l'arrière.
 * <p>
 * Principe (r_bsp.c / r_segs.c) : chaque colonne d'écran garde une fenêtre encore libre
 * [ceilClip, floorClip[. Un seg dessine dans cette fenêtre le plafond et le sol de son secteur,
 * puis soit un mur plein (la colonne se ferme), soit les parties haute et basse d'une ouverture
 * (la fenêtre se rétrécit). Les murs vus de dos sont ignorés ; un sous-arbre dont la boîte
 * englobante ne couvre aucune colonne libre n'est pas visité.
 * <p>
 * Différences assumées avec Doom : sols et plafonds sont tracés colonne par colonne au lieu de
 * visplanes, et les sprites sont découpés par une pile de fenêtres par colonne au lieu des
 * silhouettes de drawsegs. Le résultat est le même, le code plus court.
 * <p>
 * Repère : unités Doom, y vers le nord, angles dans le sens trigonométrique.
 * <p>
 * Résolution : 320×200 comme Doom, ou 640×400 ({@code k = 2}, comme les portages « hires »).
 * Seule la géométrie gagne en finesse : textures, sprites et palettes sont les mêmes, et
 * l'éclairage selon la distance est calculé à l'échelle 320 pour garder la pénombre d'origine.
 * L'interface (arme, barre d'état, textes) se dessine en coordonnées 320×200, agrandie ×k.
 */
public final class BspRenderer {

    /** Dimensions de l'écran de Doom, celles des coordonnées de l'interface. */
    public static final int W = 320;
    public static final int H = 200;
    /** Facteur de résolution (1 : 320×200, 2 : 640×400) et taille réelle de l'image. */
    public final int k, w, h;
    /** Hauteur de la vue 3D en pixels réels : 200·k en plein écran, 168·k au-dessus de la barre d'état. */
    private int viewH;
    private int horizon;
    private final double proj;                       // FOV 90°
    private static final double NEAR = 1;
    private static final int MAX_WINDOWS = 96;

    /** Point de vue : position, hauteur de l'œil, angle. */
    public record Camera(double x, double y, double z, double angle) { }

    public final BufferedImage image;
    final int[] fb;
    private final Assets assets;
    private WallTexture sky;

    // fenêtre libre par colonne
    private final int[] ceilClip;
    private final int[] floorClip;
    private final boolean[] closed;
    private int closedCount;

    // pile de fenêtres (profondeur, haut, bas) par colonne, pour découper les sprites
    private final float[][] winDepth;
    private final short[][] winTop;
    private final short[][] winBot;
    private final int[] winCount;

    // direction du rayon et colonne de ciel par colonne d'écran
    private final double[] rayX;
    private final double[] rayY;
    private final int[] skyCol;

    private RenderMap rm;
    private Camera cam;
    private double cos, sin;
    private int extraLight;
    /** Statistiques de la dernière image. */
    public int segsDrawn, subsectorsVisited;

    /** Colonnes fermées par un mur à la dernière image ; {@link #w} si l'écran est entièrement couvert. */
    public int closedColumns() {
        return closedCount;
    }

    public BspRenderer(Assets assets) {
        this(assets, 1);
    }

    /** {@code k} : 1 pour 320×200, 2 pour 640×400. */
    public BspRenderer(Assets assets, int k) {
        this.assets = assets;
        this.k = k;
        w = W * k;
        h = H * k;
        proj = w / 2.0;
        viewH = h;
        horizon = h / 2;
        image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        fb = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        ceilClip = new int[w];
        floorClip = new int[w];
        closed = new boolean[w];
        winDepth = new float[w][MAX_WINDOWS];
        winTop = new short[w][MAX_WINDOWS];
        winBot = new short[w][MAX_WINDOWS];
        winCount = new int[w];
        rayX = new double[w];
        rayY = new double[w];
        skyCol = new int[w];
    }

    public void render(RenderMap map, Camera camera, double time, int extraLight) {
        this.rm = map;
        this.cam = camera;
        this.extraLight = extraLight;
        this.sky = map.sky;
        map.animate(time);
        map.interpolate(frac);
        masked.clear();
        cos = Math.cos(camera.angle());
        sin = Math.sin(camera.angle());
        for (int x = 0; x < w; x++) {
            double lateral = (x + 0.5 - w / 2.0) / proj;
            rayX[x] = cos + sin * lateral;
            rayY[x] = sin - cos * lateral;
            double a = camera.angle() + Math.atan(-lateral);
            skyCol[x] = (int) Math.floor(a * 1024 / (2 * Math.PI));
            ceilClip[x] = 0;
            floorClip[x] = viewH;
            closed[x] = false;
            winCount[x] = 0;
        }
        closedCount = 0;
        segsDrawn = subsectorsVisited = 0;

        if (rm.nodes.length == 0) subsector(0);
        else node(rm.nodes.length - 1);

        // colonnes jamais fermées (trou dans la carte) : noir
        for (int x = 0; x < w; x++) {
            if (!closed[x]) for (int y = ceilClip[x]; y < floorClip[x]; y++) fb[y * w + x] = 0;
        }
        renderSprites(time);
    }

    // ================================================================== réglages d'image

    private int pal;
    private int fixedMap = -1;
    private boolean smoothSprites;
    private List<Mobj> actors;
    private int fuzzPhase;
    private double frac = 1;

    /**
     * Fraction du dernier tic à dessiner, de 0 (son début) à 1 (sa fin, l'état du monde tel quel) :
     * objets, sols et plafonds sont interpolés entre les deux (voir {@link Mobj#renderX}).
     */
    public void setTicFraction(double frac) {
        this.frac = Math.clamp(frac, 0, 1);
    }

    /** Hauteur de la vue, en lignes de l'écran 320×200. */
    public void setViewHeight(int virtualH) {
        viewH = virtualH * k;
        horizon = viewH / 2;
    }

    public int viewHeight() {
        return viewH / k;
    }

    /** Palette de PLAYPAL : 0 normale, 1-8 rouges (dégâts), 9-12 jaunes (bonus), 13 verte (combinaison). */
    public void setPalette(int palette) {
        pal = Math.clamp(palette, 0, assets.paletteCount - 1);
    }

    /** Colormap imposée à toute l'image (-1 : aucune) — invulnérabilité, lunettes. */
    public void setFixedColormap(int map) {
        fixedMap = map;
    }

    /**
     * Sprites des objets et arme affinés (Scale2x deux fois, voir {@link Assets#smooth}) : contours
     * adoucis quand ils sont agrandis. La taille et la position restent celles de l'image d'origine.
     * L'arme n'en profite qu'en 640×400 : en 320×200, elle est dessinée pixel pour pixel.
     */
    public void setSmoothSprites(boolean on) {
        smoothSprites = on;
    }

    /** Objets à dessiner ; null = les objets posés dans la carte (vue figée). */
    public void setActors(List<Mobj> actors) {
        this.actors = actors;
    }

    private int[] sh(int light) {
        return assets.shade[pal][fixedMap >= 0 ? fixedMap : light];
    }

    // ================================================================== BSP

    private void node(int n) {
        if (closedCount >= w) return;
        if ((n & DoomMap.SUBSECTOR_FLAG) != 0) {
            subsector(n & ~DoomMap.SUBSECTOR_FLAG);
            return;
        }
        DoomMap.Node nd = rm.nodes[n];
        int side = nd.side(cam.x(), cam.y());
        node(side == 0 ? nd.right() : nd.left());
        int[] farBox = side == 0 ? nd.leftBox() : nd.rightBox();
        if (boxVisible(farBox)) node(side == 0 ? nd.left() : nd.right());
    }

    /** R_CheckBBox simplifié : la boîte couvre-t-elle au moins une colonne encore libre ? */
    private boolean boxVisible(int[] box) {
        double top = box[0], bottom = box[1], left = box[2], right = box[3];
        if (cam.x() >= left && cam.x() <= right && cam.y() >= bottom && cam.y() <= top) return true;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE;
        double[][] corners = {{left, top}, {right, top}, {left, bottom}, {right, bottom}};
        for (double[] c : corners) {
            double dx = c[0] - cam.x(), dy = c[1] - cam.y();
            double z = dx * cos + dy * sin;
            if (z < NEAR) return true;                       // prudence : coin derrière la caméra
            double sx = w / 2.0 + (dx * sin - dy * cos) / z * proj;
            minX = Math.min(minX, sx);
            maxX = Math.max(maxX, sx);
        }
        int x0 = Math.max(0, (int) Math.floor(minX)), x1 = Math.min(w - 1, (int) Math.ceil(maxX));
        for (int x = x0; x <= x1; x++) if (!closed[x]) return true;
        return false;
    }

    private void subsector(int ss) {
        subsectorsVisited++;
        int first = rm.ssFirst[ss], count = rm.ssCount[ss];
        for (int i = 0; i < count; i++) seg(first + i);
    }

    // ================================================================== segs

    private void seg(int s) {
        double px = cam.x(), py = cam.y();
        double ax = rm.ax[s], ay = rm.ay[s], bx = rm.bx[s], by = rm.by[s];
        // face arrière : la caméra doit être à droite de v1→v2
        if ((bx - ax) * (py - ay) - (by - ay) * (px - ax) >= 0) return;

        double dxa = ax - px, dya = ay - py, dxb = bx - px, dyb = by - py;
        double za = dxa * cos + dya * sin, la = dxa * sin - dya * cos;
        double zb = dxb * cos + dyb * sin, lb = dxb * sin - dyb * cos;
        double ua = rm.uStart(s), ub = ua + rm.length[s];
        if (za < NEAR && zb < NEAR) return;
        if (za < NEAR) {
            double t = (NEAR - za) / (zb - za);
            la += (lb - la) * t; ua += (ub - ua) * t; za = NEAR;
        } else if (zb < NEAR) {
            double t = (NEAR - zb) / (za - zb);
            lb += (la - lb) * t; ub += (ua - ub) * t; zb = NEAR;
        }
        double sxa = w / 2.0 + la / za * proj, sxb = w / 2.0 + lb / zb * proj;
        if (sxb <= sxa) return;
        int x0 = Math.max(0, (int) Math.ceil(sxa - 0.5));
        int x1 = Math.min(w, (int) Math.ceil(sxb - 0.5));
        if (x0 >= x1) return;
        segsDrawn++;

        int front = rm.frontSector[s], back = rm.backSector[s];
        double vz = cam.z();
        double fc = rm.ceilH[front], ff = rm.floorH[front];
        double bc = back >= 0 ? rm.ceilH[back] : 0, bf = back >= 0 ? rm.floorH[back] : 0;
        boolean frontSky = rm.skyCeil[front];
        boolean bothSky = back >= 0 && frontSky && rm.skyCeil[back];
        int flags = rm.lineFlags[s];

        WallTexture mid = rm.middle[s], up = rm.upper[s], low = rm.lower[s];
        double midTop = (flags & RenderMap.LOWER_UNPEGGED) != 0 && mid != null ? ff + mid.height() : fc;
        double upTop = (flags & RenderMap.UPPER_UNPEGGED) != 0 || up == null ? fc : bc + up.height();
        double lowTop = (flags & RenderMap.LOWER_UNPEGGED) != 0 ? fc : bf;
        double rowOff = rm.rowOffset[s];

        int sectorLight = rm.light[front];
        int wallStart = startMap(sectorLight, rm.lightDelta[s]);
        int planeStart = startMap(sectorLight, 0);
        boolean markCeil = frontSky || fc > vz;
        boolean markFloor = ff < vz;

        double iza = 1 / za, izb = 1 / zb, uza = ua * iza, uzb = ub * izb, span = sxb - sxa;
        Masked mk = null;
        if (back >= 0 && mid != null) {
            double mTop = (flags & RenderMap.LOWER_UNPEGGED) != 0 ? Math.max(ff, bf) + mid.height() : Math.min(fc, bc);
            mk = new Masked(mid, x0, x1, mTop - vz + rowOff);
            masked.add(mk);
        }
        for (int x = x0; x < x1; x++) {
            if (closed[x]) continue;
            double t = (x + 0.5 - sxa) / span;
            double iz = iza + (izb - iza) * t;
            double depth = 1 / iz;
            double u = (uza + (uzb - uza) * t) * depth;
            double scale = proj * iz;
            int top = ceilClip[x], bot = floorClip[x];

            int yc = clamp((int) Math.ceil(horizon - (fc - vz) * scale - 0.5), top, bot);
            int yf = clamp((int) Math.ceil(horizon - (ff - vz) * scale - 0.5), top, bot);

            if (markCeil) {
                if (frontSky) drawSky(x, top, yc);
                else drawPlane(x, top, yc, fc, rm.ceilFlat[front], planeStart);
            }
            if (markFloor) drawPlane(x, yf, bot, ff, rm.floorFlat[front], planeStart);

            int light = wallLight(wallStart, scale / k);
            if (back < 0) {
                if (mid != null) drawWall(x, yc, yf, mid, u, midTop - vz + rowOff, scale, light);
                close(x, depth);
            } else {
                int ybc = clamp((int) Math.ceil(horizon - (bc - vz) * scale - 0.5), yc, yf);
                int ybf = clamp((int) Math.ceil(horizon - (bf - vz) * scale - 0.5), yc, yf);
                if (bothSky) ybc = yc;
                ybf = Math.max(ybf, ybc);
                if (bc < fc && !bothSky && up != null) drawWall(x, yc, ybc, up, u, upTop - vz + rowOff, scale, light);
                if (bf > ff && low != null) drawWall(x, ybf, yf, low, u, lowTop - vz + rowOff, scale, light);
                if (mk != null && ybc < ybf) mk.set(x, depth, u, scale, ybc, ybf, light);
                if (ybc >= ybf) {
                    close(x, depth);
                } else {
                    ceilClip[x] = ybc;
                    floorClip[x] = ybf;
                    pushWindow(x, depth, ybc, ybf);
                }
            }
        }
    }

    private void close(int x, double depth) {
        closed[x] = true;
        closedCount++;
        pushWindow(x, depth, 0, 0);
    }

    private void pushWindow(int x, double depth, int top, int bot) {
        int k = Math.min(winCount[x], MAX_WINDOWS - 1);
        winDepth[x][k] = (float) depth;
        winTop[x][k] = (short) top;
        winBot[x][k] = (short) bot;
        winCount[x] = k + 1;
    }

    private static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : Math.min(v, hi);
    }

    // ================================================================== éclairage (r_main.c)

    /** Colormap de départ pour une lumière de secteur 0..255. */
    private int startMap(int sectorLight, int delta) {
        int lightnum = Math.clamp((sectorLight >> 4) + delta + extraLight, 0, 15);
        return (15 - lightnum) * 4;
    }

    /** scalelight : plus le mur est proche (scale grand, en pixels de l'écran 320), plus il est clair. */
    private static int wallLight(int startMap, double scale) {
        int j = Math.min(47, (int) (scale * 16));
        return Math.clamp(startMap - j / 2, 0, 31);
    }

    /** zlight : lumière des sols/plafonds selon la distance. */
    private static int planeLight(int startMap, double depth) {
        int j = Math.min(127, (int) (depth / 16));
        return Math.clamp(startMap - 80 / (j + 1), 0, 31);
    }

    // ================================================================== tracé

    private void drawWall(int x, int y0, int y1, WallTexture tex, double u, double texTopRel, double scale, int light) {
        if (y0 >= y1) return;
        int[] sh = sh(light);
        int h = tex.height();
        int col = Math.floorMod((int) Math.floor(u), tex.width()) * h;
        byte[] px = tex.pixels();
        double step = 1 / scale;
        double v = texTopRel - (horizon - (y0 + 0.5)) * step;
        for (int y = y0; y < y1; y++) {
            fb[y * w + x] = sh[px[col + Math.floorMod((int) Math.floor(v), h)] & 0xFF];
            v += step;
        }
    }

    private void drawPlane(int x, int y0, int y1, double height, byte[] flat, int startMap) {
        double dz = (height - cam.z()) * proj;
        double rx = rayX[x], ry = rayY[x], px = cam.x(), py = cam.y();
        for (int y = y0; y < y1; y++) {
            double depth = dz / (horizon - (y + 0.5));
            int tx = (int) Math.floor(px + rx * depth) & 63;
            int ty = (int) Math.floor(-(py + ry * depth)) & 63;
            fb[y * w + x] = sh(planeLight(startMap, depth))[flat[ty * 64 + tx] & 0xFF];
        }
    }

    private void drawSky(int x, int y0, int y1) {
        if (sky == null) {
            for (int y = y0; y < y1; y++) fb[y * w + x] = 0x405070;
            return;
        }
        int[] sh = sh(0);
        int col = Math.floorMod(skyCol[x], sky.width()) * sky.height();
        byte[] px = sky.pixels();
        for (int y = y0; y < y1; y++) {
            // texturemid 100, en lignes de l'écran 320×200
            fb[y * w + x] = sh[px[col + Math.floorMod(y / k + 100 - horizon / k, sky.height())] & 0xFF];
        }
    }

    // ================================================================== textures transparentes

    /** Milieu d'une ligne à deux côtés (grille, barreaux) : dessiné avec les sprites (r_segs.c, R_RenderMaskedSegRange). */
    private final List<Masked> masked = new ArrayList<>();

    private final class Masked {
        final WallTexture tex;
        final int x0;
        final double texTopRel;
        final float[] depth;
        final double[] u, scale;
        final short[] top, bot;
        final byte[] light;
        double depthSum;
        int columns;

        Masked(WallTexture tex, int x0, int x1, double texTopRel) {
            this.tex = tex;
            this.x0 = x0;
            this.texTopRel = texTopRel;
            int n = x1 - x0;
            depth = new float[n];
            u = new double[n];
            scale = new double[n];
            top = new short[n];
            bot = new short[n];
            light = new byte[n];
            java.util.Arrays.fill(depth, -1);
        }

        void set(int x, double d, double uu, double sc, int t, int b, int l) {
            int i = x - x0;
            depth[i] = (float) d;
            u[i] = uu;
            scale[i] = sc;
            top[i] = (short) t;
            bot[i] = (short) b;
            light[i] = (byte) l;
            depthSum += d;
            columns++;
        }

        double sortDepth() {
            return columns == 0 ? 0 : depthSum / columns;
        }

        void draw() {
            int h = tex.height();
            byte[] px = tex.pixels();
            boolean[] solid = tex.solid();
            for (int i = 0; i < depth.length; i++) {
                if (depth[i] < 0) continue;
                int x = x0 + i;
                int[] sh = sh(light[i]);
                int col = Math.floorMod((int) Math.floor(u[i]), tex.width()) * h;
                double step = 1 / scale[i];
                double v = texTopRel - (horizon - (top[i] + 0.5)) * step;
                for (int y = top[i]; y < bot[i]; y++, v += step) {
                    if (v < 0 || v >= h) continue;              // une seule fois, pas de répétition
                    int k = col + (int) v;
                    if (solid[k]) fb[y * w + x] = sh[px[k] & 0xFF];
                }
            }
        }
    }

    // ================================================================== sprites

    /** Un sprite à dessiner, venu d'un acteur ou d'un objet figé de la carte. */
    private record VisSprite(double depth, double lateral, double dx, double dy, double angle, String prefix, char frame,
                             boolean bright, int sector, double z, boolean hanging, boolean fuzz) { }

    /** Sprites et textures transparentes, triés du plus loin au plus proche. */
    private record Drawable(double depth, Runnable draw) { }

    private void renderSprites(double time) {
        List<Drawable> all = new ArrayList<>();
        for (Masked m : masked) if (m.columns > 0) all.add(new Drawable(m.sortDepth(), m::draw));
        fuzzPhase++;
        if (actors != null) {
            for (Mobj m : actors) {
                if (m.removed || m.isPlayer || m.state == null) continue;
                if (!assets.sprites.has(m.sprite(), m.frame())) continue;
                addSprite(all, m.renderX(frac), m.renderY(frac), m.angle, m.sprite(), m.frame(), m.bright(), m.sector, m.renderZ(frac),
                    m.has(MobjType.SPAWNCEILING), m.fuzz());
            }
        } else {
            for (World.WorldThing t : rm.world.things) {
                ThingSprites.Def def = ThingSprites.def(t.type);
                if (def == null || !assets.sprites.has(def.prefix(), def.frames().charAt(0))) continue;
                int frameIdx = def.tics() <= 0 ? 0 : (int) (time * 35 / def.tics()) % def.frames().length();
                addSprite(all, t.x, t.y, t.angle, def.prefix(), def.frames().charAt(frameIdx), def.bright(), t.sector,
                    rm.floorH[t.sector], def.hanging(), false);
            }
        }
        all.sort(Comparator.comparingDouble(Drawable::depth).reversed());
        for (Drawable d : all) d.draw().run();
    }

    private void addSprite(List<Drawable> all, double x, double y, double angle, String prefix, char frame, boolean bright,
                           int sector, double z, boolean hanging, boolean fuzz) {
        double dx = x - cam.x(), dy = y - cam.y();
        double depth = dx * cos + dy * sin;
        if (depth < 4) return;
        double lat = dx * sin - dy * cos;
        if (Math.abs(lat) > depth * 1.4 + 64) return;          // hors du champ de vision
        VisSprite v = new VisSprite(depth, lat, dx, dy, angle, prefix, frame, bright, sector, z, hanging, fuzz);
        all.add(new Drawable(depth, () -> drawSprite(v)));
    }

    private void drawSprite(VisSprite v) {
        // rotation : angle sous lequel l'objet voit la caméra, relatif à son orientation
        double toViewer = Math.atan2(-v.dy(), -v.dx());
        double a = toViewer - v.angle() + Math.PI / 8;
        a -= Math.floor(a / (2 * Math.PI)) * 2 * Math.PI;
        Sprites.Frame f = assets.sprites.get(v.prefix(), v.frame(), (int) (a / (Math.PI / 4)) & 7);
        Picture pic = f.picture();

        double scale = proj / v.depth();
        double sx = w / 2.0 + v.lateral() * scale;
        double left = sx - pic.leftOffset() * scale;
        double topWorld = v.hanging() ? rm.ceilH[v.sector()] : v.z() + pic.topOffset();
        double top = horizon - (topWorld - cam.z()) * scale;
        int[] shade = sh(v.bright() ? 0 : wallLight(startMap(rm.light[v.sector()], 0), scale / k));

        int x0 = Math.max(0, (int) Math.ceil(left - 0.5));
        int x1 = Math.min(w, (int) Math.ceil(left + pic.width() * scale - 0.5));
        // échantillonnage : dans l'image affinée si demandé, à SMOOTH pixels par pixel d'origine
        Picture src = smoothSprites ? assets.smooth(pic) : pic;
        double texScale = scale / (src.width() / (double) pic.width());
        for (int x = x0; x < x1; x++) {
            // fenêtre visible à cette profondeur
            int clipTop = 0, clipBot = viewH;
            for (int k = 0; k < winCount[x]; k++) {
                if (winDepth[x][k] >= v.depth()) break;
                clipTop = winTop[x][k];
                clipBot = winBot[x][k];
            }
            if (clipTop >= clipBot) continue;
            int col = Math.min(src.width() - 1, (int) ((x + 0.5 - left) / texScale));
            if (f.flipped()) col = src.width() - 1 - col;
            int y0 = Math.max(clipTop, (int) Math.ceil(top - 0.5));
            int y1 = Math.min(clipBot, (int) Math.ceil(top + pic.height() * scale - 0.5));
            for (int y = y0; y < y1; y++) {
                int row = Math.min(src.height() - 1, (int) ((y + 0.5 - top) / texScale));
                int c = src.at(col, row);
                if (c < 0) continue;
                if (v.fuzz()) {
                    fb[y * w + x] = fuzzPixel(x, y);          // spectre, joueur invisible
                } else {
                    fb[y * w + x] = shade[c];
                }
            }
        }
    }

    // ================================================================== arme et texte

    /** Arme à la Doom (R_DrawPSprite : y = centre de la vue - 100 + sy - topoffset). */
    public void drawWeapon(String lump, double sx, double sy, int light) {
        drawWeapon(lump, sx, sy, light, false);
    }

    /**
     * Arme ; {@code fuzz} : arme floue du joueur invisible (R_DrawPSprite donne MF_SHADOW au
     * sprite d'arme tant que pw_invisibility dépasse 4*32 tics, puis le fait clignoter).
     */
    public void drawWeapon(String lump, double sx, double sy, int light, boolean fuzz) {
        if (!assets.hasPicture(lump)) return;
        Picture p = assets.picture(lump);
        int[] sh = sh(light);
        // en pixels réels : chaque pixel de l'image devient un carré k×k, ou est pris dans
        // l'image affinée (SMOOTH pixels par pixel d'origine) si elle est plus fine que l'écran
        Picture src = smoothSprites && k > 1 ? assets.smooth(p) : p;
        int f = src.width() / p.width();
        // au pixel réel près : en 640×400, l'arme interpolée glisse par demi-pixels de 320×200
        int left = (int) Math.round((sx - p.leftOffset()) * k);
        int top = (int) Math.round((horizon / (double) k - 100 + sy - p.topOffset()) * k);
        for (int i = 0; i < p.width() * k; i++) {
            int x = left + i;
            if (x < 0 || x >= w) continue;
            for (int j = 0; j < p.height() * k; j++) {
                int y = top + j;
                if (y < 0 || y >= viewH) continue;
                int c = src.at(i * f / k, j * f / k);
                if (c < 0) continue;
                if (fuzz) fb[y * w + x] = fuzzPixel(x, y);
                else fb[y * w + x] = sh[c];
            }
        }
    }

    /** Effet « flou » (R_DrawFuzzColumn) : le pixel voisin du dessus ou du dessous, assombri. */
    private int fuzzPixel(int x, int y) {
        int from = Math.clamp(y + (((x + y + fuzzPhase) & 1) == 0 ? -1 : 1), 0, viewH - 1);
        int rgb = fb[from * w + x];
        return ((rgb >> 16 & 255) * 5 / 8) << 16 | ((rgb >> 8 & 255) * 5 / 8) << 8 | (rgb & 255) * 5 / 8;
    }

    /** Image d'interface à sa position (offsets du patch compris). */
    public void drawPatch(String lump, int x, int y) {
        if (!assets.hasPicture(lump)) return;
        Picture p = assets.picture(lump);
        blit(p, x - p.leftOffset(), y - p.topOffset(), sh(0));
    }

    /** Image en coordonnées 320×200, chaque pixel agrandi en carré k×k. */
    private void blit(Picture p, int vx, int vy, int[] sh) {
        for (int i = 0; i < p.width(); i++) {
            for (int j = 0; j < p.height(); j++) {
                int c = p.at(i, j);
                if (c < 0) continue;
                int px = (vx + i) * k, py = (vy + j) * k;
                if (px < 0 || px >= w || py < 0 || py >= h) continue;
                int rgb = sh[c];
                for (int dy = 0; dy < k; dy++) for (int dx = 0; dx < k; dx++) fb[(py + dy) * w + px + dx] = rgb;
            }
        }
    }

    public void drawText(String s, int x, int y) {
        int[] sh = sh(0);
        for (char ch : s.toCharArray()) {
            String name = String.format("STCFN%03d", (int) Character.toUpperCase(ch));
            if (ch == ' ' || !assets.hasPicture(name)) {
                x += 4;
                continue;
            }
            Picture p = assets.picture(name);
            blit(p, x - p.leftOffset(), y - p.topOffset(), sh);
            x += p.width();
        }
    }

    /** Lumière (colormap) de l'arme : la plus claire du secteur du joueur. */
    public int weaponLight(int sector) {
        return Math.clamp(startMap(rm.light[sector], 0) - 23, 0, 31);
    }
}

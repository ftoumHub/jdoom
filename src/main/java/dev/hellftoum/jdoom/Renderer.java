package dev.hellftoum.jdoom;

import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.Picture;
import dev.hellftoum.jdoom.wad.Sprites;
import dev.hellftoum.jdoom.wad.WallTexture;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Rendu logiciel 320×200 à la manière de Doom :
 * <ul>
 *   <li>pixels en indices de palette, éclairés via COLORMAP (assombrissement avec la distance) ;</li>
 *   <li>FOV 90°, murs de 128 unités, œil à 41 unités, pixels "hauts" (affichage 4:3) ;</li>
 *   <li>sprites à 8 rotations, positionnés avec leurs offsets, masqués par z-buffer ;</li>
 *   <li>palettes rouges (dégâts) et jaunes (bonus) de PLAYPAL.</li>
 * </ul>
 * Repère : x vers l'est, y vers le sud (comme la grille ASCII). Les angles des entités
 * sont exprimés dans le repère Doom (y vers le nord), d'où les -dy dans les atan2.
 */
public final class Renderer {

    public static final int WIDTH = 320;
    public static final int HEIGHT = 200;
    public static final int VIEW_H = 168;
    private static final int HORIZON = VIEW_H / 2;
    private static final double PROJ = WIDTH / 2.0;
    private static final double CEILING = 128 / 64.0;

    public final BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
    final int[] fb = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    private final double[] zBuffer = new double[WIDTH];
    private final Assets assets;
    private final Hud hud;

    private WallTexture[] walls;
    private byte[] floorFlat;
    private byte[] ceilingFlat;
    private Level cachedLevel;
    /** Table d'éclairage de la palette courante : [niveau 0..31][indice] → RGB. */
    int[][] shade;
    private int extraLight;

    public Renderer(Assets assets) {
        this.assets = assets;
        this.hud = new Hud(assets, this);
    }

    public void render(Game game) {
        if (game.level != cachedLevel) {
            cachedLevel = game.level;
            walls = game.level.wallTextures().stream().map(assets::texture).toArray(WallTexture[]::new);
            floorFlat = assets.flat(game.level.floorFlat());
            ceilingFlat = assets.flat(game.level.ceilingFlat());
        }
        shade = assets.shade[paletteIndex(game)];
        extraLight = game.muzzleFlash() ? 2 : 0;

        if (game.automap) {
            hud.drawAutomap(game);
        } else {
            Player p = game.player;
            double eye = game.viewZ();
            renderFlats(p, eye);
            renderWalls(game.map, p, eye);
            renderSprites(game, p, eye);
            renderWeapon(game);
        }
        hud.draw(game);
    }

    /** ST_doPaletteStuff de Doom. */
    private int paletteIndex(Game g) {
        int cnt = (int) Math.ceil(g.damageCount);
        if (cnt > 0) {
            int pal = Math.min(7, (cnt + 7) >> 3);
            return Math.min(assets.paletteCount - 1, pal + 1);
        }
        int bonus = (int) Math.ceil(g.bonusCount);
        if (bonus > 0) {
            int pal = Math.min(3, (bonus + 7) >> 3);
            return Math.min(assets.paletteCount - 1, pal + 9);
        }
        return 0;
    }

    private int light(double dist, int delta) {
        return Math.clamp((int) (1 + dist * 1.45) + delta - extraLight, 0, Assets.LIGHT_LEVELS - 1);
    }

    // ================================================================== sol / plafond

    private void renderFlats(Player p, double eye) {
        double rdx0 = p.dirX - p.planeX, rdy0 = p.dirY - p.planeY;
        double rdx1 = p.dirX + p.planeX, rdy1 = p.dirY + p.planeY;
        for (int y = 0; y < VIEW_H; y++) {
            boolean floor = y >= HORIZON;
            double dist = floor ? eye * PROJ / (y + 0.5 - HORIZON)
                                : (CEILING - eye) * PROJ / (HORIZON - y - 0.5);
            byte[] flat = floor ? floorFlat : ceilingFlat;
            int[] sh = shade[light(dist, 0)];
            double stepX = dist * (rdx1 - rdx0) / WIDTH;
            double stepY = dist * (rdy1 - rdy0) / WIDTH;
            double fx = p.x + dist * rdx0 + stepX * 0.5;
            double fy = p.y + dist * rdy0 + stepY * 0.5;
            int row = y * WIDTH;
            for (int x = 0; x < WIDTH; x++) {
                int tx = (int) Math.floor(fx * 64) & 63;
                int ty = (int) Math.floor(fy * 64) & 63;
                fb[row + x] = sh[flat[ty * 64 + tx] & 0xFF];
                fx += stepX;
                fy += stepY;
            }
        }
    }

    // ================================================================== murs

    private void renderWalls(GameMap map, Player p, double eye) {
        for (int x = 0; x < WIDTH; x++) {
            double cameraX = 2.0 * (x + 0.5) / WIDTH - 1;
            double rdx = p.dirX + p.planeX * cameraX;
            double rdy = p.dirY + p.planeY * cameraX;
            GameMap.Hit hit = map.cast(p.x, p.y, rdx, rdy);
            double d = hit.dist();
            zBuffer[x] = d;

            WallTexture tex = walls[Math.clamp(hit.cell() - 1, 0, walls.length - 1)];
            // coordonnée le long du mur, orientée pour que la texture se lise de gauche à droite
            double along = hit.side() == 0 ? p.y + d * rdy : p.x + d * rdx;
            double u = hit.side() == 0 ? (rdx > 0 ? along : -along) : (rdy > 0 ? -along : along);
            int tx = Math.floorMod((int) Math.floor(u * 64), tex.width());

            double top = HORIZON - (CEILING - eye) * PROJ / d;
            double bottom = HORIZON + eye * PROJ / d;
            int y0 = Math.max(0, (int) Math.ceil(top - 0.5));
            int y1 = Math.min(VIEW_H, (int) Math.ceil(bottom - 0.5));
            double step = 64 * d / PROJ;
            double v = (y0 + 0.5 - top) * step;
            int[] sh = shade[light(d, hit.side() == 1 ? 1 : -1)];
            int h = tex.height();
            int colBase = tx * h;
            byte[] px = tex.pixels();
            for (int y = y0; y < y1; y++) {
                int ty = (int) v % h;
                fb[y * WIDTH + x] = sh[px[colBase + ty] & 0xFF];
                v += step;
            }
        }
    }

    // ================================================================== sprites

    /** Frame à afficher pour une entité : préfixe de sprite, lettre de frame, plein éclairage. */
    record SpriteRef(String prefix, char frame, boolean fullBright) { }

    static SpriteRef spriteFor(Entity e, Game g) {
        int tic4 = (int) (g.time / (4 * Game.TIC));
        int stateTic = (int) (e.stateTime / Game.TIC);
        return switch (e.kind) {
            case IMP -> switch (e.state) {
                case IDLE -> new SpriteRef("TROO", (int) (g.time / (10 * Game.TIC)) % 2 == 0 ? 'A' : 'B', false);
                case CHASE -> new SpriteRef("TROO", (char) ('A' + (int) (g.time / (5 * Game.TIC)) % 4), false);
                case ATTACK -> new SpriteRef("TROO", stateTic < 8 ? 'E' : stateTic < 16 ? 'F' : 'G', false);
                case PAIN -> new SpriteRef("TROO", 'H', false);
                case DYING -> new SpriteRef("TROO", (char) ('I' + Math.min(4, stateTic / 6)), false);
                case DEAD -> new SpriteRef("TROO", 'M', false);
            };
            case BARREL -> e.isAlive()
                ? new SpriteRef("BAR1", tic4 % 4 < 2 ? 'A' : 'B', false)
                : new SpriteRef("BEXP", (char) ('A' + Math.min(4, stateTic / 5)), true);
            case FIREBALL -> e.isAlive()
                ? new SpriteRef("BAL1", tic4 % 2 == 0 ? 'A' : 'B', true)
                : new SpriteRef("BAL1", (char) ('C' + Math.min(2, stateTic / 6)), true);
            case PUFF -> new SpriteRef("PUFF", (char) ('A' + Math.min(3, stateTic / 4)), stateTic < 8);
            case BLOOD -> new SpriteRef("BLUD", (char) ('C' - Math.min(2, stateTic / 5)), false);
            default -> new SpriteRef(e.kind.sprite, 'A', e.kind == Entity.Kind.LAMP);
        };
    }

    /** Rotation 0..7 selon l'angle de vue (R_ProjectSprite de Doom). */
    static int rotation(Entity e, double viewerX, double viewerY) {
        double toViewer = Math.atan2(-(viewerY - e.y), viewerX - e.x);
        double a = toViewer - e.angle + Math.PI / 8;
        a = a - Math.floor(a / (2 * Math.PI)) * 2 * Math.PI;
        return (int) (a / (Math.PI / 4)) & 7;
    }

    private void renderSprites(Game game, Player p, double eye) {
        List<Entity> list = new ArrayList<>();
        for (Entity e : game.entities) {
            if (e.removed) continue;
            double dx = e.x - p.x, dy = e.y - p.y;
            e.distSq = dx * dx + dy * dy;
            list.add(e);
        }
        list.sort(Comparator.comparingDouble((Entity e) -> e.distSq).reversed());

        double invDet = 1.0 / (p.planeX * p.dirY - p.dirX * p.planeY);
        for (Entity e : list) {
            double sx = e.x - p.x, sy = e.y - p.y;
            double tX = invDet * (p.dirY * sx - p.dirX * sy);
            double tY = invDet * (-p.planeY * sx + p.planeX * sy);
            if (tY <= 0.15) continue;

            SpriteRef ref = spriteFor(e, game);
            Sprites.Frame frame = assets.sprites.get(ref.prefix(), ref.frame(), rotation(e, p.x, p.y));
            Picture pic = frame.picture();
            double scale = PROJ / (64 * tY);
            double screenX = WIDTH / 2.0 * (1 + tX / tY);
            double left = screenX - pic.leftOffset() * scale;
            double top = HORIZON - (e.z + pic.topOffset() / 64.0 - eye) * PROJ / tY;
            int[] sh = shade[ref.fullBright() ? 0 : light(tY, 0)];

            int x0 = Math.max(0, (int) Math.ceil(left - 0.5));
            int x1 = Math.min(WIDTH, (int) Math.ceil(left + pic.width() * scale - 0.5));
            int y0 = Math.max(0, (int) Math.ceil(top - 0.5));
            int y1 = Math.min(VIEW_H, (int) Math.ceil(top + pic.height() * scale - 0.5));
            for (int x = x0; x < x1; x++) {
                if (tY >= zBuffer[x]) continue;
                int col = Math.min(pic.width() - 1, (int) ((x + 0.5 - left) / scale));
                if (frame.flipped()) col = pic.width() - 1 - col;
                for (int y = y0; y < y1; y++) {
                    int row = Math.min(pic.height() - 1, (int) ((y + 0.5 - top) / scale));
                    int c = pic.at(col, row);
                    if (c >= 0) fb[y * WIDTH + x] = sh[c];
                }
            }
        }
    }

    // ================================================================== arme

    private void renderWeapon(Game game) {
        double bob = game.weaponTime < 0 ? game.bobAmount * 10 : 0;
        double sx = 1 + bob * Math.cos(game.bobPhase);
        double sy = 32 + bob * Math.abs(Math.sin(game.bobPhase));
        if (game.outcome == Game.Outcome.DEAD) sy += Math.min(game.deathTime * 120, 110);
        drawPsprite(assets.picture("PISG" + game.weaponFrame() + "0"), sx, sy, shade[game.muzzleFlash() ? 0 : 3]);
        if (game.muzzleFlash()) {
            drawPsprite(assets.picture("PISFA0"), sx, sy, shade[0]);
        }
    }

    /** R_DrawPSprite : x = sx - leftOffset ; y = centerY - 100 + sy - topOffset. */
    private void drawPsprite(Picture pic, double sx, double sy, int[] sh) {
        int left = (int) Math.round(sx - pic.leftOffset());
        int top = (int) Math.round(HORIZON - 100 + sy - pic.topOffset());
        for (int x = 0; x < pic.width(); x++) {
            int px = left + x;
            if (px < 0 || px >= WIDTH) continue;
            for (int y = 0; y < pic.height(); y++) {
                int py = top + y;
                if (py < 0 || py >= VIEW_H) continue;
                int c = pic.at(x, y);
                if (c >= 0) fb[py * WIDTH + px] = sh[c];
            }
        }
    }
}

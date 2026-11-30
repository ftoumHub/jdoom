package dev.hellftoum.jdoom;

import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.Picture;

/** Barre d'état, messages (police STCFN) et carte (TAB), avec les graphismes du WAD. */
final class Hud {

    private static final int W = Renderer.WIDTH;
    private static final int H = Renderer.HEIGHT;
    private static final int RED = 176;      // couleur des murs de l'automap Doom
    private static final int WHITE = 209;
    private static final int GREY = 96;

    private final Assets assets;
    private final Renderer r;

    Hud(Assets assets, Renderer r) {
        this.assets = assets;
        this.r = r;
    }

    void draw(Game g) {
        drawStatusBar(g);
        if (g.messageTime > 0 && !g.message.isEmpty()) {
            if (g.outcome == Game.Outcome.PLAYING) {
                drawText(g.message, 2, 2);
            } else {
                drawText(g.message, (W - textWidth(g.message)) / 2, Renderer.VIEW_H / 2 - 30);
            }
        }
    }

    // ================================================================== barre d'état

    private void drawStatusBar(Game g) {
        Player p = g.player;
        patch("STBAR", 0, 168);
        patch("STARMS", 104, 168);
        for (int i = 2; i <= 7; i++) {
            patch((i == 2 ? "STYSNUM" : "STGNUM") + i, 111 + (i - 2) % 3 * 12, 172 + (i - 2) / 3 * 10);
        }
        bigNumber(p.ammo, 44, 171);
        bigNumber(p.health, 90, 171);
        patch("STTPRCNT", 90, 171);
        bigNumber(p.armor, 221, 171);
        patch("STTPRCNT", 221, 171);
        patch(face(g), 143, 168);
        // tableau des munitions (balles, cartouches, roquettes, cellules)
        int[][] ammo = {{p.ammo, Player.MAX_AMMO}, {0, 50}, {0, 50}, {0, 300}};
        for (int i = 0; i < 4; i++) {
            smallNumber(ammo[i][0], 288, 173 + i * 6);
            smallNumber(ammo[i][1], 314, 173 + i * 6);
        }
    }

    private String face(Game g) {
        int health = g.player.health;
        if (health <= 0) return "STFDEAD0";
        int pain = Math.min(4, (100 - health) * 5 / 101);
        if (g.outcome == Game.Outcome.WON) return "STFEVL" + pain;
        if (g.hurtFace > 0) return "STFOUCH" + pain;
        if (g.weaponTime >= 0 && g.refire) return "STFKILL" + pain;
        // regard qui change de façon pseudo-aléatoire, comme dans Doom
        int bucket = (int) (g.time * 1.5);
        int look = Math.floorMod(bucket * 1103515245 + 12345 >> 8, 3);
        return "STFST" + pain + look;
    }

    private void bigNumber(int value, int right, int y) {
        number(value, right, y, "STTNUM");
    }

    private void smallNumber(int value, int right, int y) {
        number(value, right, y, "STYSNUM");
    }

    /** STlib_drawNum : chiffres alignés à droite qui se terminent en x = right. */
    private void number(int value, int right, int y, String font) {
        String s = Integer.toString(Math.max(0, value));
        int x = right;
        for (int i = s.length() - 1; i >= 0; i--) {
            Picture d = assets.picture(font + s.charAt(i));
            x -= d.width();
            patch(d, x, y);
        }
    }

    // ================================================================== texte

    private String glyph(char c) {
        return String.format("STCFN%03d", (int) Character.toUpperCase(c));
    }

    private int textWidth(String s) {
        int w = 0;
        for (char c : s.toCharArray()) {
            String n = glyph(c);
            w += c == ' ' || !assets.hasPicture(n) ? 4 : assets.picture(n).width();
        }
        return w;
    }

    private void drawText(String s, int x, int y) {
        for (char c : s.toCharArray()) {
            String n = glyph(c);
            if (c == ' ' || !assets.hasPicture(n)) {
                x += 4;
                continue;
            }
            Picture p = assets.picture(n);
            patch(p, x, y);
            x += p.width();
        }
    }

    // ================================================================== automap

    void drawAutomap(Game g) {
        int[] sh = r.shade[0];
        int black = sh[0];
        for (int i = 0; i < W * Renderer.VIEW_H; i++) r.fb[i] = black;
        GameMap m = g.map;
        int s = Math.min(W / m.width(), Renderer.VIEW_H / m.height());
        int ox = (W - m.width() * s) / 2, oy = (Renderer.VIEW_H - m.height() * s) / 2;
        int red = sh[RED], grey = sh[GREY];
        for (int y = 0; y < m.height(); y++) {
            for (int x = 0; x < m.width(); x++) {
                if (!m.isWall(x, y)) continue;
                int px = ox + x * s, py = oy + y * s;
                if (!m.isWall(x, y - 1)) line(px, py, px + s, py, red);
                if (!m.isWall(x, y + 1)) line(px, py + s, px + s, py + s, red);
                if (!m.isWall(x - 1, y)) line(px, py, px, py + s, red);
                if (!m.isWall(x + 1, y)) line(px + s, py, px + s, py + s, red);
            }
        }
        for (Entity e : g.entities) {
            if (e.kind == Entity.Kind.IMP && e.isAlive()) {
                int ex = ox + (int) (e.x * s), ey = oy + (int) (e.y * s);
                line(ex - 1, ey, ex + 1, ey, grey);
            }
        }
        // flèche du joueur
        Player p = g.player;
        double cx = ox + p.x * s, cy = oy + p.y * s, len = s * 0.9;
        double tipX = cx + p.dirX * len, tipY = cy + p.dirY * len;
        int white = sh[WHITE];
        line((int) (cx - p.dirX * len), (int) (cy - p.dirY * len), (int) tipX, (int) tipY, white);
        double back = len * 0.5;
        line((int) tipX, (int) tipY, (int) (tipX - p.dirX * back - p.dirY * back), (int) (tipY - p.dirY * back + p.dirX * back), white);
        line((int) tipX, (int) tipY, (int) (tipX - p.dirX * back + p.dirY * back), (int) (tipY - p.dirY * back - p.dirX * back), white);
    }

    private void line(int x0, int y0, int x1, int y1, int rgb) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx + dy;
        while (true) {
            if (x0 >= 0 && x0 < W && y0 >= 0 && y0 < Renderer.VIEW_H) r.fb[y0 * W + x0] = rgb;
            if (x0 == x1 && y0 == y1) return;
            int e2 = 2 * err;
            if (e2 >= dy) { err += dy; x0 += sx; }
            if (e2 <= dx) { err += dx; y0 += sy; }
        }
    }

    // ================================================================== patches

    private void patch(String name, int x, int y) {
        if (assets.hasPicture(name)) patch(assets.picture(name), x, y);
    }

    /** V_DrawPatch : la position est corrigée par les offsets du patch. */
    private void patch(Picture p, int x, int y) {
        int[] sh = r.shade[0];
        x -= p.leftOffset();
        y -= p.topOffset();
        for (int i = 0; i < p.width(); i++) {
            int px = x + i;
            if (px < 0 || px >= W) continue;
            for (int j = 0; j < p.height(); j++) {
                int py = y + j;
                if (py < 0 || py >= H) continue;
                int c = p.at(i, j);
                if (c >= 0) r.fb[py * W + px] = sh[c];
            }
        }
    }
}

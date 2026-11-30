package dev.hellftoum.jdoom.render;

import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.Picture;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * Un écran en palette normale, pour tout ce qui n'est pas la vue 3D : pages plein écran,
 * menus, écran de fin de niveau, textes de fin (v_video.c : V_DrawPatch ; hu_stuff.c : la police
 * STCFN). On y dessine en coordonnées 320×200 ; en 640×400 ({@code k = 2}), chaque pixel des
 * images devient un carré 2×2.
 */
public final class Screen {

    /** Dimensions des coordonnées de dessin, celles de l'écran de Doom. */
    public static final int W = 320, H = 200;
    /** Premier caractère de la police STCFN (HU_FONTSTART) et nombre de caractères. */
    private static final int FONT_START = '!', FONT_SIZE = '_' - '!' + 1;

    /** Facteur de résolution et taille réelle de l'image (320·k × 200·k). */
    public final int k, pw, ph;
    public final BufferedImage image;
    public final int[] fb;
    private final Assets assets;
    private final int[] palette;

    public Screen(Assets assets) {
        this(assets, 1);
    }

    public Screen(Assets assets, int k) {
        this.assets = assets;
        this.palette = assets.shade[0][0];
        this.k = k;
        pw = W * k;
        ph = H * k;
        image = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_RGB);
        fb = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
    }

    /** Un pixel des coordonnées 320×200, en carré k×k. */
    private void plot(int x, int y, int rgb) {
        int px = x * k, py = y * k;
        for (int dy = 0; dy < k; dy++) {
            int row = (py + dy) * pw + px;
            for (int dx = 0; dx < k; dx++) fb[row + dx] = rgb;
        }
    }

    public boolean has(String lump) {
        return assets.hasPicture(lump);
    }

    public Picture picture(String lump) {
        return assets.picture(lump);
    }

    public int width(String lump) {
        return has(lump) ? assets.picture(lump).width() : 0;
    }

    public int height(String lump) {
        return has(lump) ? assets.picture(lump).height() : 0;
    }

    /** Recopie une image (la vue du jeu, l'automap), agrandie ou réduite à la taille de l'écran. */
    public void copy(BufferedImage src) {
        if (src.getWidth() == pw && src.getHeight() == ph && src.getType() == BufferedImage.TYPE_INT_RGB) {
            int[] s = ((DataBufferInt) src.getRaster().getDataBuffer()).getData();
            System.arraycopy(s, 0, fb, 0, fb.length);
            return;
        }
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, pw, ph, null);
        g.dispose();
    }

    public void fill(int rgb) {
        java.util.Arrays.fill(fb, rgb);
    }

    /** V_DrawPatch : image à (x, y), décalée de ses offsets, découpée aux bords. */
    public void drawPatch(String lump, int x, int y) {
        if (!has(lump)) return;
        Picture p = assets.picture(lump);
        int left = x - p.leftOffset(), top = y - p.topOffset();
        for (int i = 0; i < p.width(); i++) {
            int px = left + i;
            if (px < 0 || px >= W) continue;
            for (int j = 0; j < p.height(); j++) {
                int py = top + j;
                if (py < 0 || py >= H) continue;
                int c = p.at(i, j);
                if (c >= 0) plot(px, py, palette[c]);
            }
        }
    }

    /** Une colonne d'image à la colonne {@code x} de l'écran (F_DrawPatchCol, défilement de fin d'E3). */
    public void drawPatchColumn(String lump, int x, int col) {
        if (!has(lump)) return;
        Picture p = assets.picture(lump);
        if (col < 0 || col >= p.width() || x < 0 || x >= W) return;
        for (int j = 0; j < Math.min(H, p.height()); j++) {
            int c = p.at(col, j);
            if (c >= 0) plot(x, j, palette[c]);
        }
    }

    public boolean flatExists(String name) {
        return assets.flatOrNull(name) != null;
    }

    /** Remplit l'écran d'un flat 64×64 répété (fond des textes de fin). Noir si le flat manque. */
    public void tileFlat(String name) {
        byte[] f = assets.flatOrNull(name);
        if (f == null) {
            fill(0);
            return;
        }
        for (int y = 0; y < ph; y++) {
            for (int x = 0; x < pw; x++) fb[y * pw + x] = palette[f[((y / k) & 63) * 64 + ((x / k) & 63)] & 0xFF];
        }
    }

    // ================================================================== police

    private String glyph(char ch) {
        int c = Character.toUpperCase(ch) - FONT_START;
        if (c < 0 || c >= FONT_SIZE) return null;
        String name = String.format("STCFN%03d", c + FONT_START);
        return has(name) ? name : null;
    }

    /** M_StringWidth : largeur d'une ligne ; 4 pixels pour un caractère absent de la police. */
    public int textWidth(String line) {
        int w = 0;
        for (char ch : line.toCharArray()) {
            String g = glyph(ch);
            w += g == null ? 4 : width(g);
        }
        return w;
    }

    /** Hauteur d'une ligne de la police. */
    public int fontHeight() {
        return Math.max(1, height("STCFN065"));
    }

    /**
     * M_WriteText : texte en majuscules, {@code \n} pour aller à la ligne ({@code lineHeight} pixels
     * plus bas). Comme F_TextWrite, une ligne trop longue s'arrête au bord de l'écran.
     */
    public void drawText(String text, int x, int y, int lineHeight) {
        int cx = x, cy = y;
        for (char ch : text.toCharArray()) {
            if (ch == '\n') {
                cx = x;
                cy += lineHeight;
                continue;
            }
            String g = glyph(ch);
            if (g == null) {
                cx += 4;
                continue;
            }
            int w = width(g);
            if (cx + w > W) continue;
            drawPatch(g, cx, cy);
            cx += w;
        }
    }

    /** Message centré à l'écran, comme les questions du menu (M_Drawer). */
    public void drawCenteredMessage(String text) {
        String[] lines = text.split("\n", -1);
        int h = fontHeight();
        int y = 100 - lines.length * h / 2;
        for (String line : lines) {
            drawText(line, 160 - textWidth(line) / 2, y, h);
            y += h;
        }
    }
}

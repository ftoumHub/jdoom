package dev.hellftoum.jdoom.wad;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Image au format "patch" de Doom : colonnes de "posts", pixels en indices de palette.
 * Stockage colonne par colonne ; -1 = transparent.
 */
public record Picture(int width, int height, int leftOffset, int topOffset, short[] pixels) {

    public int at(int x, int y) {
        return pixels[x * height + y];
    }

    /** Pixel, le bord étant prolongé hors de l'image (un sprite coupé au cadre n'est pas rogné). */
    private int atClamped(int x, int y) {
        return pixels[Math.clamp(x, 0, width - 1) * height + Math.clamp(y, 0, height - 1)];
    }

    /**
     * Scale2x (AdvMAME2x, A. Mazzoleni) : image deux fois plus grande dont les contours en escalier
     * sont adoucis, sans flou ni nouvelle couleur — chaque pixel reste un indice de la palette,
     * si bien que la lumière (COLORMAP) s'applique comme avant. Le transparent compte comme une
     * couleur : la silhouette est adoucie elle aussi. Bords prolongés, offsets doublés.
     */
    public Picture scale2x() {
        int w2 = width * 2, h2 = height * 2;
        short[] out = new short[w2 * h2];
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                int e = at(x, y), b = atClamped(x, y - 1), d = atClamped(x - 1, y);
                int f = atClamped(x + 1, y), h = atClamped(x, y + 1);
                int e0 = e, e1 = e, e2 = e, e3 = e;
                if (b != h && d != f) {
                    if (d == b) e0 = d;
                    if (b == f) e1 = f;
                    if (d == h) e2 = d;
                    if (h == f) e3 = f;
                }
                out[(2 * x) * h2 + 2 * y] = (short) e0;           // haut gauche
                out[(2 * x + 1) * h2 + 2 * y] = (short) e1;       // haut droite
                out[(2 * x) * h2 + 2 * y + 1] = (short) e2;       // bas gauche
                out[(2 * x + 1) * h2 + 2 * y + 1] = (short) e3;   // bas droite
            }
        }
        return new Picture(w2, h2, leftOffset * 2, topOffset * 2, out);
    }

    public static Picture decode(ByteBuffer b) {
        int w = b.getShort(0) & 0xFFFF;
        int h = b.getShort(2) & 0xFFFF;
        int left = b.getShort(4);
        int top = b.getShort(6);
        short[] px = new short[w * h];
        Arrays.fill(px, (short) -1);
        for (int x = 0; x < w; x++) {
            int p = b.getInt(8 + x * 4);
            int lastTop = -1;
            while (true) {
                int topDelta = b.get(p) & 0xFF;
                if (topDelta == 0xFF) break;
                // "tall patches" (DeePsea) : un delta <= au précédent est relatif
                int y0 = topDelta <= lastTop ? lastTop + topDelta : topDelta;
                lastTop = y0;
                int len = b.get(p + 1) & 0xFF;
                for (int i = 0; i < len; i++) {
                    int y = y0 + i;
                    if (y < h) px[x * h + y] = (short) (b.get(p + 3 + i) & 0xFF);
                }
                p += len + 4;
            }
        }
        return new Picture(w, h, left, top, px);
    }
}

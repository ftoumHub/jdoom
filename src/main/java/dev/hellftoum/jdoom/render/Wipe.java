package dev.hellftoum.jdoom.render;

import java.util.function.IntSupplier;

/**
 * La transition « fondu » de Doom (f_wipe.c, wipe_Melt) : l'ancienne image coule vers le bas,
 * par colonnes de 2 pixels qui partent chacune avec un petit retard aléatoire, et découvre la
 * nouvelle. Le jeu est suspendu pendant ce temps, comme dans D_Display. En 640×400, colonnes
 * et pas de chute sont doublés : le fondu a la même allure.
 */
public final class Wipe {

    private static final int H = Screen.H, COLS = Screen.W / 2;

    private final int k, pw, ph;
    private final int[] start, end;
    /** Position de chaque colonne, en lignes de l'écran 320×200. */
    private final int[] y = new int[COLS];
    private boolean active;

    public Wipe() {
        this(1);
    }

    public Wipe(int k) {
        this.k = k;
        pw = Screen.W * k;
        ph = Screen.H * k;
        start = new int[pw * ph];
        end = new int[pw * ph];
    }

    /** wipe_StartScreen + wipe_EndScreen + wipe_initMelt ; {@code mRandom} : M_Random. */
    public void begin(int[] startScreen, int[] endScreen, IntSupplier mRandom) {
        System.arraycopy(startScreen, 0, start, 0, start.length);
        System.arraycopy(endScreen, 0, end, 0, end.length);
        y[0] = -(mRandom.getAsInt() % 16);
        for (int i = 1; i < COLS; i++) {
            int r = (mRandom.getAsInt() % 3) - 1;
            y[i] = y[i - 1] + r;
            if (y[i] > 0) y[i] = 0;
            else if (y[i] == -16) y[i] = -15;
        }
        active = true;
    }

    public boolean active() {
        return active;
    }

    /** wipe_doMelt pour {@code tics} tics ; faux quand toutes les colonnes sont tombées. */
    public boolean tick(int tics) {
        if (!active) return false;
        boolean done = true;
        while (tics-- > 0) {
            for (int i = 0; i < COLS; i++) {
                if (y[i] < 0) {
                    y[i]++;
                    done = false;
                } else if (y[i] < H) {
                    int dy = y[i] < 16 ? y[i] + 1 : 8;
                    if (y[i] + dy >= H) dy = H - y[i];
                    y[i] += dy;
                    done = false;
                }
            }
        }
        if (done) active = false;
        return active;
    }

    /** L'image du moment : la nouvelle en haut de chaque colonne, l'ancienne décalée vers le bas. */
    public void draw(int[] fb) {
        for (int i = 0; i < COLS; i++) {
            int top = Math.clamp(y[i], 0, H) * k;
            for (int x = 2 * i * k; x < 2 * (i + 1) * k; x++) {
                for (int row = 0; row < top; row++) fb[row * pw + x] = end[row * pw + x];
                for (int row = top; row < ph; row++) fb[row * pw + x] = start[(row - top) * pw + x];
            }
        }
    }
}

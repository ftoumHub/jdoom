package dev.hellftoum.jdoom.wad;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Scale2x : contours adoucis, aucune nouvelle couleur. */
class PictureTest {

    /** Image à partir de lignes de caractères : '.' transparent, un chiffre = indice de palette. */
    private static Picture of(String... rows) {
        int h = rows.length, w = rows[0].length();
        short[] px = new short[w * h];
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                char c = rows[y].charAt(x);
                px[x * h + y] = (short) (c == '.' ? -1 : c - '0');
            }
        }
        return new Picture(w, h, 1, 2, px);
    }

    @Test
    void une_diagonale_en_escalier_est_adoucie() {
        Picture p = of(
            "1..",
            "11.",
            "111");
        Picture s = p.scale2x();
        assertEquals(6, s.width());
        assertEquals(6, s.height());
        assertEquals(2, s.leftOffset());
        assertEquals(4, s.topOffset());
        // le pixel transparent (1, 0) a sa moitié basse gauche comblée : la marche est coupée en deux
        assertEquals(1, s.at(2, 1));
        assertEquals(-1, s.at(3, 0));
        // l'intérieur ne change pas
        assertEquals(1, s.at(0, 5));
    }

    @Test
    void aucune_couleur_n_est_inventee() {
        Picture p = of(
            "12.3",
            "2213",
            ".331",
            "1.21");
        Set<Integer> before = new HashSet<>(), after = new HashSet<>();
        for (int x = 0; x < p.width(); x++) for (int y = 0; y < p.height(); y++) before.add(p.at(x, y));
        Picture s = p.scale2x().scale2x();
        for (int x = 0; x < s.width(); x++) for (int y = 0; y < s.height(); y++) after.add(s.at(x, y));
        assertTrue(before.containsAll(after), "couleurs : " + after + " ⊄ " + before);
    }

    @Test
    void une_image_unie_reste_unie() {
        Picture s = of("22", "22").scale2x();
        for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) assertEquals(2, s.at(x, y));
    }
}

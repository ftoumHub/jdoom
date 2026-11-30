package dev.hellftoum.jdoom.render;

import dev.hellftoum.jdoom.map.DoomMap;
import dev.hellftoum.jdoom.map.DoomMap.Linedef;
import dev.hellftoum.jdoom.map.DoomMap.Vertex;
import dev.hellftoum.jdoom.map.MapLoader;
import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.Wad;
import dev.hellftoum.jdoom.wad.WadLocator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Rendu BSP sur les cartes de freedoom1.wad ; ignoré si le WAD est absent. */
class BspRendererTest {

    private static Wad wad;
    private static Assets assets;

    @BeforeAll
    static void open() throws Exception {
        Optional<Path> p = WadLocator.find(null);
        assumeTrue(p.isPresent(), "freedoom1.wad absent");
        wad = Wad.open(p.get());
        assets = new Assets(wad);
    }

    @Test
    void vue_de_depart_de_e1m1() {
        DoomMap m = MapLoader.load(wad, "E1M1");
        RenderMap rm = new RenderMap(m, assets);
        BspRenderer r = new BspRenderer(assets);
        DoomMap.Thing s = m.playerStart();
        double z = m.sectorAt(s.x(), s.y()).floor() + 41;
        r.render(rm, new BspRenderer.Camera(s.x(), s.y(), z, Math.toRadians(s.angle())), 0, 0);
        assertEquals(BspRenderer.W, r.closedColumns());
        assertTrue(r.subsectorsVisited < m.subsectors().size(), "le BSP doit élaguer les zones invisibles");
        long colors = Arrays.stream(r.image.getRGB(0, 0, BspRenderer.W, BspRenderer.H, null, 0, BspRenderer.W))
            .distinct().count();
        assertTrue(colors > 100, "couleurs : " + colors);
        assertFalse(rm.world.things.isEmpty());
    }

    @Test
    void en_640x400_la_meme_vue_plus_fine_et_aussi_eclairee() {
        DoomMap m = MapLoader.load(wad, "E1M1");
        RenderMap rm = new RenderMap(m, assets);
        DoomMap.Thing s = m.playerStart();
        BspRenderer.Camera cam = new BspRenderer.Camera(s.x(), s.y(), m.sectorAt(s.x(), s.y()).floor() + 41,
            Math.toRadians(s.angle()));
        BspRenderer lo = new BspRenderer(assets), hi = new BspRenderer(assets, 2);
        lo.render(rm, cam, 0, 0);
        hi.render(rm, cam, 0, 0);
        assertEquals(640, hi.image.getWidth());
        assertEquals(400, hi.image.getHeight());
        assertEquals(640, hi.closedColumns());
        // même lumière : la luminosité moyenne des deux images ne diffère que de quelques pour cent
        double a = meanLuma(lo.image), b = meanLuma(hi.image);
        assertEquals(a, b, a * 0.05, "lumière 320×200 " + a + " / 640×400 " + b);
        // l'interface est agrandie ×2, pixel pour pixel
        lo.drawPatch("STBAR", 0, 168);
        hi.drawPatch("STBAR", 0, 168);
        for (int y = 168; y < 200; y++) {
            for (int x = 0; x < 320; x++) {
                assertEquals(lo.image.getRGB(x, y), hi.image.getRGB(2 * x + 1, 2 * y + 1));
            }
        }
    }

    @Test
    void l_arme_affinee_en_640x400_garde_sa_place_et_ses_couleurs() {
        int[] brut = weapon(2, false), fin = weapon(2, true);
        int differents = 0, poses = 0;
        java.util.Set<Integer> couleurs = new java.util.HashSet<>();
        for (int c : brut) couleurs.add(c);
        for (int i = 0; i < brut.length; i++) {
            if (brut[i] != fin[i]) differents++;
            if (fin[i] != 0) poses++;
            assertTrue(couleurs.contains(fin[i]), "couleur inventée : " + Integer.toHexString(fin[i]));
        }
        assertTrue(differents > 50, "contours adoucis : " + differents + " pixels changent");
        assertTrue(differents < poses / 5, "le dessin reste le même : " + differents + " / " + poses);
        // en 320×200, l'arme est dessinée pixel pour pixel : rien ne change
        assertArrayEquals(weapon(1, false), weapon(1, true));
    }

    /** L'arme seule (pistolet), sur fond noir. */
    private static int[] weapon(int k, boolean smooth) {
        BspRenderer r = new BspRenderer(assets, k);
        r.setSmoothSprites(smooth);
        r.setViewHeight(168);
        java.util.Arrays.fill(r.fb, 0);
        r.drawWeapon("PISGA0", 1, 32, 0);
        return r.fb.clone();
    }

    private static double meanLuma(java.awt.image.BufferedImage img) {
        double sum = 0;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int c = img.getRGB(x, y);
                sum += 0.3 * (c >> 16 & 255) + 0.59 * (c >> 8 & 255) + 0.11 * (c & 255);
            }
        }
        return sum / (img.getWidth() * img.getHeight());
    }

    /** Depuis n'importe quel point de la carte, chaque colonne doit finir fermée par un mur : pas de trou. */
    @Test
    void aucune_colonne_vide_depuis_des_points_aleatoires() {
        BspRenderer r = new BspRenderer(assets);
        for (String name : List.of("E1M1", "E1M4", "E2M2", "E3M4")) {
            DoomMap m = MapLoader.load(wad, name);
            RenderMap rm = new RenderMap(m, assets);
            int[] b = m.bounds();
            Random rnd = new Random(name.hashCode());
            int views = 0;
            while (views < 60) {
                double x = b[0] + rnd.nextDouble() * (b[2] - b[0]);
                double y = b[1] + rnd.nextDouble() * (b[3] - b[1]);
                DoomMap.Sector sec = m.sectorAt(x, y);
                if (sec.ceiling() - sec.floor() < 56 || !inside(m, x, y) || nearLine(m, x, y)) continue;
                views++;
                double angle = rnd.nextDouble() * 2 * Math.PI;
                r.render(rm, new BspRenderer.Camera(x, y, sec.floor() + 41, angle), 0, 0);
                assertEquals(BspRenderer.W, r.closedColumns(),
                    String.format("%s : trou depuis (%.0f, %.0f) angle %.2f", name, x, y, angle));
            }
        }
    }

    @Test
    void ciel_selon_l_episode() {
        assertEquals("SKY1", RenderMap.skyName("E1M5"));
        assertEquals("SKY3", RenderMap.skyName("E3M1"));
        assertEquals("SKY2", RenderMap.skyName("MAP15"));
    }

    @Test
    void les_flats_animes_tournent() {
        List<byte[]> frames = assets.flatFrames("NUKAGE2");
        assertEquals(3, frames.size());
        assertSame(assets.flat("NUKAGE2"), frames.get(0));
        assertSame(assets.flat("NUKAGE3"), frames.get(1));
        assertSame(assets.flat("NUKAGE1"), frames.get(2));
        assertEquals(1, assets.flatFrames("FLOOR4_8").size());
    }

    // ------------------------------------------------------------------ outils

    /** Point réellement dans la carte : le rayon vers +x touche une ligne par son côté intérieur. */
    private static boolean inside(DoomMap m, double px, double py) {
        double best = Double.MAX_VALUE;
        int sector = -1;
        for (Linedef l : m.linedefs()) {
            Vertex a = m.v1(l), c = m.v2(l);
            if ((a.y() > py) == (c.y() > py)) continue;
            double t = (py - a.y()) / (double) (c.y() - a.y());
            double d = a.x() + t * (c.x() - a.x()) - px;
            if (d <= 0 || d >= best) continue;
            best = d;
            double cross = (c.x() - a.x()) * (py - a.y()) - (c.y() - a.y()) * (px - a.x());
            int side = cross < 0 ? l.front() : l.back();
            sector = side == DoomMap.NO_SIDE ? -1 : m.sidedefs().get(side).sector();
        }
        return sector >= 0 && sector == m.sectorIndexAt(px, py);
    }

    private static boolean nearLine(DoomMap m, double x, double y) {
        for (Linedef l : m.linedefs()) {
            Vertex a = m.v1(l), b = m.v2(l);
            double dx = b.x() - a.x(), dy = b.y() - a.y(), len2 = dx * dx + dy * dy;
            double t = Math.clamp(((x - a.x()) * dx + (y - a.y()) * dy) / len2, 0, 1);
            if (Math.hypot(x - a.x() - t * dx, y - a.y() - t * dy) < 16) return true;
        }
        return false;
    }
}

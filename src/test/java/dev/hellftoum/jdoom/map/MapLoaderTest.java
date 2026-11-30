package dev.hellftoum.jdoom.map;

import dev.hellftoum.jdoom.MapExplorer;
import dev.hellftoum.jdoom.map.DoomMap.Linedef;
import dev.hellftoum.jdoom.map.DoomMap.Vertex;
import dev.hellftoum.jdoom.wad.Wad;
import dev.hellftoum.jdoom.wad.WadLocator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Chargement des cartes de freedoom1.wad ; ignoré si le WAD est absent. */
class MapLoaderTest {

    private static Wad wad;

    @BeforeAll
    static void open() throws Exception {
        Optional<Path> p = WadLocator.find(null);
        assumeTrue(p.isPresent(), "freedoom1.wad absent");
        wad = Wad.open(p.get());
    }

    @Test
    void e1m1_a_les_bonnes_dimensions() {
        DoomMap m = MapLoader.load(wad, "E1M1");
        assertEquals(1175, m.linedefs().size());
        assertEquals(1829, m.sidedefs().size());
        assertEquals(1196, m.vertices().size());
        assertEquals(182, m.sectors().size());
        assertEquals(292, m.things().size());
        assertEquals(681, m.nodes().size());
        assertEquals(682, m.subsectors().size());
    }

    @Test
    void les_36_cartes_se_chargent_et_ont_un_depart() {
        List<String> names = wad.mapNames();
        assertEquals(36, names.size());
        for (String n : names) {
            DoomMap m = MapLoader.load(wad, n);
            DoomMap.Thing start = m.playerStart();
            int sector = m.sectorIndexAt(start.x(), start.y());
            assertTrue(sector >= 0 && sector < m.sectors().size(), n);
        }
    }

    @Test
    void le_bsp_trouve_le_meme_secteur_que_la_force_brute() {
        for (String name : List.of("E1M1", "E1M2", "E2M1", "E3M4")) {
            DoomMap m = MapLoader.load(wad, name);
            int[] b = m.bounds();
            Random rng = new Random(name.hashCode());
            int compared = 0, agree = 0;
            for (int i = 0; i < 4000; i++) {
                double x = b[0] + rng.nextDouble() * (b[2] - b[0]);
                double y = b[1] + rng.nextDouble() * (b[3] - b[1]);
                int brute = bruteForceSector(m, x, y);
                if (brute < 0) continue;              // hors de la carte
                compared++;
                if (brute == m.sectorIndexAt(x, y)) agree++;
            }
            assertTrue(compared > 500, name + " : trop peu de points comparés");
            // tolérance pour les astuces de cartographie (secteurs non fermés, auto-référencés)
            assertTrue(agree >= compared * 0.99, name + " : " + agree + "/" + compared);
        }
    }

    /** Rayon vers +x ; la ligne croisée la plus proche donne le secteur selon le côté. */
    private static int bruteForceSector(DoomMap m, double px, double py) {
        double best = Double.MAX_VALUE;
        int sector = -1;
        for (Linedef l : m.linedefs()) {
            Vertex a = m.v1(l), c = m.v2(l);
            if ((a.y() > py) == (c.y() > py)) continue;
            double t = (py - a.y()) / (double) (c.y() - a.y());
            double ix = a.x() + t * (c.x() - a.x());
            double d = ix - px;
            if (d <= 0 || d >= best) continue;
            best = d;
            double cross = (c.x() - a.x()) * (py - a.y()) - (c.y() - a.y()) * (px - a.x());
            boolean front = cross < 0;                // à droite de v1→v2
            int side = front ? l.front() : l.back();
            sector = side == DoomMap.NO_SIDE ? -1 : m.sidedefs().get(side).sector();
        }
        return sector;
    }

    @Test
    void les_portes_fermees_bloquent() {
        MapExplorer ex = new MapExplorer(wad, "E1M1");
        DoomMap m = ex.map;
        Linedef door = m.linedefs().stream()
            .filter(l -> l.twoSided() && l.special() == 1)          // porte manuelle
            .filter(l -> m.backSector(l).ceiling() == m.backSector(l).floor())
            .findFirst().orElseThrow();
        assertTrue(ex.blocks(door));
    }

    @Test
    void le_joueur_reste_dans_la_carte_en_fonçant_dans_les_murs() {
        MapExplorer ex = new MapExplorer(wad, "E1M1");
        Random rng = new Random(5);
        for (int i = 0; i < 300; i++) {
            ex.angle = rng.nextDouble() * 2 * Math.PI;
            ex.move(Math.cos(ex.angle) * 40, Math.sin(ex.angle) * 40);
            for (Linedef l : ex.map.linedefs()) {
                if (l.twoSided()) continue;
                Vertex a = ex.map.v1(l), b = ex.map.v2(l);
                double d = distance(ex.x, ex.y, a.x(), a.y(), b.x(), b.y());
                assertTrue(d >= MapExplorer.RADIUS - 1e-6, "trop près d'un mur : " + d);
            }
        }
    }

    private static double distance(double px, double py, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay, len2 = dx * dx + dy * dy;
        double t = Math.clamp(((px - ax) * dx + (py - ay) * dy) / len2, 0, 1);
        return Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
    }
}

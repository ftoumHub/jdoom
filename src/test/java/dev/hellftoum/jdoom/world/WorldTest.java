package dev.hellftoum.jdoom.world;

import dev.hellftoum.jdoom.MapExplorer;
import dev.hellftoum.jdoom.map.DoomMap;
import dev.hellftoum.jdoom.map.DoomMap.Linedef;
import dev.hellftoum.jdoom.map.DoomMap.Vertex;
import dev.hellftoum.jdoom.wad.Wad;
import dev.hellftoum.jdoom.wad.WadLocator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Mécanismes des cartes, joués comme le ferait un joueur sur E1M1 / E1M2 de Freedoom (sans monstres). */
class WorldTest {

    private static Wad wad;

    @BeforeAll
    static void open() throws Exception {
        Optional<Path> p = WadLocator.find(null);
        assumeTrue(p.isPresent(), "freedoom1.wad absent");
        wad = Wad.open(p.get());
    }

    // ------------------------------------------------------------------ outils

    private static int firstLine(MapExplorer ex, int special) {
        List<Linedef> lines = ex.map.linedefs();
        for (int i = 0; i < lines.size(); i++) if (lines.get(i).special() == special) return i;
        throw new AssertionError("pas de ligne " + special + " dans " + ex.map.name());
    }

    /** Place le joueur devant la ligne (côté avant), à {@code dist} unités, face à elle. */
    private static void standBefore(MapExplorer ex, int line, double dist) {
        DoomMap m = ex.map;
        Linedef l = m.linedefs().get(line);
        Vertex a = m.v1(l), b = m.v2(l);
        double mx = (a.x() + b.x()) / 2.0, my = (a.y() + b.y()) / 2.0;
        double dx = b.x() - a.x(), dy = b.y() - a.y(), len = Math.hypot(dx, dy);
        double nx = dy / len, ny = -dx / len;           // normale du côté avant (à droite de v1→v2)
        double x = mx + nx * dist, y = my + ny * dist;
        ex.teleport(x, y, ex.world.floorUnder(x, y), Math.atan2(-ny, -nx));
    }

    private static void run(MapExplorer ex, double seconds) {
        int tics = (int) Math.round(seconds * 35);
        for (int i = 0; i < tics; i++) ex.step(World.TIC);
    }

    // ------------------------------------------------------------------ portes

    @Test
    void une_porte_s_ouvre_attend_et_se_referme() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        World w = ex.world;
        int line = firstLine(ex, 1);
        int door = w.backSectorOf(line);
        assertEquals(w.floorH[door], w.ceilH[door], "la porte doit être fermée au départ");
        int top = w.lowestCeilingSurrounding(door) - 4;

        standBefore(ex, line, 32);
        w.use();
        run(ex, 2.5);                                     // 2 unités/tic : largement le temps de monter
        assertEquals(top, w.ceilH[door], "porte ouverte");
        assertTrue(w.hasActiveMover(door));
        run(ex, 150 / 35.0 + 3);                          // attente de 150 tics puis fermeture
        assertEquals(w.floorH[door], w.ceilH[door], "porte refermée");
        assertFalse(w.hasActiveMover(door));
    }

    @Test
    void on_ne_passe_qu_une_fois_la_porte_ouverte() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        int line = firstLine(ex, 1);
        int door = ex.world.backSectorOf(line);
        standBefore(ex, line, 24);
        ex.move(Math.cos(ex.angle) * 64, Math.sin(ex.angle) * 64);
        assertNotEquals(door, ex.sectorIndex, "porte fermée : on reste devant");

        ex.world.use();
        run(ex, 2);
        ex.move(Math.cos(ex.angle) * 64, Math.sin(ex.angle) * 64);
        assertEquals(1, ex.world.side(line, ex.x, ex.y), "le joueur a franchi la porte");
    }

    @Test
    void la_porte_se_rouvre_si_le_joueur_est_dessous() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        World w = ex.world;
        int line = firstLine(ex, 1);
        int door = w.backSectorOf(line);
        standBefore(ex, line, 32);
        w.use();
        run(ex, 2);
        ex.move(Math.cos(ex.angle) * 48, Math.sin(ex.angle) * 48);   // sous la porte
        assertEquals(door, ex.sectorIndex);
        run(ex, 15);                                                  // plusieurs cycles
        assertTrue(w.ceilH[door] - ex.z >= Body.HEIGHT, "la porte ne doit jamais écraser le joueur");
    }

    @Test
    void une_porte_bleue_demande_la_cle() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        World w = ex.world;
        int line = firstLine(ex, 26);
        int door = w.backSectorOf(line);
        standBefore(ex, line, 32);
        w.use();
        run(ex, 1);
        assertTrue(w.message.contains("BLEUE"), w.message);
        assertEquals(w.floorH[door], w.ceilH[door]);

        w.keys.add(World.Key.BLUE);
        w.use();
        run(ex, 2.5);
        assertTrue(w.ceilH[door] > w.floorH[door] + 56);
    }

    // ------------------------------------------------------------------ ascenseurs

    @Test
    void un_ascenseur_a_interrupteur_descend_attend_et_remonte() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        World w = ex.world;
        int line = firstLine(ex, 62);
        List<Integer> lifts = w.tagged(line);
        assertFalse(lifts.isEmpty());
        int lift = lifts.getFirst();
        int high = w.floorH[lift];
        int low = Math.min(w.lowestFloorSurrounding(lift), high);
        assertTrue(low < high);

        standBefore(ex, line, 32);
        w.use();
        run(ex, (high - low) / (4.0 * 35) + 0.2);
        assertEquals(low, w.floorH[lift], "en bas");
        run(ex, 3 + (high - low) / (4.0 * 35) + 0.5);
        assertEquals(high, w.floorH[lift], "remonté");
    }

    @Test
    void un_ascenseur_au_passage_se_declenche_en_franchissant_la_ligne() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        World w = ex.world;
        int line = -1;
        // une ligne 88 franchissable
        for (int i = 0; i < ex.map.linedefs().size(); i++) {
            Linedef l = ex.map.linedefs().get(i);
            if (l.special() == 88 && l.twoSided() && !ex.blocks(l)) { line = i; break; }
        }
        assumeTrue(line >= 0, "pas de ligne 88 franchissable");
        int lift = w.tagged(line).getFirst();
        int before = w.floorH[lift];
        standBefore(ex, line, 20);
        ex.move(Math.cos(ex.angle) * 40, Math.sin(ex.angle) * 40);
        run(ex, 0.5);
        assertTrue(w.floorH[lift] < before || w.hasActiveMover(lift), "l'ascenseur doit partir");
    }

    @Test
    void le_joueur_suit_l_ascenseur() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        World w = ex.world;
        int line = firstLine(ex, 62);
        int lift = w.tagged(line).getFirst();
        // le joueur se tient au milieu de l'ascenseur : point du secteur loin de ses bords
        double[] spot = interiorPoint(ex, lift);
        assumeTrue(spot != null, "pas de point intérieur trouvé");
        int high = w.floorH[lift];
        ex.teleport(spot[0], spot[1], high, 0);
        Plats.doPlat(w, line, Plats.Type.DOWN_WAIT_UP_STAY, 0);
        run(ex, 1.5);
        assertEquals(w.floorH[lift], ex.z, 0.01, "le joueur descend avec la plate-forme");
        run(ex, 6);
        assertEquals(high, ex.z, 0.01, "et remonte avec elle");
    }

    private static double[] interiorPoint(MapExplorer ex, int sector) {
        DoomMap m = ex.map;
        int[] b = m.bounds();
        for (int gx = b[0]; gx <= b[2]; gx += 8) {
            for (int gy = b[1]; gy <= b[3]; gy += 8) {
                if (m.sectorIndexAt(gx, gy) != sector) continue;
                if (ex.world.touchedSectors(gx, gy).size() == 1) return new double[]{gx, gy};
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ interrupteurs et sortie

    @Test
    void l_interrupteur_de_sortie_bascule_et_charge_le_niveau_suivant() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        World w = ex.world;
        int line = firstLine(ex, 11);
        int side = ex.map.linedefs().get(line).front();
        String before = w.sideMiddle[side] + w.sideUpper[side] + w.sideLower[side];
        standBefore(ex, line, 32);
        w.use();
        String after = w.sideMiddle[side] + w.sideUpper[side] + w.sideLower[side];
        assertNotEquals(before, after, "texture SW1 → SW2");
        assertTrue(after.contains("SW2"), after);
        assertEquals(World.Exit.NORMAL, w.exit);
        run(ex, 2);
        assertEquals("E1M2", ex.map.name());
    }

    @Test
    void enchainement_des_niveaux() {
        List<String> names = wad.mapNames();
        assertEquals("E1M2", MapExplorer.nextMap("E1M1", false, names));
        assertEquals("E1M9", MapExplorer.nextMap("E1M3", true, names));
        assertEquals("E1M4", MapExplorer.nextMap("E1M9", false, names));
        assertEquals("E2M1", MapExplorer.nextMap("E1M8", false, names));
        assertEquals("E3M7", MapExplorer.nextMap("E3M9", false, names));
    }

    // ------------------------------------------------------------------ téléporteurs (E1M4 ; ceux d'E1M2 sont pour les monstres)

    @Test
    void un_teleporteur_deplace_le_joueur_sur_sa_destination() {
        MapExplorer ex = new MapExplorer(wad, "E1M4", true);
        World w = ex.world;
        int tested = 0;
        for (int line = 0; line < ex.map.linedefs().size(); line++) {
            int sp = ex.map.linedefs().get(line).special();
            if (sp != 97 && sp != 39) continue;
            ex.load("E1M4");
            w = ex.world;
            standBefore(ex, line, 20);
            if (ex.blocks(ex.map.linedefs().get(line))) continue;   // téléporteur réservé aux monstres
            World ww = w;
            // destination : le secteur étiqueté qui contient le repère d'arrivée (objet 14)
            int target = ww.tagged(line).stream()
                .filter(s -> ww.things.stream().anyMatch(t -> t.type == 14 && t.sector == s))
                .findFirst().orElseThrow();
            ex.move(Math.cos(ex.angle) * 40, Math.sin(ex.angle) * 40);
            assertEquals(target, ex.sectorIndex, "ligne " + line + " : arrivée dans le secteur de destination");
            tested++;
        }
        assertTrue(tested > 0, "aucun téléporteur accessible");
    }

    // ------------------------------------------------------------------ lumières, défilement

    @Test
    void les_lumieres_clignotent() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        World w = ex.world;
        int flicker = -1;
        for (int s = 0; s < ex.map.sectors().size(); s++) if (ex.map.sectors().get(s).special() == 1) { flicker = s; break; }
        assertTrue(flicker >= 0);
        List<Integer> seen = new ArrayList<>();
        for (int i = 0; i < 35 * 5; i++) {
            ex.step(World.TIC);
            if (!seen.contains(w.light[flicker])) seen.add(w.light[flicker]);
        }
        assertTrue(seen.size() >= 2, "deux niveaux de lumière au moins : " + seen);
    }

    @Test
    void les_murs_defilants_avancent_d_une_unite_par_tic() {
        MapExplorer ex = new MapExplorer(wad, "E1M2", true);
        int line = firstLine(ex, 48);
        int side = ex.map.linedefs().get(line).front();
        int before = ex.world.sideXOffset[side];
        for (int i = 0; i < 35; i++) ex.world.tick();
        assertEquals(before + 35, ex.world.sideXOffset[side]);
    }

    @Test
    void ramasser_une_cle() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        World w = ex.world;
        World.WorldThing key = w.things.stream().filter(t -> World.keyOf(t.type) != null).findFirst().orElseThrow();
        ex.teleport(key.x, key.y, w.floorH[key.sector], 0);
        ex.step(World.TIC);
        assertFalse(w.keys.isEmpty());
    }
}

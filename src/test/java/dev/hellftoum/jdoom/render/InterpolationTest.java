package dev.hellftoum.jdoom.render;

import dev.hellftoum.jdoom.MapExplorer;
import dev.hellftoum.jdoom.map.DoomMap.Linedef;
import dev.hellftoum.jdoom.play.Mobj;
import dev.hellftoum.jdoom.play.MobjType;
import dev.hellftoum.jdoom.play.Skill;
import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.Wad;
import dev.hellftoum.jdoom.wad.WadLocator;
import dev.hellftoum.jdoom.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Dessin entre deux tics : objets, portes et arme glissent au lieu d'avancer par sauts de 35 Hz. */
class InterpolationTest {

    private static Wad wad;
    private static Assets assets;

    @BeforeAll
    static void open() throws Exception {
        Optional<Path> p = WadLocator.find(null);
        assumeTrue(p.isPresent(), "freedoom1.wad absent");
        wad = Wad.open(p.get());
        assets = new Assets(wad);
    }

    private static void tics(MapExplorer ex, int n) {
        for (int i = 0; i < n; i++) ex.step(World.TIC);
    }

    @Test
    void un_monstre_est_dessine_entre_sa_position_de_debut_et_de_fin_de_tic() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", false, Skill.HARD);
        ex.level.wakeAll();
        Mobj moving = null;
        for (int i = 0; i < 200 && moving == null; i++) {
            tics(ex, 1);
            for (Mobj m : ex.level.mobjs) {
                if (!m.isPlayer && m.has(MobjType.COUNTKILL) && Math.hypot(m.x - m.prevX, m.y - m.prevY) > 1) moving = m;
            }
        }
        assertNotNull(moving, "un monstre réveillé finit par marcher");
        assertEquals(moving.prevX, moving.renderX(0), 1e-9);
        assertEquals(moving.x, moving.renderX(1), 1e-9);
        assertEquals((moving.prevX + moving.x) / 2, moving.renderX(0.5), 1e-9);
        assertEquals((moving.prevY + moving.y) / 2, moving.renderY(0.5), 1e-9);

        // au tic suivant, le départ est l'arrivée du tic précédent
        double x = moving.x, y = moving.y;
        tics(ex, 1);
        assertEquals(x, moving.prevX);
        assertEquals(y, moving.prevY);
    }

    @Test
    void un_saut_de_teleporteur_n_est_pas_interpole() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", false, Skill.HARD);
        Mobj m = ex.level.mobjs.stream().filter(o -> !o.isPlayer).findFirst().orElseThrow();
        m.prevX = m.x - 500;                             // comme arrivé d'un téléporteur pendant le tic
        assertEquals(m.x, m.renderX(0.5));
        assertEquals(m.x, m.renderX(0));
    }

    @Test
    void une_porte_qui_s_ouvre_glisse_entre_deux_tics() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        World w = ex.world;
        List<Linedef> lines = ex.map.linedefs();
        int line = 0;
        while (lines.get(line).special() != 1) line++;
        int door = w.backSectorOf(line);
        Linedef l = lines.get(line);
        var a = ex.map.v1(l);
        var b = ex.map.v2(l);
        double mx = (a.x() + b.x()) / 2.0, my = (a.y() + b.y()) / 2.0;
        double dx = b.x() - a.x(), dy = b.y() - a.y(), len = Math.hypot(dx, dy);
        ex.teleport(mx + dy / len * 32, my - dx / len * 32, ex.z, Math.atan2(dx / len, -dy / len));
        w.use();
        tics(ex, 3);
        int prev = w.prevCeilH[door], now = w.ceilH[door];
        assertTrue(now > prev, "la porte monte : " + prev + " → " + now);

        RenderMap rm = new RenderMap(w, assets);
        rm.interpolate(0);
        assertEquals(prev, rm.ceilH[door], 1e-9);
        rm.interpolate(0.5);
        assertEquals((prev + now) / 2.0, rm.ceilH[door], 1e-9);
        rm.interpolate(1);
        assertEquals(now, rm.ceilH[door], 1e-9);
        assertEquals(w.floorH[door], rm.floorH[door], 1e-9, "le sol de la porte ne bouge pas");
    }

    @Test
    void le_rendu_interpole_les_hauteurs_qu_on_lui_donne() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        RenderMap rm = new RenderMap(ex.world, assets);
        BspRenderer r = new BspRenderer(assets);
        ex.world.prevFloorH[ex.sectorIndex] -= 8;          // un ascenseur qui vient de monter de 8
        r.setTicFraction(0.25);
        r.render(rm, new BspRenderer.Camera(ex.x, ex.y, ex.viewZ(), ex.angle), 0, 0);
        assertEquals(ex.world.floorH[ex.sectorIndex] - 6, rm.floorH[ex.sectorIndex], 1e-9);
        assertEquals(-6, rm.floorLag(ex.sectorIndex), 1e-9, "la vue suit le sol dessiné");
    }
}

package dev.hellftoum.jdoom.play;

import dev.hellftoum.jdoom.MapExplorer;
import dev.hellftoum.jdoom.map.DoomMap;
import dev.hellftoum.jdoom.wad.Wad;
import dev.hellftoum.jdoom.wad.WadLocator;
import dev.hellftoum.jdoom.world.DoomRandom;
import dev.hellftoum.jdoom.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Jalon 0.7 : hasard d'origine, grille des objets, difficultés, âme perdue, combats entre monstres. */
class FidelityTest {

    private static Wad wad;

    @BeforeAll
    static void open() throws Exception {
        Optional<Path> p = WadLocator.find(null);
        assumeTrue(p.isPresent(), "freedoom1.wad absent");
        wad = Wad.open(p.get());
        Info.init();
    }

    private static void tics(MapExplorer ex, int n) {
        for (int i = 0; i < n; i++) ex.step(World.TIC);
    }

    private static Mobj spawnInFront(MapExplorer ex, MobjType type, double dist) {
        return ex.level.spawn(type, ex.x + Math.cos(ex.angle) * dist, ex.y + Math.sin(ex.angle) * dist, Double.NaN);
    }

    // ------------------------------------------------------------------ P_Random

    @Test
    void p_random_suit_la_table_de_m_random_c() {
        DoomRandom r = new DoomRandom();
        assertEquals(8, r.pRandom());
        assertEquals(109, r.pRandom());
        assertEquals(220, r.pRandom());
        assertEquals(8, r.mRandom(), "M_Random a son propre index");
        for (int i = 3; i < 256; i++) r.pRandom();
        assertEquals(0, r.prndIndex, "la table boucle sur 256 valeurs");
        assertEquals(8, r.pRandom());
        r.clear();
        assertEquals(8, r.pRandom());
    }

    @Test
    void deux_parties_identiques_se_deroulent_a_l_identique() {
        MapExplorer a = new MapExplorer(wad, "E1M1"), b = new MapExplorer(wad, "E1M1");
        // le joueur tire en continu : les monstres se réveillent, ripostent, meurent
        a.level.fireHeld = b.level.fireHeld = true;
        for (int i = 0; i < 35 * 15; i++) {
            a.step(World.TIC);
            b.step(World.TIC);
            a.level.fireHeld = b.level.fireHeld = true;
        }
        assertEquals(a.ps.health, b.ps.health);
        assertEquals(a.ps.kills, b.ps.kills);
        assertEquals(a.rng.prndIndex, b.rng.prndIndex);
        assertEquals(a.level.mobjs.size(), b.level.mobjs.size());
        for (int i = 0; i < a.level.mobjs.size(); i++) {
            Mobj ma = a.level.mobjs.get(i), mb = b.level.mobjs.get(i);
            assertEquals(ma.type, mb.type);
            assertEquals(ma.x, mb.x, 0, ma + " / " + mb);
            assertEquals(ma.y, mb.y, 0);
            assertEquals(ma.health, mb.health);
        }
        assertNotEquals(0, a.rng.prndIndex, "le hasard a servi");
    }

    // ------------------------------------------------------------------ grille des objets

    @Test
    void la_grille_des_objets_donne_les_memes_collisions_que_le_parcours_complet() {
        MapExplorer ex = new MapExplorer(wad, "E1M1");
        GameLevel g = ex.level;
        g.fireHeld = true;
        tics(ex, 35 * 10);                            // des monstres ont bougé, d'autres sont morts
        Random rnd = new Random(7);
        int hits = 0;
        for (int k = 0; k < 4000; k++) {
            Mobj near = g.mobjs.get(rnd.nextInt(g.mobjs.size()));
            double x = near.x + rnd.nextGaussian() * 40, y = near.y + rnd.nextGaussian() * 40;
            Mobj expected = null;
            for (Mobj th : g.mobjs) {
                if (th == g.player || th.removed || !th.has(MobjType.SOLID)) continue;
                double block = th.radius + g.player.radius;
                if (Math.abs(th.x - x) < block && Math.abs(th.y - y) < block) { expected = th; break; }
            }
            Mobj found = g.physics.thingAt(g.player, x, y);
            assertEquals(expected == null, found == null, "en " + (int) x + "," + (int) y);
            if (found != null) hits++;
        }
        assertTrue(hits > 100, "collisions trouvées : " + hits);
    }

    @Test
    void la_grille_suit_les_objets_qui_bougent_et_oublie_les_disparus() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        GameLevel g = ex.level;
        Mobj imp = spawnInFront(ex, Info.TROOP, 300);
        imp.angle = ex.angle + Math.PI;
        tics(ex, 35 * 4);                             // il marche vers le joueur
        assertSame(imp, g.physics.thingAt(g.player, imp.x, imp.y), "trouvé à sa nouvelle place");
        g.remove(imp);
        assertNull(g.physics.thingAt(g.player, imp.x, imp.y), "retiré de la grille");
    }

    // ------------------------------------------------------------------ difficultés

    @Test
    void la_difficulte_choisit_les_objets_de_la_carte() {
        int easy = new MapExplorer(wad, "E1M2", false, Skill.EASY).level.totalKills;
        int hard = new MapExplorer(wad, "E1M2", false, Skill.HARD).level.totalKills;
        assertTrue(hard > easy, "ultra-violence " + hard + " > facile " + easy);
    }

    @Test
    void trop_jeune_pour_mourir_divise_les_degats_et_double_les_munitions() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true, Skill.BABY);
        GameLevel g = ex.level;
        g.combat.damage(g.player, null, null, 30);
        assertEquals(85, ex.ps.health);
        int clips = ex.ps.ammo[Weapon.Ammo.CLIP.ordinal()];
        g.spawn(Info.BY_DOOMED_NUM.get(Info.CLIP), ex.x, ex.y, Double.NaN);
        tics(ex, 1);
        assertEquals(clips + 20, ex.ps.ammo[Weapon.Ammo.CLIP.ordinal()]);
    }

    @Test
    void en_cauchemar_les_monstres_sont_rapides() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true, Skill.NIGHTMARE);
        GameLevel g = ex.level;
        Mobj demon = spawnInFront(ex, Info.SERGEANT, 400);
        assertEquals(0, demon.reactionTime, "aucun temps de réaction");
        demon.target = g.player;
        g.setState(demon, Info.SERGEANT.seeState);
        assertEquals(1, demon.tics, "marche du démon : 2 tics divisés par deux");
        Mobj imp = spawnInFront(ex, Info.TROOP, 300);
        Mobj ball = g.combat.spawnMissile(imp, g.player, Info.TROOPSHOT);
        assertEquals(20, Math.hypot(ball.momX, ball.momY), 1e-9);

        MapExplorer normal = new MapExplorer(wad, "E1M1", true, Skill.HARD);
        Mobj d2 = spawnInFront(normal, Info.SERGEANT, 400);
        assertEquals(Info.SERGEANT.reactionTime, d2.reactionTime);
        d2.target = normal.level.player;
        normal.level.setState(d2, Info.SERGEANT.seeState);
        assertEquals(2, d2.tics);
    }

    @Test
    void en_cauchemar_un_monstre_mort_reapparait_a_son_point_de_depart() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true, Skill.NIGHTMARE);
        GameLevel g = ex.level;
        Mobj zombie = spawnInFront(ex, Info.POSSESSED, 160);
        zombie.spawnPoint = new DoomMap.Thing((int) zombie.x, (int) zombie.y, 90, 3004, 7);
        g.combat.damage(zombie, g.player, g.player, 1000);
        tics(ex, 12 * 35);
        assertFalse(zombie.removed, "pas avant 12 secondes");
        for (int i = 0; i < 35 * 300 && !zombie.removed; i++) ex.step(World.TIC);
        assertTrue(zombie.removed, "le cadavre a laissé place au monstre");
        Mobj back = g.mobjs.stream().filter(m -> m.type == Info.POSSESSED && m.health > 0).findFirst().orElseThrow();
        assertEquals(zombie.spawnPoint.x(), back.x, 1e-9);
        assertEquals(zombie.spawnPoint, back.spawnPoint);
        assertTrue(g.mobjs.stream().anyMatch(m -> m.type == Info.TFOG), "éclair de téléportation");
    }

    @Test
    void hors_cauchemar_les_morts_restent_morts() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true, Skill.HARD);
        GameLevel g = ex.level;
        Mobj zombie = spawnInFront(ex, Info.POSSESSED, 160);
        zombie.spawnPoint = new DoomMap.Thing((int) zombie.x, (int) zombie.y, 90, 3004, 7);
        g.combat.damage(zombie, g.player, g.player, 1000);
        tics(ex, 35 * 120);
        assertFalse(zombie.removed);
    }

    // ------------------------------------------------------------------ âme perdue

    @Test
    void l_ame_perdue_fonce_sur_le_joueur_et_le_mord() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        GameLevel g = ex.level;
        Mobj skull = spawnInFront(ex, Info.SKULL, 300);
        skull.z = ex.z + 8;
        skull.angle = ex.angle + Math.PI;
        skull.target = g.player;
        g.setState(skull, Info.SKULL.missileState);
        boolean charged = false;
        for (int i = 0; i < 35 * 3 && ex.ps.health == 100; i++) {
            ex.step(World.TIC);
            if (skull.has(MobjType.SKULLFLY)) charged = true;
        }
        assertTrue(charged, "elle s'élance (SKULLFLY)");
        assertTrue(ex.ps.health < 100, "morsure : " + ex.ps.health);
        assertTrue(ex.ps.health >= 100 - 24, "dégâts 3 × (1..8)");
        assertFalse(skull.has(MobjType.SKULLFLY), "la charge s'arrête à l'impact");
        assertEquals(0, Math.hypot(skull.momX, skull.momY), 1e-9);
    }

    @Test
    void l_ame_perdue_ne_compte_pas_dans_les_monstres_a_tuer() {
        assertFalse(Info.SKULL.has(MobjType.COUNTKILL));
    }

    // ------------------------------------------------------------------ combats entre monstres

    @Test
    void un_monstre_touche_par_un_autre_se_retourne_contre_lui() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        GameLevel g = ex.level;
        Mobj imp = spawnInFront(ex, Info.TROOP, 320);
        Mobj zombie = spawnInFront(ex, Info.POSSESSED, 160);
        zombie.angle = ex.angle;                         // il regarde ailleurs
        g.combat.spawnMissile(imp, g.player, Info.TROOPSHOT);
        tics(ex, 35);
        assertTrue(zombie.health < Info.POSSESSED.health, "la boule de feu a touché le zombie");
        assertSame(imp, zombie.target, "infighting : il vise l'imp");
        assertEquals(100, ex.ps.health, "le zombie a protégé le joueur");
    }

    @Test
    void les_boules_de_feu_d_imp_epargnent_les_autres_imps() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        GameLevel g = ex.level;
        Mobj imp = spawnInFront(ex, Info.TROOP, 320);
        Mobj other = spawnInFront(ex, Info.TROOP, 160);
        g.combat.spawnMissile(imp, g.player, Info.TROOPSHOT);
        tics(ex, 35);
        assertEquals(Info.TROOP.health, other.health, "même espèce : explose sans blesser");
        assertNull(other.target);
    }

    @Test
    void un_monstre_tue_par_un_autre_compte_pour_le_joueur() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        GameLevel g = ex.level;
        Mobj imp = spawnInFront(ex, Info.TROOP, 300);
        Mobj zombie = spawnInFront(ex, Info.POSSESSED, 150);
        g.combat.damage(zombie, imp, imp, 100);
        assertEquals(1, ex.ps.kills);
    }

    @Test
    void les_deux_monstres_finissent_par_se_battre() {
        MapExplorer ex = new MapExplorer(wad, "E1M1", true);
        GameLevel g = ex.level;
        Mobj demon = spawnInFront(ex, Info.SERGEANT, 400);
        Mobj imp = spawnInFront(ex, Info.TROOP, 250);
        g.combat.damage(imp, demon, demon, 1);           // le démon a frappé l'imp
        g.combat.damage(demon, imp, imp, 1);             // et l'imp a riposté
        for (int i = 0; i < 35 * 20 && imp.health > 0 && demon.health > 0; i++) ex.step(World.TIC);
        assertTrue(imp.health <= 0 || demon.health < Info.SERGEANT.health, "ils se sont battus");
        assertEquals(100, ex.ps.health, "sans s'occuper du joueur");
        List<Mobj> corpses = g.mobjs.stream().filter(m -> m.health <= 0 && m.has(MobjType.CORPSE)).toList();
        assertTrue(corpses.isEmpty() || ex.ps.kills == corpses.size());
    }
}

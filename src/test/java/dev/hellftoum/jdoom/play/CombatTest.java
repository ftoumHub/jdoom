package dev.hellftoum.jdoom.play;

import dev.hellftoum.jdoom.MapExplorer;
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

/** Combat, IA, armes et bonus, sur les cartes de freedoom1.wad. */
class CombatTest {

    private static Wad wad;
    private static Assets assets;

    @BeforeAll
    static void open() throws Exception {
        Optional<Path> p = WadLocator.find(null);
        assumeTrue(p.isPresent(), "freedoom1.wad absent");
        wad = Wad.open(p.get());
        assets = new Assets(wad);
        Info.init();
    }

    // ------------------------------------------------------------------ outils

    private static void tics(MapExplorer ex, int n) {
        for (int i = 0; i < n; i++) ex.step(World.TIC);
    }

    /** Niveau vide de monstres, avec le joueur à son départ. */
    private static MapExplorer empty(String map) {
        return new MapExplorer(wad, map, true);
    }

    /** Fait apparaître un monstre à {@code dist} unités devant le joueur. */
    private static Mobj spawnInFront(MapExplorer ex, MobjType type, double dist) {
        GameLevel g = ex.level;
        return g.spawn(type, ex.x + Math.cos(ex.angle) * dist, ex.y + Math.sin(ex.angle) * dist, Double.NaN);
    }

    // ------------------------------------------------------------------ données

    @Test
    void chaque_etat_designe_un_sprite_present_dans_le_wad() {
        for (State st : State.ALL) {
            // Un état de 0 tic n'est jamais affiché (ex. S_LIGHTDONE = SHTG E0, absent de Freedoom)
            if (st.tics == 0) continue;
            boolean ok = assets.sprites.has(st.sprite, st.frame) || assets.hasPicture(st.sprite + st.frame + "0");
            assertTrue(ok, "image manquante pour l'état " + st);
        }
    }

    @Test
    void les_monstres_de_e1m1_sont_places_selon_la_difficulte() {
        MapExplorer ex = new MapExplorer(wad, "E1M1");
        assertTrue(ex.level.totalKills > 10, "monstres : " + ex.level.totalKills);
        assertTrue(ex.level.mobjs.stream().anyMatch(m -> m.type == Info.TROOP));
    }

    // ------------------------------------------------------------------ tir

    @Test
    void le_pistolet_tue_un_zombie_qui_lache_un_chargeur() {
        MapExplorer ex = empty("E1M1");
        GameLevel g = ex.level;
        tics(ex, 35);                                  // l'arme est montée
        Mobj zombie = spawnInFront(ex, Info.POSSESSED, 128);
        int ammo = ex.ps.ammo[Weapon.Ammo.CLIP.ordinal()];
        g.fireHeld = true;
        for (int i = 0; i < 35 * 6 && zombie.health > 0; i++) ex.step(World.TIC);
        g.fireHeld = false;
        assertTrue(zombie.health <= 0, "le zombie doit mourir");
        assertEquals(1, ex.ps.kills);
        assertTrue(ex.ps.ammo[Weapon.Ammo.CLIP.ordinal()] < ammo);
        assertTrue(g.mobjs.stream().anyMatch(m -> m.type.doomedNum == Info.CLIP && m.has(MobjType.DROPPED)),
            "le zombie lâche un chargeur");
    }

    @Test
    void le_bruit_du_tir_reveille_les_monstres_du_meme_secteur() {
        MapExplorer ex = empty("E1M1");
        GameLevel g = ex.level;
        tics(ex, 35);
        // un imp devant le joueur mais qui lui tourne le dos : il ne le voit pas
        Mobj imp = spawnInFront(ex, Info.TROOP, 256);
        imp.angle = ex.angle;
        tics(ex, 20);
        assertNull(imp.target, "il dort encore");
        g.fireHeld = true;
        tics(ex, 10);
        g.fireHeld = false;
        tics(ex, 15);
        assertSame(g.player, imp.target, "il a entendu le tir");
    }

    // ------------------------------------------------------------------ dégâts

    @Test
    void l_armure_verte_absorbe_un_tiers() {
        MapExplorer ex = empty("E1M1");
        ex.ps.armor = 100;
        ex.ps.armorType = 1;
        ex.level.combat.damage(ex.level.player, null, null, 30);
        assertEquals(80, ex.ps.health);
        assertEquals(90, ex.ps.armor);
    }

    @Test
    void une_boule_de_feu_d_imp_blesse_le_joueur() {
        MapExplorer ex = empty("E1M1");
        GameLevel g = ex.level;
        Mobj imp = spawnInFront(ex, Info.TROOP, 200);
        imp.target = g.player;
        g.combat.spawnMissile(imp, g.player, Info.TROOPSHOT);
        tics(ex, 35);
        assertTrue(ex.ps.health < 100, "santé : " + ex.ps.health);
        assertTrue(ex.ps.damageCount > 0 || ex.ps.health < 100);
    }

    @Test
    void un_baril_qui_explose_blesse_ses_voisins() {
        MapExplorer ex = empty("E1M1");
        GameLevel g = ex.level;
        Mobj barrel = spawnInFront(ex, Info.BARREL, 200);
        Mobj zombie = g.spawn(Info.POSSESSED, barrel.x + Math.cos(ex.angle) * 40, barrel.y + Math.sin(ex.angle) * 40, Double.NaN);
        g.combat.damage(barrel, g.player, g.player, 50);
        tics(ex, 35);
        assertTrue(barrel.removed || barrel.health <= 0);
        assertTrue(zombie.health <= 0, "le zombie à 40 unités est tué par le souffle");
    }

    @Test
    void un_monstre_touche_riposte_contre_son_agresseur() {
        MapExplorer ex = empty("E1M1");
        GameLevel g = ex.level;
        Mobj demon = spawnInFront(ex, Info.SERGEANT, 300);
        g.combat.damage(demon, g.player, g.player, 10);
        assertSame(g.player, demon.target);
        assertNotEquals(Info.SERGEANT.spawnState, demon.state.index);
    }

    @Test
    void le_joueur_mort_recommence_le_niveau_avec_le_pistolet() {
        MapExplorer ex = empty("E1M1");
        ex.ps.owned[Weapon.SHOTGUN.ordinal()] = true;
        ex.level.combat.damage(ex.level.player, null, null, 500);
        assertTrue(ex.level.playerDead());
        ex.restartLevel();
        assertEquals(100, ex.ps.health);
        assertFalse(ex.ps.has(Weapon.SHOTGUN));
        assertEquals(Weapon.PISTOL, ex.ps.readyWeapon);
    }

    // ------------------------------------------------------------------ armes et bonus

    @Test
    void ramasser_le_fusil_a_pompe_le_donne_avec_8_cartouches_et_le_sort() {
        MapExplorer ex = empty("E1M1");
        GameLevel g = ex.level;
        tics(ex, 35);
        Mobj gun = g.spawn(Info.BY_DOOMED_NUM.get(2001), ex.x, ex.y, Double.NaN);
        tics(ex, 1);
        assertTrue(ex.ps.has(Weapon.SHOTGUN));
        assertEquals(8, ex.ps.ammo[Weapon.Ammo.SHELL.ordinal()]);
        tics(ex, 70);                                    // descente du pistolet, montée du fusil
        assertEquals(Weapon.SHOTGUN, ex.ps.readyWeapon);
        assertTrue(ex.ps.message.contains("FUSIL"), ex.ps.message);
    }

    @Test
    void changer_d_arme_baisse_puis_leve() {
        MapExplorer ex = empty("E1M1");
        GameLevel g = ex.level;
        tics(ex, 35);
        g.wantedWeapon = Weapon.FIST;
        tics(ex, 3);
        assertTrue(ex.ps.sy > PlayerState.WEAPON_TOP, "l'arme descend");
        tics(ex, 60);
        assertEquals(Weapon.FIST, ex.ps.readyWeapon);
        assertEquals(PlayerState.WEAPON_TOP, ex.ps.sy, 1e-9);
    }

    @Test
    void sans_munitions_on_passe_au_poing() {
        MapExplorer ex = empty("E1M1");
        GameLevel g = ex.level;
        tics(ex, 35);
        ex.ps.ammo[Weapon.Ammo.CLIP.ordinal()] = 1;
        g.fireHeld = true;
        tics(ex, 80);
        g.fireHeld = false;
        tics(ex, 40);
        assertEquals(Weapon.FIST, ex.ps.readyWeapon);
    }

    @Test
    void le_medikit_soigne_et_colore_l_ecran_en_jaune() {
        MapExplorer ex = empty("E1M1");
        GameLevel g = ex.level;
        ex.ps.health = 50;
        Mobj kit = g.spawn(Info.BY_DOOMED_NUM.get(2012), ex.x, ex.y, Double.NaN);
        tics(ex, 1);
        assertEquals(75, ex.ps.health);
        assertTrue(ex.ps.bonusCount > 0);
        assertTrue(kit.removed);
    }

    // ------------------------------------------------------------------ IA et boss

    @Test
    void un_imp_qui_voit_le_joueur_le_poursuit_et_l_attaque() {
        MapExplorer ex = empty("E1M1");
        GameLevel g = ex.level;
        Mobj imp = spawnInFront(ex, Info.TROOP, 400);
        imp.angle = ex.angle + Math.PI;                   // tourné vers le joueur
        tics(ex, 35 * 8);
        assertSame(g.player, imp.target);
        assertTrue(ex.ps.health < 100, "l'imp doit avoir touché le joueur : " + ex.ps.health);
    }

    @Test
    void la_mort_des_barons_ouvre_la_fin_de_e1m8() {
        MapExplorer ex = new MapExplorer(wad, "E1M8");
        GameLevel g = ex.level;
        World w = ex.world;
        List<Mobj> barons = g.mobjs.stream().filter(m -> m.type == Info.BRUISER).toList();
        assumeTrue(!barons.isEmpty(), "pas de baron dans cette version d'E1M8");
        int sector = -1;
        for (int s = 0; s < w.tag.length; s++) if (w.tag[s] == 666) sector = s;
        assertTrue(sector >= 0, "secteur 666 attendu");
        int floor = w.floorH[sector];
        for (Mobj b : barons) g.combat.damage(b, g.player, g.player, 5000);
        tics(ex, 35 * 5);
        assertTrue(w.floorH[sector] < floor || w.hasActiveMover(sector), "le sol 666 doit descendre");
    }

    @Test
    void la_table_de_sprites_rotation_couvre_les_monstres() {
        for (MobjType t : List.of(Info.POSSESSED, Info.SHOTGUY, Info.TROOP, Info.SERGEANT, Info.HEAD, Info.BRUISER, Info.SKULL)) {
            State s = State.get(t.seeState);
            for (int rot = 0; rot < 8; rot++) assertNotNull(assets.sprites.get(s.sprite, s.frame, rot), t + " rotation " + rot);
        }
    }
}

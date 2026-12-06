package dev.hellftoum.jdoom;

import dev.hellftoum.jdoom.play.Skill;
import dev.hellftoum.jdoom.play.Weapon;
import dev.hellftoum.jdoom.render.Screen;
import dev.hellftoum.jdoom.ui.Pars;
import dev.hellftoum.jdoom.ui.Settings;
import dev.hellftoum.jdoom.ui.Texts;
import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.Wad;
import dev.hellftoum.jdoom.wad.WadLocator;
import dev.hellftoum.jdoom.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Jalon 0.8 : une partie complète se joue au clavier, de l'écran titre à la fin d'épisode. */
class DoomGameTest {

    private static Wad wad;
    private static Assets assets;

    @BeforeAll
    static void open() throws Exception {
        Optional<Path> p = WadLocator.find(null);
        assumeTrue(p.isPresent(), "freedoom1.wad absent");
        wad = Wad.open(p.get());
        assets = new Assets(wad);
    }

    private final Input in = new Input();
    private boolean quit;
    @TempDir
    Path saves;

    /** Faux : les tests tournent en 320×200, plus rapide ; vrai : le réglage par défaut (640×400). */
    private boolean defaultResolution;

    private DoomGame game() {
        Settings s = new Settings();
        if (!defaultResolution) s.hiRes = false;
        DoomGame g = new DoomGame(wad, assets, s, false, true, () -> quit = true);
        g.setSaveDirectory(saves);
        return g;
    }

    private void type(DoomGame g, String text) {
        for (char c : text.toCharArray()) in.type(c);
        tics(g, 1);
    }

    private void tics(DoomGame g, int n) {
        for (int i = 0; i < n; i++) g.step(World.TIC, in);
    }

    /** Une touche, puis assez de tics pour qu'elle soit prise en compte et que l'éventuel fondu finisse. */
    private void key(DoomGame g, int code) {
        in.tap(code);
        tics(g, 1);
        waitWipe(g);
    }

    private void waitWipe(DoomGame g) {
        for (int i = 0; i < 200; i++) g.step(World.TIC, in);
    }

    private DoomGame inE1M1() {
        DoomGame g = game();
        key(g, KeyEvent.VK_ESCAPE);           // menu
        key(g, KeyEvent.VK_ENTER);            // nouvelle partie
        key(g, KeyEvent.VK_ENTER);            // épisode 1
        key(g, KeyEvent.VK_ENTER);            // « Fais-moi mal », choisi par défaut
        return g;
    }

    // ------------------------------------------------------------------ écran titre et menu

    @Test
    void le_jeu_commence_sur_l_ecran_titre() {
        DoomGame g = game();
        tics(g, 1);
        assertEquals(DoomGame.State.DEMOSCREEN, g.state);
        assertFalse(g.menu.active());
        long colors = java.util.Arrays.stream(g.screen.fb).distinct().count();
        assertTrue(colors > 20, "TITLEPIC affiché : " + colors + " couleurs");
        assertFalse(g.grabMouse(), "pas de capture de la souris sur l'écran titre");
    }

    @Test
    void n_importe_quelle_touche_ouvre_le_menu_sur_l_ecran_titre() {
        DoomGame g = game();
        key(g, KeyEvent.VK_A);
        assertTrue(g.menu.active());
    }

    @Test
    void nouvelle_partie_par_le_menu() {
        DoomGame g = inE1M1();
        assertEquals(DoomGame.State.LEVEL, g.state);
        assertFalse(g.menu.active());
        assertEquals("E1M1", g.ex.map.name());
        assertEquals(Skill.MEDIUM, g.ex.skill);
        assertTrue(g.grabMouse(), "souris capturée en jeu");
    }

    @Test
    void choisir_l_episode_3_et_ultra_violence() {
        DoomGame g = game();
        key(g, KeyEvent.VK_ESCAPE);
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_DOWN);
        key(g, KeyEvent.VK_DOWN);
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_DOWN);
        key(g, KeyEvent.VK_ENTER);
        assertEquals("E3M1", g.ex.map.name());
        assertEquals(Skill.HARD, g.ex.skill);
    }

    @Test
    void le_cauchemar_demande_confirmation() {
        DoomGame g = game();
        key(g, KeyEvent.VK_ESCAPE);
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_N);                 // raccourci : « Nightmare »
        key(g, KeyEvent.VK_ENTER);
        assertTrue(g.menu.showingMessage());
        key(g, KeyEvent.VK_N);                 // non
        assertNull(g.ex);
        key(g, KeyEvent.VK_ESCAPE);
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_N);
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_Y);                 // oui
        assertNotNull(g.ex);
        assertEquals(Skill.NIGHTMARE, g.ex.skill);
    }

    @Test
    void le_menu_met_le_jeu_en_pause() {
        DoomGame g = inE1M1();
        int t = g.ex.level.levelTime;
        tics(g, 10);
        assertTrue(g.ex.level.levelTime > t);
        key(g, KeyEvent.VK_ESCAPE);
        assertTrue(g.menu.active());
        assertFalse(g.grabMouse(), "souris relâchée dans le menu");
        t = g.ex.level.levelTime;
        tics(g, 35);
        assertEquals(t, g.ex.level.levelTime);
        key(g, KeyEvent.VK_ESCAPE);
        tics(g, 10);
        assertTrue(g.ex.level.levelTime > t);
    }

    @Test
    void la_touche_pause() {
        DoomGame g = inE1M1();
        key(g, KeyEvent.VK_PAUSE);
        assertTrue(g.paused);
        int t = g.ex.level.levelTime;
        tics(g, 35);
        assertEquals(t, g.ex.level.levelTime);
        key(g, KeyEvent.VK_P);
        assertFalse(g.paused);
    }

    @Test
    void une_touche_tapee_dans_le_menu_n_agit_pas_en_jeu() {
        DoomGame g = inE1M1();
        tics(g, 40);                           // l'arme est levée
        g.ex.ps.owned[Weapon.FIST.ordinal()] = true;
        key(g, KeyEvent.VK_ESCAPE);
        key(g, KeyEvent.VK_1);                 // dans le menu
        key(g, KeyEvent.VK_ESCAPE);
        tics(g, 70);
        assertEquals(Weapon.PISTOL, g.ex.ps.readyWeapon);
    }

    @Test
    void arreter_la_partie_ramene_a_l_ecran_titre() {
        DoomGame g = inE1M1();
        key(g, KeyEvent.VK_ESCAPE);
        key(g, KeyEvent.VK_O);                 // options
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_E);                 // « fin de partie »
        key(g, KeyEvent.VK_ENTER);
        assertTrue(g.menu.showingMessage());
        key(g, KeyEvent.VK_Y);
        assertEquals(DoomGame.State.DEMOSCREEN, g.state);
        assertNull(g.ex);
    }

    @Test
    void quitter_demande_confirmation_puis_ferme() {
        DoomGame g = game();
        key(g, KeyEvent.VK_ESCAPE);
        key(g, KeyEvent.VK_Q);
        key(g, KeyEvent.VK_ENTER);
        assertTrue(g.menu.showingMessage());
        key(g, KeyEvent.VK_Y);
        tics(g, 60);
        assertTrue(quit);
    }

    @Test
    void la_sensibilite_de_la_souris_se_regle_dans_les_options() {
        DoomGame g = inE1M1();
        double before = g.ex.mouseTurnScale;
        key(g, KeyEvent.VK_ESCAPE);
        key(g, KeyEvent.VK_O);
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_DOWN);
        key(g, KeyEvent.VK_DOWN);
        key(g, KeyEvent.VK_DOWN);              // « sensibilité »
        key(g, KeyEvent.VK_RIGHT);
        key(g, KeyEvent.VK_RIGHT);
        assertTrue(g.ex.mouseTurnScale > before);
    }

    @Test
    void la_partie_est_en_640x400_par_defaut_et_f5_passe_en_320x200() {
        defaultResolution = true;
        DoomGame g = inE1M1();
        assertEquals(640, g.step(World.TIC, in).getWidth());
        key(g, KeyEvent.VK_F5);
        assertEquals(320, g.step(World.TIC, in).getWidth());
        assertEquals(DoomGame.State.LEVEL, g.state, "on reste en jeu");
        key(g, KeyEvent.VK_ESCAPE);
        key(g, KeyEvent.VK_O);
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_G);                 // « détail graphique »
        key(g, KeyEvent.VK_ENTER);
        assertEquals(640, g.screen.pw);
    }

    @Test
    void les_reglages_sont_relus(@TempDir Path dir) {
        Path f = dir.resolve("jdoom.cfg");
        Settings s = Settings.load(f);
        s.mouseSensitivity = 8;
        s.sfxVolume = 3;
        s.showMessages = false;
        s.hiRes = false;
        s.smoothSprites = false;
        s.save();
        Settings r = Settings.load(f);
        assertEquals(8, r.mouseSensitivity);
        assertEquals(3, r.sfxVolume);
        assertFalse(r.showMessages);
        assertFalse(r.hiRes);
        assertFalse(r.smoothSprites);
        assertTrue(Settings.load(dir.resolve("absent.cfg")).smoothSprites, "sprites affinés par défaut");
        assertTrue(Settings.load(dir.resolve("absent.cfg")).hiRes, "640×400 par défaut");
        assertEquals(5, Settings.load(dir.resolve("absent.cfg")).mouseSensitivity);
    }

    // ------------------------------------------------------------------ charger, sauvegarder

    @Test
    void sauvegarder_par_le_menu_puis_recharger_depuis_l_ecran_titre() {
        DoomGame g = inE1M1();
        tics(g, 35 * 2);
        g.ex.ps.ammo[Weapon.Ammo.CLIP.ordinal()] = 123;
        double x = g.ex.x, y = g.ex.y;
        int time = g.ex.level.levelTime;
        key(g, KeyEvent.VK_ESCAPE);
        key(g, KeyEvent.VK_S);                 // « sauvegarder »
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_DOWN);              // deuxième emplacement
        key(g, KeyEvent.VK_ENTER);
        assertTrue(g.menu.editing());
        type(g, "debut e1m1");
        key(g, KeyEvent.VK_ENTER);
        assertFalse(g.menu.active());
        assertEquals("DEBUT E1M1", SaveGame.describe(SaveGame.slotFile(saves, 1)));

        tics(g, 35 * 3);                       // on continue, puis on abandonne la partie
        g.ex.ps.ammo[Weapon.Ammo.CLIP.ordinal()] = 5;
        g.endGame();
        tics(g, 5);
        key(g, KeyEvent.VK_ESCAPE);
        key(g, KeyEvent.VK_L);                 // « charger »
        key(g, KeyEvent.VK_ENTER);
        assertEquals("DEBUT E1M1", g.menu.slotString(1));
        assertEquals(Texts.EMPTYSTRING, g.menu.slotString(0));
        key(g, KeyEvent.VK_ENTER);             // emplacement vide : rien
        assertNull(g.ex);
        key(g, KeyEvent.VK_DOWN);
        key(g, KeyEvent.VK_ENTER);
        assertEquals(DoomGame.State.LEVEL, g.state);
        assertEquals("E1M1", g.ex.map.name());
        assertEquals(123, g.ex.ps.ammo[Weapon.Ammo.CLIP.ordinal()]);
        assertEquals(x, g.ex.x, 1e-9);
        assertEquals(y, g.ex.y, 1e-9);
        assertTrue(g.ex.level.levelTime >= time);
    }

    @Test
    void echap_annule_la_saisie_du_nom() {
        DoomGame g = inE1M1();
        key(g, KeyEvent.VK_F2);
        key(g, KeyEvent.VK_ENTER);
        type(g, "abc");
        key(g, KeyEvent.VK_BACK_SPACE);
        assertEquals("AB", g.menu.slotString(0));
        key(g, KeyEvent.VK_ESCAPE);
        assertFalse(g.menu.editing());
        assertEquals(Texts.EMPTYSTRING, g.menu.slotString(0));
        assertNull(SaveGame.describe(SaveGame.slotFile(saves, 0)));
    }

    @Test
    void sauvegarde_et_chargement_rapides() {
        DoomGame g = inE1M1();
        key(g, KeyEvent.VK_F9);
        assertTrue(g.menu.showingMessage(), "pas encore d'emplacement rapide");
        key(g, KeyEvent.VK_SPACE);
        key(g, KeyEvent.VK_F6);                // premier F6 : choisir l'emplacement
        assertTrue(g.menu.active());
        key(g, KeyEvent.VK_ENTER);
        type(g, "rapide");
        key(g, KeyEvent.VK_ENTER);
        assertEquals(0, g.menu.quickSaveSlot());
        int health = g.ex.ps.health;
        g.ex.ps.health = 7;
        key(g, KeyEvent.VK_F9);
        assertTrue(g.menu.showingMessage());
        key(g, KeyEvent.VK_Y);
        assertEquals(health, g.ex.ps.health, "rechargée");
        key(g, KeyEvent.VK_F6);                // F6 suivants : confirmation puis écrasement
        assertTrue(g.menu.showingMessage());
        key(g, KeyEvent.VK_Y);
        assertEquals("RAPIDE", SaveGame.describe(SaveGame.slotFile(saves, 0)));
    }

    @Test
    void on_ne_sauvegarde_pas_sans_partie() {
        DoomGame g = game();
        key(g, KeyEvent.VK_ESCAPE);
        key(g, KeyEvent.VK_S);
        key(g, KeyEvent.VK_ENTER);
        assertTrue(g.menu.showingMessage());
        assertFalse(g.menu.editing());
    }

    @Test
    void une_sauvegarde_illisible_affiche_un_message() throws Exception {
        java.nio.file.Files.writeString(SaveGame.slotFile(saves, 0), "pas une sauvegarde");
        java.nio.file.Files.createDirectories(saves);
        // une vraie en-tête d'une autre version
        try (var out = new java.io.DataOutputStream(java.nio.file.Files.newOutputStream(SaveGame.slotFile(saves, 0)))) {
            out.writeUTF(SaveGame.MAGIC);
            out.writeUTF("0.1.0");
            out.writeUTF("ANCIENNE");
            out.writeUTF("E1M1");
        }
        DoomGame g = game();
        key(g, KeyEvent.VK_F3);
        key(g, KeyEvent.VK_ENTER);
        assertTrue(g.menu.showingMessage());
        assertNull(g.ex);
    }

    // ------------------------------------------------------------------ fin de niveau, fin d'épisode

    @Test
    void la_sortie_mene_a_l_ecran_de_fin_puis_au_niveau_suivant() {
        DoomGame g = inE1M1();
        g.ex.ps.owned[Weapon.SHOTGUN.ordinal()] = true;
        g.ex.world.exit = World.Exit.NORMAL;
        tics(g, 1);
        assertEquals(DoomGame.State.INTERMISSION, g.state);
        assertFalse(g.grabMouse());
        waitWipe(g);
        key(g, KeyEvent.VK_SPACE);             // compte d'un coup
        key(g, KeyEvent.VK_SPACE);             // carte de l'épisode
        key(g, KeyEvent.VK_SPACE);             // niveau suivant
        assertEquals(DoomGame.State.LEVEL, g.state);
        assertEquals("E1M2", g.ex.map.name());
        assertTrue(g.ex.ps.has(Weapon.SHOTGUN), "on garde ses armes");
    }

    @Test
    void l_ecran_de_fin_attend_le_joueur_une_fois_les_comptes_faits() {
        DoomGame g = inE1M1();
        g.ex.world.exit = World.Exit.NORMAL;
        tics(g, 35 * 30);                      // les comptes sont finis depuis longtemps
        assertEquals(DoomGame.State.INTERMISSION, g.state);
        key(g, KeyEvent.VK_SPACE);
        tics(g, 35 * 5);                       // la carte s'affiche 4 s puis on repart
        assertEquals(DoomGame.State.LEVEL, g.state);
    }

    @Test
    void la_sortie_secrete_mene_a_e1m9_puis_a_e1m4() {
        DoomGame g = game();
        g.startGame("E1M3", Skill.MEDIUM);
        waitWipe(g);
        g.ex.world.exit = World.Exit.SECRET;
        tics(g, 1);
        waitWipe(g);
        for (int i = 0; i < 3; i++) key(g, KeyEvent.VK_SPACE);
        assertEquals("E1M9", g.ex.map.name());
        g.ex.world.exit = World.Exit.NORMAL;
        tics(g, 1);
        waitWipe(g);
        for (int i = 0; i < 3; i++) key(g, KeyEvent.VK_SPACE);
        assertEquals("E1M4", g.ex.map.name());
    }

    @Test
    void apres_e1m8_le_texte_de_fin_puis_l_image() {
        DoomGame g = game();
        g.startGame("E1M8", Skill.MEDIUM);
        waitWipe(g);
        g.ex.world.exit = World.Exit.NORMAL;
        tics(g, 1);
        assertEquals(DoomGame.State.FINALE, g.state, "pas d'écran de statistiques après ExM8");
        tics(g, 35 * 25 + Texts.E1TEXT.length() * 3);
        long colors = java.util.Arrays.stream(g.screen.fb).distinct().count();
        assertTrue(colors > 20, "image de fin affichée");
        key(g, KeyEvent.VK_ESCAPE);
        assertTrue(g.menu.active(), "le menu reste accessible");
    }

    // ------------------------------------------------------------------ musique (0.10)

    /** Enregistre les demandes faites à la musique, avec la règle de S_ChangeMusic. */
    static final class MusicLog implements Music {
        String playing;
        boolean loop, paused;
        int volume = -1;
        final java.util.List<String> started = new java.util.ArrayList<>();

        @Override
        public void change(String lump, boolean loop) {
            if (lump == null || lump.equals(playing)) return;
            playing = lump;
            this.loop = loop;
            started.add(lump);
        }

        @Override
        public void pause(boolean p) {
            paused = p;
        }

        @Override
        public void setVolume(int v) {
            volume = v;
        }
    }

    private MusicLog music(DoomGame g) {
        MusicLog m = new MusicLog();
        g.setMusic(m);
        return m;
    }

    @Test
    void chaque_ecran_a_sa_musique() {
        DoomGame g = game();
        MusicLog m = music(g);
        tics(g, 1);
        assertEquals("D_INTRO", m.playing);
        assertFalse(m.loop, "le thème du titre ne se joue qu'une fois");
        tics(g, 35 * 15);                      // TITLEPIC, CREDIT, TITLEPIC : pas relancé
        assertEquals(java.util.List.of("D_INTRO"), m.started);

        key(g, KeyEvent.VK_ESCAPE);
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_ENTER);
        assertEquals("D_E1M1", m.playing);
        assertTrue(m.loop);

        g.ex.world.exit = World.Exit.NORMAL;
        tics(g, 1);
        assertEquals("D_INTER", m.playing, "fin de niveau");
        assertTrue(m.loop);
        waitWipe(g);
        for (int i = 0; i < 3; i++) key(g, KeyEvent.VK_SPACE);
        assertEquals("E1M2", g.ex.map.name());
        assertEquals("D_E1M2", m.playing);

        g.endGame();
        tics(g, 1);
        assertEquals("D_INTRO", m.playing, "retour au titre");
        assertEquals(java.util.List.of("D_INTRO", "D_E1M1", "D_INTER", "D_E1M2", "D_INTRO"), m.started);
    }

    @Test
    void mourir_ou_recharger_sur_la_meme_carte_ne_relance_pas_la_musique() {
        DoomGame g = inE1M1();
        MusicLog m = music(g);
        tics(g, 1);
        g.ex.restartLevel();                    // Espace après la mort
        tics(g, 5);
        assertEquals(java.util.List.of("D_E1M1"), m.started);
    }

    @Test
    void la_pause_arrete_la_musique_mais_pas_le_menu() {
        DoomGame g = inE1M1();
        MusicLog m = music(g);
        key(g, KeyEvent.VK_P);
        assertTrue(m.paused);
        key(g, KeyEvent.VK_P);
        assertFalse(m.paused);
        key(g, KeyEvent.VK_ESCAPE);
        assertTrue(g.menu.active());
        assertFalse(m.paused, "la musique continue sous le menu, comme dans Doom");
    }

    @Test
    void la_fin_de_l_episode_3_joue_victor_puis_le_lapin() {
        DoomGame g = game();
        MusicLog m = music(g);
        g.startGame("E3M8", Skill.MEDIUM);
        waitWipe(g);
        assertEquals("D_E3M8", m.playing);
        g.ex.world.exit = World.Exit.NORMAL;
        tics(g, 1);
        assertEquals("D_VICTOR", m.playing);
        assertTrue(m.loop);
        tics(g, 35 * 10 + Texts.episodeEnd(3).length() * 3);
        assertEquals("D_BUNNY", m.playing, "le lapin défile");
        assertFalse(m.loop);
    }

    @Test
    void l_episode_4_joue_les_morceaux_de_freedoom() {
        DoomGame g = game();
        MusicLog m = music(g);
        g.startGame("E4M2", Skill.MEDIUM);
        tics(g, 1);
        assertEquals("D_E4M2", m.playing);
        assertEquals("D_E3M2", Music.levelLump("E4M2", lump -> false), "sans D_E4M2 : spmus de Doom");
        assertEquals("D_E1M9", Music.levelLump("E4M9", lump -> false));
        assertNull(Music.levelLump("MAP01", lump -> true));
    }

    @Test
    void le_volume_de_la_musique_se_regle_dans_le_menu() {
        DoomGame g = game();
        MusicLog m = music(g);
        assertEquals(8, m.volume, "8 par défaut, comme Doom");
        key(g, KeyEvent.VK_ESCAPE);
        key(g, KeyEvent.VK_O);                 // options (la lettre choisit, Entrée valide)
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_S);                 // volume du son
        key(g, KeyEvent.VK_ENTER);
        key(g, KeyEvent.VK_M);                 // musique
        key(g, KeyEvent.VK_RIGHT);
        key(g, KeyEvent.VK_RIGHT);
        assertEquals(10, m.volume);
        key(g, KeyEvent.VK_LEFT);
        assertEquals(9, m.volume);
    }

    // ------------------------------------------------------------------ affichage (0.11)

    /** La partie vue de l'intérieur : tout ce que le dessin n'a pas le droit de changer. */
    private static String situation(DoomGame g) {
        StringBuilder sb = new StringBuilder();
        var ex = g.ex;
        sb.append(ex.level.levelTime).append(" rng=").append(ex.rng.prndIndex)
            .append(" pos=").append(ex.x).append(',').append(ex.y).append(',').append(ex.angle)
            .append(" vie=").append(ex.ps.health).append(" tués=").append(ex.ps.kills).append('\n');
        for (var m : ex.level.mobjs) sb.append(m).append(' ').append(m.z).append(" pv=").append(m.health).append('\n');
        return sb.append(java.util.Arrays.toString(ex.world.floorH)).append(java.util.Arrays.toString(ex.world.ceilH)).toString();
    }

    @Test
    void l_interpolation_ne_change_que_l_image_pas_la_partie() {
        DoomGame[] games = new DoomGame[2];
        Input[] inputs = {new Input(), new Input()};
        for (int i = 0; i < 2; i++) {
            Settings s = new Settings();
            s.hiRes = false;
            s.interpolate = i == 0;
            games[i] = new DoomGame(wad, assets, s, false, false, () -> { });
            games[i].startGame("E1M1", Skill.HARD);
        }
        boolean differ = false;
        double[] steps = {1 / 70.0, 1 / 60.0, 1 / 144.0, 0.021};  // cadences d'écran variées
        for (int f = 0; f < 35 * 20; f++) {
            int[][] img = new int[2][];
            for (int i = 0; i < 2; i++) {
                inputs[i].setMouseFire(true);
                inputs[i].addMouseDx(3);
                if (f == 70) games[i].ex.level.wakeAll();
                var bi = games[i].step(steps[f % steps.length], inputs[i]);
                img[i] = bi.getRGB(0, 0, bi.getWidth(), bi.getHeight(), null, 0, bi.getWidth());
            }
            if (!java.util.Arrays.equals(img[0], img[1])) differ = true;
        }
        assertEquals(situation(games[1]), situation(games[0]), "même partie tic pour tic");
        assertTrue(games[0].ex.level.levelTime > 35 * 5);
        assertTrue(differ, "les images intermédiaires montrent les objets en chemin");
    }

    @Test
    void f12_change_la_correction_gamma() {
        DoomGame g = inE1M1();
        try {
            int before = assets.shade[0][0][100];
            key(g, KeyEvent.VK_F12);
            assertEquals(1, g.settings().gamma);
            assertEquals(1, assets.gamma());
            assertNotEquals(before, assets.shade[0][0][100], "les couleurs changent");
            for (int i = 0; i < 4; i++) key(g, KeyEvent.VK_F12);
            assertEquals(0, g.settings().gamma, "après le niveau 4, retour à 0");
            assertEquals(before, assets.shade[0][0][100]);
        } finally {
            assets.setGamma(0);
        }
    }

    @Test
    void les_tables_gamma_sont_celles_de_doom() {
        // gammatable de v_video.c : début de la ligne du niveau 1, premier élément de chaque ligne
        int[] g1 = {2, 4, 5, 7, 8, 10, 11, 12, 14, 15, 16, 18, 19, 20, 21, 23};
        for (int i = 0; i < g1.length; i++) assertEquals(g1[i], Assets.gammaCorrect(1, i), "niveau 1, " + i);
        int[] first = {1, 2, 4, 8, 16};
        for (int level = 0; level < Assets.GAMMA_LEVELS; level++) {
            assertEquals(first[level], Assets.gammaCorrect(level, 0), "niveau " + level);
            assertEquals(255, Assets.gammaCorrect(level, 255));
            for (int i = 1; i < 256; i++) assertTrue(Assets.gammaCorrect(level, i) >= Assets.gammaCorrect(level, i - 1));
        }
        for (int i = 0; i < 128; i++) assertEquals(i + 1, Assets.gammaCorrect(0, i), "niveau 0 : un cran plus clair dans le sombre");
        assertEquals(128, Assets.gammaCorrect(0, 128));
    }

    // ------------------------------------------------------------------ textes et données

    @Test
    void les_textes_tiennent_a_l_ecran() {
        Screen s = new Screen(assets);
        for (int e = 1; e <= 4; e++) {
            String[] lines = Texts.episodeEnd(e).split("\n", -1);
            assertTrue(10 + (lines.length - 1) * 11 + s.fontHeight() <= Screen.H, "épisode " + e + " : " + lines.length + " lignes");
            for (String l : lines) assertTrue(10 + s.textWidth(l) <= Screen.W, "trop long : " + l + " (" + s.textWidth(l) + ")");
        }
        for (String m : new String[]{Texts.NIGHTMARE, Texts.ENDGAME, Texts.SAVEDEAD, Texts.QSAVESPOT,
            String.format(Texts.QSPROMPT, "X".repeat(23)), String.format(Texts.QLPROMPT, "X".repeat(23)),
            String.format(Texts.LOADFAILED, "SAUVEGARDE D'UNE AUTRE VERSION"), Texts.QUIT.getFirst() + "\n\n" + Texts.DOSY}) {
            for (String l : m.split("\n")) assertTrue(s.textWidth(l) <= Screen.W, "trop long : " + l);
        }
        for (String q : Texts.QUIT) for (String l : q.split("\n")) assertTrue(s.textWidth(l) <= Screen.W, l);
    }

    @Test
    void les_temps_de_reference_viennent_du_dehacked_de_freedoom() {
        assertEquals(30, Pars.of(wad, 1, 1));
        assertEquals(690, Pars.of(wad, 1, 7));
        assertEquals(0, Pars.of(wad, 4, 1), "pas de par pour l'épisode 4");
    }

    @Test
    void toutes_les_images_des_menus_et_ecrans_sont_dans_le_wad() {
        for (String lump : new String[]{"TITLEPIC", "CREDIT", "HELP1", "VICTORY2", "ENDPIC", "PFUB1", "PFUB2", "END0", "END6",
            "INTERPIC", "WIMAP0", "WIMAP1", "WIMAP2", "M_DOOM", "M_NGAME", "M_OPTION", "M_LOADG", "M_SAVEG", "M_RDTHIS",
            "M_QUITG", "M_EPISOD", "M_EPI1", "M_EPI4", "M_NEWG", "M_SKILL", "M_JKILL", "M_NMARE", "M_OPTTTL", "M_ENDGAM",
            "M_MESSG", "M_MSGON", "M_MSGOFF", "M_MSENS", "M_SVOL", "M_SFXVOL", "M_MUSVOL", "M_THERML", "M_THERMM", "M_THERMR",
            "M_THERMO", "M_SKULL1", "M_SKULL2", "M_PAUSE", "WIF", "WIENTER", "WIOSTK", "WIOSTI", "WISCRT2", "WITIME", "WIPAR",
            "WIPCNT", "WICOLON", "WISUCKS", "WIMINUS", "WIURH0", "WIURH1", "WISPLAT", "WILV00", "WILV38", "WIA00000", "WIA10400",
            "WIA20502"}) {
            assertTrue(assets.hasPicture(lump), lump);
        }
    }
}

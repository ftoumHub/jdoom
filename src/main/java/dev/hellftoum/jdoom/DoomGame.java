package dev.hellftoum.jdoom;

import dev.hellftoum.jdoom.play.Action;
import dev.hellftoum.jdoom.play.PlayerState;
import dev.hellftoum.jdoom.play.Skill;
import dev.hellftoum.jdoom.render.BspRenderer;
import dev.hellftoum.jdoom.render.RenderMap;
import dev.hellftoum.jdoom.render.Screen;
import dev.hellftoum.jdoom.render.StatusBar;
import dev.hellftoum.jdoom.render.Wipe;
import dev.hellftoum.jdoom.ui.Finale;
import dev.hellftoum.jdoom.ui.Intermission;
import dev.hellftoum.jdoom.ui.Menu;
import dev.hellftoum.jdoom.ui.Pars;
import dev.hellftoum.jdoom.ui.Settings;
import dev.hellftoum.jdoom.ui.Texts;
import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.Wad;
import dev.hellftoum.jdoom.world.DoomRandom;
import dev.hellftoum.jdoom.world.World;

import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Le déroulé d'une partie (d_main.c, g_game.c) : écran titre, menu, niveau, écran de fin de
 * niveau, fin d'épisode, pause, et le fondu entre deux écrans.
 * <p>
 * États de Doom : GS_DEMOSCREEN (pages TITLEPIC et CREDIT ; pas de démos, propres au moteur
 * d'origine), GS_LEVEL, GS_INTERMISSION, GS_FINALE. Comme en solo dans Doom, le jeu s'arrête
 * quand le menu est ouvert. Après ExM8, la fin d'épisode suit directement le niveau, sans écran
 * de statistiques (G_DoCompleted, ga_victory).
 */
public final class DoomGame implements Main.Scene, Menu.Host {

    enum State { DEMOSCREEN, LEVEL, INTERMISSION, FINALE }

    private static final double TIC = World.TIC;
    /** Pages de l'écran titre et leur durée en tics (D_DoAdvanceDemo, version « retail », sans démos). */
    private static final String[] PAGES = {"TITLEPIC", "CREDIT"};
    private static final int[] PAGE_TICS = {170, 200};

    private final Wad wad;
    private final Assets assets;
    private final Settings settings;
    private final Runnable onQuit;
    private final boolean noMonsters;
    private Game.Sfx sfx = Game.Sfx.NONE;
    private SoundPlayer soundPlayer;
    private Music music = Music.NONE;

    Screen screen;
    final Menu menu;
    private Wipe wipe;
    private int[] lastFrame;
    private boolean haveLastFrame;
    /** M_Random des écrans (fondu, animations de fin de niveau). */
    private final DoomRandom random = new DoomRandom();

    State state = State.DEMOSCREEN;
    private State drawnState;
    private boolean forceWipe;
    private int pageIndex = -1, pageTic;
    private double ticAccumulator;
    int gameTic;
    boolean paused;

    MapExplorer ex;
    private boolean didSecret;
    /** Dossier des sauvegardes ({@code ~/.jdoom/saves} ; un dossier temporaire dans les tests). */
    private Path saveDir = SaveGame.defaultDirectory();
    private Intermission intermission;
    private Finale finale;
    private boolean attackWasDown;

    // vue du niveau
    private BspRenderer bsp;
    private final AutomapView automap;
    private StatusBar bar;
    private RenderMap renderMap;
    private double time;
    private String forcedMessage;
    private int forcedMessageTics;

    /**
     * @param sound  jouer les sons (faux pour les captures d'écran et les tests)
     * @param onQuit appelé quand le joueur confirme « quitter »
     */
    public DoomGame(Wad wad, Assets assets, Settings settings, boolean sound, boolean noMonsters, Runnable onQuit) {
        this.wad = wad;
        this.assets = assets;
        this.settings = settings;
        this.onQuit = onQuit;
        this.noMonsters = noMonsters;
        menu = new Menu(this, settings);
        setupDisplay();
        automap = new AutomapView(assets);
        if (sound) {
            soundPlayer = new SoundPlayer(assets, () -> ex == null
                ? new SoundPlayer.Ear(0, 0, 1, 0, 64)
                : new SoundPlayer.Ear(ex.x, ex.y, Math.sin(ex.angle), -Math.cos(ex.angle), 64));
            sfx = soundPlayer;
            music = new MusicPlayer(wad, settings.soundFontPath());
        }
        applySettings();
        advancePage();
    }

    // ================================================================== Menu.Host

    @Override
    public boolean inGame() {
        return ex != null;
    }

    @Override
    public void newGame(int episode, Skill skill) {
        startGame("E" + episode + "M1", skill);
    }

    /** G_InitNew : nouvelle partie sur une carte donnée (aussi pour --map / --skill). */
    public void startGame(String mapName, Skill skill) {
        ex = new MapExplorer(wad, mapName, noMonsters, skill);
        ex.autoAdvance = false;
        ex.showInfo = false;
        ex.setSfx(sfx);
        applySettings();
        renderMap = null;
        didSecret = false;
        paused = false;
        intermission = null;
        finale = null;
        state = State.LEVEL;
        forceWipe = true;
    }

    /** Remplace la musique (tests : un enregistreur des demandes). */
    public Settings settings() {
        return settings;
    }

    public void setMusic(Music m) {
        this.music = m;
        applySettings();
        updateMusic();
    }

    public void setSaveDirectory(Path dir) {
        this.saveDir = dir;
    }

    @Override
    public boolean canSave() {
        return state == State.LEVEL && ex != null;
    }

    @Override
    public void saveGame(int slot, String description) {
        try {
            ex.snapshot(description, didSecret).write(SaveGame.slotFile(saveDir, slot));
            playerMessage(dev.hellftoum.jdoom.ui.Texts.GGSAVED);
        } catch (IOException | RuntimeException e) {
            System.err.println("Sauvegarde impossible : " + e);
            playerMessage(dev.hellftoum.jdoom.ui.Texts.SAVEFAILED);
        }
    }

    /** G_DoLoadGame : la partie reprend telle qu'elle a été sauvegardée. */
    @Override
    public String loadGame(int slot) {
        SaveGame s;
        try {
            s = SaveGame.read(SaveGame.slotFile(saveDir, slot));
        } catch (IOException e) {
            return e.getMessage();
        }
        ex = MapExplorer.restore(wad, s, noMonsters);
        ex.autoAdvance = false;
        ex.showInfo = false;
        ex.setSfx(sfx);
        applySettings();
        didSecret = s.didSecret;
        renderMap = null;
        paused = false;
        intermission = null;
        finale = null;
        state = State.LEVEL;
        forceWipe = true;
        return null;
    }

    @Override
    public String slotDescription(int slot) {
        return SaveGame.describe(SaveGame.slotFile(saveDir, slot));
    }

    @Override
    public void endGame() {
        ex = null;
        intermission = null;
        finale = null;
        paused = false;
        state = State.DEMOSCREEN;
        pageIndex = -1;
        advancePage();
    }

    @Override
    public void quit() {
        settings.save();
        onQuit.run();
    }

    @Override
    public void sound(String lump) {
        sfx.ui(lump);
    }

    @Override
    public void settingsChanged() {
        applySettings();
        settings.save();
    }

    @Override
    public void playerMessage(String text) {
        forcedMessage = text;
        forcedMessageTics = 4 * 35;
    }

    @Override
    public int gameTic() {
        return gameTic;
    }

    /** Écran, vue 3D, barre d'état et fondu à la résolution choisie (×1 ou ×2). */
    private void setupDisplay() {
        int k = settings.hiRes ? 2 : 1;
        screen = new Screen(assets, k);
        bsp = new BspRenderer(assets, k);
        bsp.setViewHeight(BspRenderer.H - StatusBar.HEIGHT);
        bsp.setSmoothSprites(settings.smoothSprites);
        bar = new StatusBar(assets, bsp);
        wipe = new Wipe(k);
        lastFrame = new int[screen.pw * screen.ph];
        haveLastFrame = false;                // pas de fondu entre deux résolutions
    }

    @Override
    public void detailChanged() {
        setupDisplay();
    }

    private void applySettings() {
        if (soundPlayer != null) soundPlayer.setVolume(settings.sfxVolume);
        music.setVolume(settings.musicVolume);
        assets.setGamma(settings.gamma);
        if (ex != null) ex.mouseTurnScale = settings.mouseTurnScale();
    }

    // ================================================================== Scene

    @Override
    public boolean grabMouse() {
        return state == State.LEVEL && !menu.active() && !paused && !wipe.active();
    }

    @Override
    public BufferedImage step(double dt, Input in) {
        long t0 = System.nanoTime();
        BufferedImage img = advance(dt, in);
        updateMusic();
        countFrame(dt, System.nanoTime() - t0);
        return img;
    }

    // images par seconde et temps de calcul d'une image, moyennés sur une demi-seconde (touche I)
    private double fpsWindow;
    private int fpsFrames;
    private long fpsNanos;
    /** Dernière mesure : images par seconde, millisecondes de calcul par image (jeu et rendu). */
    public double fps, frameMs;

    private void countFrame(double dt, long nanos) {
        fpsWindow += dt;
        fpsFrames++;
        fpsNanos += nanos;
        if (fpsWindow >= 0.5) {
            fps = fpsFrames / fpsWindow;
            frameMs = fpsNanos / 1e6 / fpsFrames;
            fpsWindow = 0;
            fpsFrames = 0;
            fpsNanos = 0;
        }
    }

    private BufferedImage advance(double dt, Input in) {
        if (wipe.active()) {
            // le fondu bloque tout, comme la boucle de D_Display ; les touches attendent leur tour
            ticAccumulator += dt;
            int tics = (int) (ticAccumulator / TIC);
            ticAccumulator -= tics * TIC;
            wipe.tick(tics);
            wipe.draw(screen.fb);
            if (!wipe.active()) System.arraycopy(screen.fb, 0, lastFrame, 0, lastFrame.length);
            return screen.image;
        }
        handleKeys(in);

        // le niveau a son propre pas de 35 Hz ; le reste avance ici
        if (state == State.LEVEL && !menu.active() && !paused) {
            time += dt;
            ex.update(dt, in);
            if (ex.world.exit != World.Exit.NONE) completed();
        }
        ticAccumulator += dt;
        while (ticAccumulator >= TIC - 1e-9) {
            ticAccumulator -= TIC;
            ticker(in);
        }
        return display();
    }

    /** Les touches, dans l'ordre : le menu d'abord (M_Responder), puis le jeu (G_Responder). */
    private void handleKeys(Input in) {
        boolean menuTook = false;
        // caractères tapés : le nom d'une sauvegarde ; ailleurs, ignorés
        for (char c = in.pollTyped(); c != 0; c = in.pollTyped()) menu.typed(c);
        for (int key = in.pollKey(); key >= 0; key = in.pollKey()) {
            if (menu.responder(key)) {
                menuTook = true;
                continue;
            }
            switch (state) {
                case DEMOSCREEN -> {                     // n'importe quelle touche ouvre le menu
                    if (globalKey(key)) continue;
                    if (menu.active()) continue;
                    menu.open();
                    sound("DSSWTCHN");
                    menuTook = true;
                }
                case LEVEL -> {
                    if (globalKey(key)) continue;
                    if (key == KeyEvent.VK_PAUSE || key == KeyEvent.VK_P) {
                        paused = !paused;
                        menuTook = true;
                    }
                }
                case INTERMISSION -> {
                    if (!globalKey(key) && isAccelerateKey(key)) intermission.accelerate();
                }
                case FINALE -> {
                    if (!globalKey(key) && isAccelerateKey(key)) finale.accelerate();
                }
            }
        }
        // un clic de souris compte comme « tir » sur les écrans de fin
        boolean attack = in.mouseFire();
        if (attack && !attackWasDown && !menu.active()) {
            if (state == State.INTERMISSION) intermission.accelerate();
            else if (state == State.FINALE) finale.accelerate();
            else if (state == State.DEMOSCREEN) {
                menu.open();
                sound("DSSWTCHN");
                menuTook = true;
            }
        }
        attackWasDown = attack;
        if (menuTook || menu.active() || state != State.LEVEL) in.clearHits();
    }

    /**
     * Touches de fonction de Doom (M_Responder) : F2 sauvegarder, F3 charger, F5 détail graphique
     * (résolution), F6 sauvegarde rapide, F9 chargement rapide, F12 correction gamma (F11 dans Doom).
     */
    private boolean globalKey(int key) {
        switch (key) {
            case KeyEvent.VK_F2 -> { menu.openSaveMenu(); return true; }
            case KeyEvent.VK_F3 -> { menu.openLoadMenu(); return true; }
            case KeyEvent.VK_F6 -> { sound("DSSWTCHN"); menu.quickSave(); return true; }
            case KeyEvent.VK_F9 -> { sound("DSSWTCHN"); menu.quickLoad(); return true; }
            default -> { }
        }
        if (key == KeyEvent.VK_F5) {
            menu.changeDetail();
            return true;
        }
        if (key == KeyEvent.VK_F12) {                    // F11 dans Doom, pris ici par le plein écran
            settings.gamma = (settings.gamma + 1) % Assets.GAMMA_LEVELS;
            playerMessage(Texts.GAMMALVL[settings.gamma]);
            settingsChanged();
            return true;
        }
        return false;
    }

    private static boolean isAccelerateKey(int key) {
        return key == KeyEvent.VK_SPACE || key == KeyEvent.VK_E || key == KeyEvent.VK_CONTROL || key == KeyEvent.VK_ENTER;
    }

    /** Un tic hors du niveau : menu, pages, fin de niveau, fin d'épisode (D_PageTicker, WI_Ticker, F_Ticker). */
    private void ticker(Input in) {
        gameTic++;
        menu.ticker();
        if (forcedMessageTics > 0) forcedMessageTics--;
        if (menu.active() && state != State.DEMOSCREEN) return;   // jeu en pause sous le menu
        switch (state) {
            case DEMOSCREEN -> {
                if (--pageTic < 0) advancePage();
            }
            case INTERMISSION -> {
                intermission.ticker();
                if (intermission.done()) worldDone();
            }
            case FINALE -> {
                finale.ticker();
                if (finale.consumeStageChange()) forceWipe = true;
            }
            case LEVEL -> { }
        }
    }

    private void advancePage() {
        pageIndex = (pageIndex + 1) % PAGES.length;
        pageTic = PAGE_TICS[pageIndex];
        if (pageIndex != 0 || drawnState != null) forceWipe = true;
    }

    // ================================================================== musique

    /**
     * La musique de l'écran en cours, demandée à chaque pas ; {@link Music#change} ne relance pas
     * un morceau déjà en cours (S_ChangeMusic), si bien qu'une mort ou un chargement sur la même
     * carte ne la reprend pas au début.
     * <ul>
     *   <li>écran titre : D_INTRO, une fois (D_DoAdvanceDemo, page TITLEPIC) ;</li>
     *   <li>niveau : D_ExMy en boucle (S_Start) ;</li>
     *   <li>fin de niveau : D_INTER en boucle (WI_Start) ;</li>
     *   <li>fin d'épisode : D_VICTOR en boucle (F_StartFinale), puis D_BUNNY une fois quand
     *       le lapin de l'épisode 3 défile (F_Ticker).</li>
     * </ul>
     * La pause (et non le menu) arrête la musique, comme S_PauseSound.
     */
    private void updateMusic() {
        switch (state) {
            case DEMOSCREEN -> music.change("D_INTRO", false);
            case LEVEL -> music.change(Music.levelLump(ex.map.name(), wad::has), true);
            case INTERMISSION -> music.change("D_INTER", true);
            case FINALE -> {
                if (finale.episode() == 3 && finale.showingPicture()) music.change("D_BUNNY", false);
                else music.change("D_VICTOR", true);
            }
        }
        music.pause(paused && state == State.LEVEL);
    }

    // ================================================================== fin de niveau

    /** G_DoCompleted : statistiques, puis écran de fin de niveau, ou fin d'épisode après ExM8. */
    private void completed() {
        String name = ex.map.name();
        int episode = name.charAt(1) - '0', map = name.charAt(3) - '0';
        boolean secretExit = ex.world.exit == World.Exit.SECRET;
        PlayerState ps = ex.ps;
        paused = false;
        if (map == 8) {
            finale = new Finale(episode, this::sound);
            state = State.FINALE;
            return;
        }
        if (map == 9) didSecret = true;
        int next = secretExit ? 8 : map == 9 ? new int[]{3, 5, 6, 2}[Math.clamp(episode, 1, 4) - 1] : map;
        var stats = new Intermission.Stats(episode - 1, map - 1, next, didSecret,
            ps.kills, ex.level.totalKills, ps.items, ex.level.totalItems,
            ex.world.secretsFound, ex.world.secretsTotal, ex.level.levelTime,
            35 * Pars.of(wad, episode, map));
        if (secretExit) didSecret = true;
        intermission = new Intermission(stats, this::sound, random::mRandom);
        state = State.INTERMISSION;
    }

    /** G_WorldDone, G_DoWorldDone : le niveau suivant, avec ce que le joueur a gardé. */
    private void worldDone() {
        String next = intermissionNext();
        intermission = null;
        ex.load(next);
        ex.autoAdvance = false;
        renderMap = null;
        state = State.LEVEL;
    }

    private String intermissionNext() {
        String name = ex.map.name();
        boolean secretExit = ex.world.exit == World.Exit.SECRET;
        return MapExplorer.nextMap(name, secretExit, ex.mapNames());
    }

    // ================================================================== affichage (D_Display)

    private BufferedImage display() {
        BufferedImage direct = null;
        switch (state) {
            case DEMOSCREEN -> {
                screen.fill(0);
                screen.drawPatch(PAGES[pageIndex], 0, 0);
            }
            case LEVEL -> {
                BufferedImage view = drawLevel();
                if (view != bsp.image && !menu.active() && !menu.showingMessage() && !paused && !wipeNeeded()) {
                    direct = view;                       // automap en 640×400, sans la réduire
                }
                screen.copy(view);
            }
            case INTERMISSION -> intermission.draw(screen);
            case FINALE -> {
                screen.fill(0);
                finale.draw(screen);
            }
        }
        if (paused) screen.drawPatch("M_PAUSE", (Screen.W - screen.width("M_PAUSE")) / 2, 4);
        menu.draw(screen);

        if (wipeNeeded() && haveLastFrame) {
            wipe.begin(lastFrame, screen.fb, random::mRandom);
            wipe.draw(screen.fb);
            drawnState = state;
            forceWipe = false;
            return screen.image;
        }
        drawnState = state;
        forceWipe = false;
        System.arraycopy(screen.fb, 0, lastFrame, 0, lastFrame.length);
        haveLastFrame = true;
        return direct != null ? direct : screen.image;
    }

    private boolean wipeNeeded() {
        return forceWipe || (drawnState != null && drawnState != state);
    }

    /** La vue 3D (ou l'automap), l'arme, la barre d'état et les messages. */
    private BufferedImage drawLevel() {
        if (!ex.view3d) {
            automap.render(ex);
            return automap.image;
        }
        if (renderMap == null || renderMap.world != ex.world) renderMap = new RenderMap(ex.world, assets);
        PlayerState ps = ex.ps;
        bsp.setActors(ex.level.mobjs);
        bsp.setPalette(StatusBar.palette(ps));
        bsp.setFixedColormap(blinking(ps.invulnerability) ? Assets.INVERSE_COLORMAP : blinking(ps.infrared) ? 0 : -1);
        // entre deux tics : objets, sols et plafonds au point où ils en sont (1 : l'état du dernier tic)
        double frac = settings.interpolate ? ex.ticFraction() : 1;
        bsp.setTicFraction(frac);
        renderMap.interpolate(frac);
        double viewZ = ex.viewZ();
        if (ex.z <= ex.world.floorH[ex.sectorIndex]) viewZ += renderMap.floorLag(ex.sectorIndex);   // sur un ascenseur
        bsp.render(renderMap, new BspRenderer.Camera(ex.x, ex.y, viewZ, ex.angle), time, ps.extraLight);
        drawWeapon(ps);
        bsp.setFixedColormap(-1);
        bar.draw(ex.level);

        var w = ex.world;
        String msg = forcedMessageTics > 0 ? forcedMessage
            : !settings.showMessages ? null
            : ps.messageTics > 0 ? ps.message : w.messageTime > 0 ? w.message : null;
        int line = 2;
        if (msg != null) {
            bsp.drawText(msg, 2, line);
            line += 10;
        }
        if (ex.level.playerDead()) bsp.drawText("VOUS ETES MORT. ESPACE POUR RECOMMENCER.", 40, 70);
        if (ex.showInfo) {                               // touche I
            int s = ex.sectorIndex;
            bsp.drawText(ex.map.name() + "  MONSTRES " + ps.kills + "/" + ex.level.totalKills + "  OBJETS " + ps.items
                + "/" + ex.level.totalItems + "  SECRETS " + w.secretsFound + "/" + w.secretsTotal, 2, line);
            bsp.drawText("SECT " + s + "  LUM " + w.light[s] + "  SOL " + w.floorH[s] + "  PLAF " + w.ceilH[s], 2, line + 10);
            bsp.drawText(String.format(java.util.Locale.ROOT, "IMAGES/S %.0f  CALCUL %.1f MS", fps, frameMs), 2, line + 20);
        }
        return bsp.image;
    }

    /** Un bonus qui s'achève clignote, comme dans Doom (4 dernières secondes). */
    static boolean blinking(int tics) {
        return tics > 4 * 32 || (tics & 8) != 0;
    }

    /** Arme et éclair (R_DrawPlayerSprites) ; balancement seulement au repos (A_WeaponReady). */
    private void drawWeapon(PlayerState ps) {
        if (ps.weaponState == null) return;
        double frac = settings.interpolate ? ex.ticFraction() : 1;
        double sx = ps.prevSx + (ps.sx - ps.prevSx) * frac, sy = ps.prevSy + (ps.sy - ps.prevSy) * frac;
        if (ps.weaponState.action == Action.WEAPON_READY) {
            double bob = ex.bobAmount * 10;
            sx = 1 + bob * Math.cos(ex.bobPhase);
            sy = PlayerState.WEAPON_TOP + bob * Math.abs(Math.sin(ex.bobPhase));
        }
        int light = ps.weaponState.bright ? 0 : bsp.weaponLight(ex.sectorIndex);
        boolean fuzz = blinking(ps.invisibility);        // invisibilité : arme floue, qui clignote à la fin
        bsp.drawWeapon(ps.weaponState.sprite + ps.weaponState.frame + "0", sx, sy, light, fuzz);
        if (ps.flashState != null && ps.flashState.tics != 0) {
            bsp.drawWeapon(ps.flashState.sprite + ps.flashState.frame + "0", sx, sy, 0, fuzz);
        }
    }
}

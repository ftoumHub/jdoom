package dev.hellftoum.jdoom;

import dev.hellftoum.jdoom.play.Skill;
import dev.hellftoum.jdoom.ui.Settings;
import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.Wad;
import dev.hellftoum.jdoom.wad.WadLocator;

import javax.imageio.ImageIO;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Point d'entrée.
 * <pre>
 *   java -jar jdoom.jar [--wad freedoom1.wad] [--map E1M1] [--skill 1..5] [--nomonsters]
 *                       [--fullscreen] [--lowres | --hires] [--smooth | --nosmooth]
 *                       [--nointerp] [--fps n] [--soundfont instruments.sf2]
 *                       [--screenshot fichier.png] [--bench E4M9] [--grid]
 * </pre>
 * Sans {@code --map} ni {@code --skill} : l'écran titre et le menu ({@link DoomGame}).
 * Le rendu 320×200 est affiché en 4:3 (pixels plus hauts que larges, comme sur l'écran
 * d'origine), agrandi au mieux dans la fenêtre avec des bandes noires. F11 ou Alt+Entrée
 * bascule entre fenêtre et plein écran.
 */
public final class Main {

    /** Une "scène" : avance d'un pas de temps et produit une image. */
    interface Scene {
        BufferedImage step(double dt, Input input);

        /** La souris doit-elle être capturée (en jeu, hors menu et pause) ? */
        default boolean grabMouse() {
            return false;
        }

    }

    public static void main(String[] args) throws Exception {
        String wadArg = null, shot = null, mapName = null, soundFont = null;
        boolean grid = false, noMonsters = false, fullScreen = false, autoStart = false;
        Boolean hiRes = null, smooth = null, interp = null;
        Integer maxFps = null;
        String bench = null;
        Skill skill = Skill.MEDIUM;
        for (int i = 0; i < args.length; i++) {
            String next = i + 1 < args.length ? args[i + 1] : null;
            switch (args[i]) {
                case "--grid" -> grid = true;
                case "--nomonsters" -> noMonsters = true;
                case "--fullscreen" -> fullScreen = true;
                case "--lowres" -> hiRes = false;
                case "--hires" -> hiRes = true;
                case "--nosmooth" -> smooth = false;
                case "--smooth" -> smooth = true;
                case "--nointerp" -> interp = false;
                case "--interp" -> interp = true;
                case "--fps" -> {
                    try {
                        maxFps = Math.max(0, Integer.parseInt(next));
                    } catch (RuntimeException e) {
                        System.err.println("--fps attend un nombre d'images par seconde (0 : celui de l'écran)");
                    }
                    i++;
                }
                case "--bench" -> { bench = next == null ? "E1M1" : next.toUpperCase(); i++; }
                case "--wad" -> { wadArg = next; i++; }
                case "--soundfont" -> { soundFont = next; i++; }
                case "--screenshot" -> { shot = next; i++; }
                case "--map" -> { mapName = next == null ? mapName : next.toUpperCase(); i++; }
                case "--skill" -> {
                    try {
                        skill = Skill.fromNumber(Integer.parseInt(next));
                        autoStart = true;
                    } catch (RuntimeException e) {
                        System.err.println("--skill attend un nombre de 1 à 5");
                    }
                    i++;
                }
                default -> { }
            }
        }
        Optional<Path> wadPath = WadLocator.find(wadArg);
        if (wadPath.isEmpty()) {
            String msg = "freedoom1.wad introuvable.\n\nTéléchargez Freedoom (" + WadLocator.DOWNLOAD_URL
                + ")\net placez freedoom1.wad à côté du jeu, ou lancez avec --wad <chemin>.\n\nEmplacements cherchés :\n"
                + String.join("\n", WadLocator.candidates(wadArg).stream().map(Path::toString).toList());
            System.err.println(msg);
            if (!GraphicsEnvironment.isHeadless()) {
                JOptionPane.showMessageDialog(null, msg, "JDoom", JOptionPane.ERROR_MESSAGE);
            }
            System.exit(1);
        }
        Wad wad = Wad.open(wadPath.get());
        Assets assets = new Assets(wad);

        if (bench != null) {
            Settings settings = new Settings();
            if (hiRes != null) settings.hiRes = hiRes;
            if (smooth != null) settings.smoothSprites = smooth;
            if (interp != null) settings.interpolate = interp;
            Bench.run(wad, assets, settings, bench, autoStart ? skill : Skill.HARD);
            return;
        }
        Scene scene;
        if (grid) {
            scene = gameScene(assets, shot != null);
        } else {
            // sans fichier de réglages pour une capture : le rendu ne dépend pas de la machine
            Settings settings = shot == null ? Settings.load(Settings.defaultFile()) : new Settings();
            if (hiRes != null) settings.hiRes = hiRes;            // remplacent le réglage enregistré
            if (smooth != null) settings.smoothSprites = smooth;
            if (interp != null) settings.interpolate = interp;
            if (soundFont != null) settings.soundFont = soundFont;
            DoomGame game = new DoomGame(wad, assets, settings, shot == null, noMonsters, () -> System.exit(0));
            // -warp / -skill de Doom : on entre directement dans le niveau, sinon l'écran titre
            if (mapName != null || autoStart) game.startGame(mapName != null ? mapName : "E1M1", skill);
            scene = game;
        }
        if (shot != null) {
            Input none = new Input();
            BufferedImage img = scene.step(0, none);
            for (int i = 0; i < 40; i++) img = scene.step(1 / 35.0, none);   // le temps de lever l'arme
            ImageIO.write(img, "png", new File(shot));
            return;
        }
        String title = grid ? "JDoom — prototype en grille" : "JDoom";
        boolean fs = fullScreen;
        int rate = scene instanceof DoomGame g ? g.settings().maxFps : 0;
        if (maxFps != null) rate = maxFps;
        int fps = rate;
        SwingUtilities.invokeAndWait(() -> new Window(title, scene, fs, fps));
    }

    private static Scene gameScene(Assets assets, boolean screenshot) {
        Game game = new Game(Level.E1M1, screenshot ? 42 : System.nanoTime());
        if (screenshot) {
            game.player.x = 9.0;            // face au monstre de la salle centrale
            game.player.y = 7.4;
            for (int i = 0; i < 20; i++) game.update(Game.TIC, new Input());
        } else {
            game.setSfx(new SoundPlayer(assets, () -> game.player, true));
        }
        Renderer renderer = new Renderer(assets);
        return (dt, in) -> {
            if (in.consume(java.awt.event.KeyEvent.VK_ESCAPE)) System.exit(0);
            game.update(dt, in);
            renderer.render(game);
            return renderer.image;
        };
    }
}

package dev.hellftoum.jdoom.ui;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Réglages gardés d'une partie à l'autre (m_misc.c : default.cfg), dans
 * {@code ~/.jdoom/jdoom.cfg}. Mêmes plages et mêmes valeurs par défaut que Doom.
 */
public final class Settings {

    /** mouse_sensitivity : 0 à 9. */
    public int mouseSensitivity = 5;
    /** sfx_volume, music_volume : 0 à 15. */
    public int sfxVolume = 8, musicVolume = 8;
    /** show_messages. */
    public boolean showMessages = true;
    /** Rendu 640×400 (sinon 320×200 comme Doom) : « Détail graphique » haut ou bas. */
    public boolean hiRes = true;
    /** Sprites des objets et arme affinés (Scale2x deux fois). */
    public boolean smoothSprites = true;
    /** Banque d'instruments SoundFont (.sf2) pour la musique ; vide : {@code ~/.jdoom/soundfont.sf2} s'il existe. */
    public String soundFont = "";

    /** Images dessinées entre deux tics (sinon 35 images différentes par seconde, comme Doom). */
    public boolean interpolate = true;
    /** usegamma : correction gamma 0 (aucune) à 4, touche F12 (F11 dans Doom, ici le plein écran). */
    public int gamma = 0;
    /** Images par seconde au plus ; 0 : la fréquence de l'écran. */
    public int maxFps = 0;

    private final Path file;

    /** Réglages sans fichier (tests, captures d'écran). */
    public Settings() {
        this(null);
    }

    private Settings(Path file) {
        this.file = file;
    }

    public static Path defaultFile() {
        return Path.of(System.getProperty("user.home"), ".jdoom", "jdoom.cfg");
    }

    /** M_LoadDefaults : les valeurs absentes ou illisibles gardent leur défaut. */
    public static Settings load(Path file) {
        Settings s = new Settings(file);
        if (file == null || !Files.isRegularFile(file)) return s;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file)) {
            p.load(r);
        } catch (IOException e) {
            return s;
        }
        s.mouseSensitivity = read(p, "mouse_sensitivity", s.mouseSensitivity, 0, 9);
        s.sfxVolume = read(p, "sfx_volume", s.sfxVolume, 0, 15);
        s.musicVolume = read(p, "music_volume", s.musicVolume, 0, 15);
        s.showMessages = read(p, "show_messages", 1, 0, 1) == 1;
        s.hiRes = read(p, "hires", 1, 0, 1) == 1;
        s.smoothSprites = read(p, "smooth_sprites", 1, 0, 1) == 1;
        s.soundFont = p.getProperty("soundfont", "").trim();
        s.interpolate = read(p, "interpolate", 1, 0, 1) == 1;
        s.gamma = read(p, "usegamma", 0, 0, 4);
        s.maxFps = read(p, "max_fps", 0, 0, 1000);
        return s;
    }

    private static int read(Properties p, String key, int def, int min, int max) {
        try {
            return Math.clamp(Integer.parseInt(p.getProperty(key, "").trim()), min, max);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** M_SaveDefaults ; sans effet pour des réglages sans fichier. Une erreur d'écriture est ignorée. */
    public void save() {
        if (file == null) return;
        Properties p = new Properties();
        p.setProperty("mouse_sensitivity", Integer.toString(mouseSensitivity));
        p.setProperty("sfx_volume", Integer.toString(sfxVolume));
        p.setProperty("music_volume", Integer.toString(musicVolume));
        p.setProperty("show_messages", showMessages ? "1" : "0");
        p.setProperty("hires", hiRes ? "1" : "0");
        p.setProperty("smooth_sprites", smoothSprites ? "1" : "0");
        p.setProperty("soundfont", soundFont);
        p.setProperty("interpolate", interpolate ? "1" : "0");
        p.setProperty("usegamma", Integer.toString(gamma));
        p.setProperty("max_fps", Integer.toString(maxFps));
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file)) {
                p.store(w, "JDoom");
            }
        } catch (IOException e) {
            System.err.println("Réglages non enregistrés : " + e.getMessage());
        }
    }

    /** La banque SoundFont à charger, ou {@code null} pour les instruments du JDK. */
    public Path soundFontPath() {
        if (!soundFont.isBlank()) return Path.of(soundFont);
        Path def = Path.of(System.getProperty("user.home"), ".jdoom", "soundfont.sf2");
        return Files.isRegularFile(def) ? def : null;
    }

    /** Facteur de rotation de la souris : 0,004 rad par pixel à la sensibilité 5, comme jusqu'ici. */
    public double mouseTurnScale() {
        return 0.004 * (mouseSensitivity + 5) / 10;
    }
}

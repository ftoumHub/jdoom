package dev.hellftoum.jdoom;

import dev.hellftoum.jdoom.wad.Assets;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Sons DMX du WAD joués via javax.sound : petit pool de Clips par son, volume et
 * panoramique selon la position (distances de S_AdjustSoundParams). Muet si pas de carte son.
 */
public final class SoundPlayer implements Game.Sfx {

    private static final int VOICES = 4;
    private static final double CLOSE = 160 / 64.0;
    private static final double CLIP = 1200 / 64.0;

    /** Oreille : position, vecteur "droite" (pour le panoramique), unités par case (1 ou 64). */
    public record Ear(double x, double y, double rightX, double rightY, double unit) { }

    private final Assets assets;
    private final Supplier<Ear> listener;
    private final Map<String, Clip[]> pools = new HashMap<>();
    private final Map<String, Integer> next = new HashMap<>();
    private boolean enabled = true;
    /** snd_SfxVolume : 0 à 15 (8 par défaut, comme Doom). */
    private volatile int volume = 8;

    /** Jeu en grille (y vers le bas, unité = case). */
    public SoundPlayer(Assets assets, Supplier<Player> player, boolean grid) {
        this(assets, () -> {
            Player p = player.get();
            return new Ear(p.x, p.y, -p.dirY, p.dirX, 1);
        });
    }

    public SoundPlayer(Assets assets, Supplier<Ear> listener) {
        this.assets = assets;
        this.listener = listener;
    }

    /** Volume des effets, 0 (muet) à 15. */
    public void setVolume(int v) {
        volume = Math.clamp(v, 0, 15);
    }

    @Override
    public void ui(String lump) {
        Ear ear = listener.get();
        play(lump, ear.x(), ear.y());
    }

    @Override
    public synchronized void play(String lump, double x, double y) {
        if (!enabled || volume == 0) return;
        try {
            Clip[] pool = pools.computeIfAbsent(lump, this::open);
            if (pool == null) return;
            int i = next.merge(lump, 1, Integer::sum) % pool.length;
            Clip c = pool[i];
            Ear ear = listener.get();
            double dx = x - ear.x(), dy = y - ear.y();
            double dist = Math.hypot(dx, dy) / ear.unit();
            double vol = (dist <= CLOSE ? 1 : (CLIP - dist) / (CLIP - CLOSE)) * volume / 15.0;
            if (vol <= 0) return;
            c.stop();
            c.setFramePosition(0);
            if (c.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl g = (FloatControl) c.getControl(FloatControl.Type.MASTER_GAIN);
                float db = (float) (20 * Math.log10(vol * 0.8 * 15 / 8));   // volume 8 : comme avant
                g.setValue(Math.clamp(db, g.getMinimum(), g.getMaximum()));
            }
            if (c.isControlSupported(FloatControl.Type.PAN) && dist > 0.01) {
                double pan = (dx * ear.rightX() + dy * ear.rightY()) / (dist * ear.unit());   // produit scalaire avec "droite"
                ((FloatControl) c.getControl(FloatControl.Type.PAN)).setValue((float) (pan * 0.75));
            }
            c.start();
        } catch (Exception | LinkageError e) {
            disable(e);        // pas de sortie audio : on continue en silence
        }
    }

    private Clip[] open(String lump) {
        Assets.Sound s = assets.sound(lump);
        if (s == null || s.samples().length == 0) return null;
        try {
            AudioFormat fmt = new AudioFormat(s.sampleRate(), 8, 1, false, false);
            Clip[] pool = new Clip[VOICES];
            for (int i = 0; i < VOICES; i++) {
                pool[i] = AudioSystem.getClip();
                pool[i].open(fmt, s.samples(), 0, s.samples().length);
            }
            return pool;
        } catch (Exception e) {
            disable(e);
            return null;
        }
    }

    /** Coupe le son pour la suite de la partie, en disant pourquoi (une seule fois). */
    private void disable(Throwable e) {
        if (enabled) System.err.println("Son désactivé : " + e);
        enabled = false;
    }
}

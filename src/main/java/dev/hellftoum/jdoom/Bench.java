package dev.hellftoum.jdoom;

import dev.hellftoum.jdoom.play.Skill;
import dev.hellftoum.jdoom.ui.Settings;
import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.Wad;

import java.util.Arrays;
import java.util.Locale;

/**
 * Mesure de charge ({@code --bench E4M9}) : une partie sans fenêtre, tous les monstres réveillés,
 * le joueur qui tourne en tirant ; chaque image est calculée aussi vite que possible avec un pas
 * de 1/70 s (deux images par tic, la moitié interpolées). Affiche le temps de calcul par image
 * (jeu, rendu 3D, arme, barre d'état ; sans la copie vers l'écran), dont on déduit la cadence
 * tenable.
 */
final class Bench {

    static final int WARMUP = 70 * 3, FRAMES = 70 * 20;

    private Bench() { }

    static void run(Wad wad, Assets assets, Settings settings, String map, Skill skill) {
        DoomGame g = new DoomGame(wad, assets, settings, false, false, () -> { });
        g.startGame(map, skill);
        Input in = new Input();
        g.step(0, in);
        g.ex.level.wakeAll();
        g.ex.showInfo = false;
        long[] ns = new long[FRAMES];
        for (int i = 0; i < WARMUP + FRAMES; i++) {
            g.ex.ps.health = 100;                         // le joueur tient jusqu'au bout
            g.ex.level.player.health = 100;
            in.setMouseFire(true);
            in.addMouseDx(2);
            long t0 = System.nanoTime();
            g.step(1 / 70.0, in);
            long t = System.nanoTime() - t0;
            if (i >= WARMUP) ns[i - WARMUP] = t;
        }
        long sum = 0;
        for (long t : ns) sum += t;
        Arrays.sort(ns);
        double avg = sum / 1e6 / FRAMES;
        System.out.printf(Locale.ROOT, "%s %s %s, %d monstres vivants : %.2f ms/image en moyenne, médiane %.2f, "
                + "99 %% sous %.2f, pire %.2f ; soit %.0f images/s tenables%n",
            map, settings.hiRes ? "640x400" : "320x200", settings.interpolate ? "interpolé" : "sans interpolation",
            g.ex.level.mobjs.stream().filter(m -> m.alive() && m.has(dev.hellftoum.jdoom.play.MobjType.COUNTKILL)).count(),
            avg, ns[FRAMES / 2] / 1e6, ns[FRAMES * 99 / 100] / 1e6, ns[FRAMES - 1] / 1e6, 1000 / avg);
    }
}

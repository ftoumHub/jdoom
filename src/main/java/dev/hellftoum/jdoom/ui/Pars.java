package dev.hellftoum.jdoom.ui;

import dev.hellftoum.jdoom.wad.Wad;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Temps de référence (par) de chaque niveau, en secondes : ceux de la section [PARS] du lump
 * DEHACKED du WAD (Freedoom a les siens), sinon la table {@code pars} de g_game.c.
 * L'épisode 4 n'en a pas : l'écran de fin de niveau ne l'affiche pas.
 */
public final class Pars {

    private static final int[][] DOOM = {
        {0},
        {0, 30, 75, 120, 90, 165, 180, 180, 30, 165},
        {0, 90, 90, 90, 120, 90, 360, 240, 30, 170},
        {0, 90, 45, 90, 150, 90, 90, 165, 30, 135}
    };
    private static final Pattern PAR = Pattern.compile("^\\s*par\\s+(\\d)\\s+(\\d)\\s+(\\d+)", Pattern.MULTILINE);
    private static final Map<Wad, Map<Integer, Integer>> CACHE = new java.util.WeakHashMap<>();

    private Pars() { }

    public static synchronized int of(Wad wad, int episode, int map) {
        Map<Integer, Integer> fromWad = CACHE.computeIfAbsent(wad, Pars::read);
        Integer p = fromWad.get(episode * 10 + map);
        if (p != null) return p;
        if (episode >= 1 && episode <= 3 && map >= 1 && map <= 9) return DOOM[episode][map];
        return 0;
    }

    private static Map<Integer, Integer> read(Wad wad) {
        Map<Integer, Integer> out = new HashMap<>();
        ByteBuffer b = wad.lump("DEHACKED").orElse(null);
        if (b == null) return out;
        byte[] bytes = new byte[b.remaining()];
        b.duplicate().get(bytes);
        String text = new String(bytes, StandardCharsets.ISO_8859_1);
        int start = text.indexOf("[PARS]");
        if (start < 0) return out;
        int end = text.indexOf("\n[", start + 1);
        Matcher m = PAR.matcher(end < 0 ? text.substring(start) : text.substring(start, end));
        while (m.find()) out.put(Integer.parseInt(m.group(1)) * 10 + Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
        return out;
    }
}

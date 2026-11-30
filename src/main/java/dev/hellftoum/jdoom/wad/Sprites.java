package dev.hellftoum.jdoom.wad;

import java.util.HashMap;
import java.util.Map;

/**
 * Sprites indexés par préfixe (4 lettres) + frame (lettre) + rotation (1..8).
 * Gère la convention Doom : TROOA2A8 = rotation 2 de la frame A, et rotation 8 en miroir.
 */
public final class Sprites {

    public record Frame(Picture picture, boolean flipped) { }

    private final Map<String, Frame[]> frames = new HashMap<>();

    void add(String lumpName, Picture pic) {
        if (lumpName.length() < 6) return;
        String prefix = lumpName.substring(0, 4);
        put(prefix, lumpName.charAt(4), lumpName.charAt(5), pic, false);
        if (lumpName.length() >= 8) {
            put(prefix, lumpName.charAt(6), lumpName.charAt(7), pic, true);
        }
    }

    private void put(String prefix, char frame, char rot, Picture pic, boolean flip) {
        Frame[] rots = frames.computeIfAbsent(prefix + frame, k -> new Frame[8]);
        Frame f = new Frame(pic, flip);
        if (rot == '0') {
            for (int i = 0; i < 8; i++) if (rots[i] == null) rots[i] = f;
        } else {
            int r = rot - '1';
            if (r >= 0 && r < 8) rots[r] = f;
        }
    }

    /** @param rotation 0..7 (0 = vue de face). */
    public Frame get(String prefix, char frame, int rotation) {
        Frame[] rots = frames.get(prefix + frame);
        if (rots == null) throw new IllegalStateException("Sprite manquant : " + prefix + frame);
        Frame f = rots[rotation & 7];
        return f != null ? f : rots[0];
    }

    public boolean has(String prefix, char frame) {
        return frames.containsKey(prefix + frame);
    }
}

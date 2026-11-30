package dev.hellftoum.jdoom.render;

import java.util.HashMap;
import java.util.Map;

/**
 * Apparence au repos des objets de Doom 1 (états "spawn" d'info.c) : préfixe de sprite,
 * séquence de frames, durée d'une frame en tics, plein éclairage, accroché au plafond.
 */
public final class ThingSprites {

    public record Def(String prefix, String frames, int tics, boolean bright, boolean hanging) { }

    private static final Map<Integer, Def> DEFS = new HashMap<>();

    private static void put(int type, String prefix, String frames, int tics, boolean bright) {
        DEFS.put(type, new Def(prefix, frames, tics, bright, false));
    }

    private static void hang(int type, String prefix, String frames, int tics) {
        DEFS.put(type, new Def(prefix, frames, tics, false, true));
    }

    static {
        // monstres (attente)
        put(3004, "POSS", "AB", 10, false);
        put(9, "SPOS", "AB", 10, false);
        put(3001, "TROO", "AB", 10, false);
        put(3002, "SARG", "AB", 10, false);
        put(58, "SARG", "AB", 10, false);
        put(3006, "SKUL", "AB", 10, true);
        put(3005, "HEAD", "A", 10, false);
        put(3003, "BOSS", "AB", 10, false);
        put(16, "CYBR", "AB", 10, false);
        put(7, "SPID", "AB", 10, false);
        // armes
        put(2001, "SHOT", "A", -1, false);
        put(2002, "MGUN", "A", -1, false);
        put(2003, "LAUN", "A", -1, false);
        put(2004, "PLAS", "A", -1, false);
        put(2005, "CSAW", "A", -1, false);
        put(2006, "BFUG", "A", -1, false);
        // munitions
        put(2007, "CLIP", "A", -1, false);
        put(2048, "AMMO", "A", -1, false);
        put(2008, "SHEL", "A", -1, false);
        put(2049, "SBOX", "A", -1, false);
        put(2010, "ROCK", "A", -1, false);
        put(2046, "BROK", "A", -1, false);
        put(2047, "CELL", "A", -1, false);
        put(17, "CELP", "A", -1, false);
        put(8, "BPAK", "A", -1, false);
        // santé, armure, bonus
        put(2011, "STIM", "A", -1, false);
        put(2012, "MEDI", "A", -1, false);
        put(2014, "BON1", "ABCDCB", 6, false);
        put(2015, "BON2", "ABCDCB", 6, false);
        put(2018, "ARM1", "AB", 6, true);
        put(2019, "ARM2", "AB", 6, true);
        put(2013, "SOUL", "ABCDCB", 6, true);
        put(2022, "PINV", "ABCD", 6, true);
        put(2023, "PSTR", "A", -1, true);
        put(2024, "PINS", "ABCD", 6, true);
        put(2025, "SUIT", "A", -1, true);
        put(2026, "PMAP", "ABCDCB", 6, true);
        put(2045, "PVIS", "AB", 6, true);
        // clés
        put(5, "BKEY", "AB", 10, true);
        put(6, "YKEY", "AB", 10, true);
        put(13, "RKEY", "AB", 10, true);
        put(40, "BSKU", "AB", 10, true);
        put(39, "YSKU", "AB", 10, true);
        put(38, "RSKU", "AB", 10, true);
        // décor
        put(2035, "BAR1", "AB", 6, false);
        put(70, "FCAN", "ABC", 4, true);
        put(2028, "COLU", "A", -1, true);
        put(48, "ELEC", "A", -1, false);
        put(30, "COL1", "A", -1, false);
        put(31, "COL2", "A", -1, false);
        put(32, "COL3", "A", -1, false);
        put(33, "COL4", "A", -1, false);
        put(36, "COL5", "AB", 14, false);
        put(37, "COL6", "A", -1, false);
        put(34, "CAND", "A", -1, true);
        put(35, "CBRA", "A", -1, true);
        put(41, "CEYE", "ABCB", 6, true);
        put(42, "FSKU", "ABC", 6, true);
        put(43, "TRE1", "A", -1, false);
        put(47, "SMIT", "A", -1, false);
        put(54, "TRE2", "A", -1, false);
        put(44, "TBLU", "ABCD", 4, true);
        put(45, "TGRN", "ABCD", 4, true);
        put(46, "TRED", "ABCD", 4, true);
        put(55, "SMBT", "ABCD", 4, true);
        put(56, "SMGT", "ABCD", 4, true);
        put(57, "SMRT", "ABCD", 4, true);
        // cadavres et gore au sol
        put(15, "PLAY", "N", -1, false);
        put(18, "POSS", "L", -1, false);
        put(19, "SPOS", "L", -1, false);
        put(20, "TROO", "M", -1, false);
        put(21, "SARG", "N", -1, false);
        put(22, "HEAD", "L", -1, false);
        put(23, "SKUL", "K", -1, false);
        put(10, "PLAY", "W", -1, false);
        put(12, "PLAY", "W", -1, false);
        put(24, "POL5", "A", -1, false);
        put(25, "POL1", "A", -1, false);
        put(26, "POL6", "AB", 6, false);
        put(27, "POL4", "A", -1, false);
        put(28, "POL2", "A", -1, false);
        put(29, "POL3", "AB", 6, false);
        // accrochés au plafond
        hang(49, "GOR1", "ABCB", 10);
        hang(50, "GOR2", "A", -1);
        hang(51, "GOR3", "A", -1);
        hang(52, "GOR4", "A", -1);
        hang(53, "GOR5", "A", -1);
        hang(59, "GOR2", "A", -1);
        hang(60, "GOR4", "A", -1);
        hang(61, "GOR3", "A", -1);
        hang(62, "GOR5", "A", -1);
        hang(63, "GOR1", "ABCB", 10);
    }

    private ThingSprites() { }

    public static Def def(int type) {
        return DEFS.get(type);
    }
}

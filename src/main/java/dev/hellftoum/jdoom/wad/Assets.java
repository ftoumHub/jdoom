package dev.hellftoum.jdoom.wad;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Ressources extraites d'un WAD : palettes, COLORMAP, textures murales, flats,
 * sprites, images d'interface et sons.
 */
public final class Assets {

    public static final int LIGHT_LEVELS = 32;
    /** Colormap d'invulnérabilité (négatif gris). */
    public static final int INVERSE_COLORMAP = 32;

    private final Wad wad;
    /** shade[palette][lumière][indice] → RGB. Palettes 0 normale, 1-8 rouges (dégâts), 9-12 jaunes (bonus). */
    public final int[][][] shade;
    public final int paletteCount;
    private final Map<String, WallTexture> textures = new java.util.LinkedHashMap<>();
    private final Map<String, byte[]> flats = new java.util.LinkedHashMap<>();
    private final Map<String, Picture> pictures = new HashMap<>();
    private final Map<String, Sound> sounds = new HashMap<>();
    public final Sprites sprites = new Sprites();
    private final Map<Picture, Picture> smooth = new java.util.IdentityHashMap<>();

    /** Facteur des images affinées : Scale2x appliqué deux fois. */
    public static final int SMOOTH = 4;

    /** Son DMX : PCM 8 bits non signé. */
    public record Sound(int sampleRate, byte[] samples) { }

    private final byte[] playpalRgb, colormaps;
    private int gamma = -1;

    /**
     * Tables de correction gamma (v_video.c : gammatable[5][256], « Now where did these came
     * from? »). Doom les donne en dur ; la formule {@code 255·((i+1)/256)^(1 − n/8)} les redonne
     * exactement, les 5 × 256 valeurs (vérifié sur linuxdoom-1.10). Même le niveau 0 éclaircit
     * d'un cran : 0 devient 1.
     */
    public static int gammaCorrect(int level, int c) {
        return (int) Math.round(255 * Math.pow((c + 1) / 256.0, 1 - level / 8.0));
    }

    /** Niveaux de gamma : 0 à 4. */
    public static final int GAMMA_LEVELS = 5;

    public int gamma() {
        return gamma;
    }

    /**
     * I_SetPalette avec usegamma : recalcule les couleurs de toutes les palettes. Les tableaux de
     * {@link #shade} gardent leur identité, si bien que ceux qui les tiennent voient le changement.
     */
    public void setGamma(int level) {
        level = Math.clamp(level, 0, GAMMA_LEVELS - 1);
        if (level == gamma) return;
        gamma = level;
        buildShades();
    }

    private void buildShades() {
        int[] g = new int[256];
        for (int i = 0; i < 256; i++) g[i] = gammaCorrect(gamma, i);
        int maps = shade[0].length;
        int[] pal = new int[256];
        for (int p = 0; p < paletteCount; p++) {
            for (int i = 0; i < 256; i++) {
                int o = p * 768 + i * 3;
                pal[i] = g[playpalRgb[o] & 0xFF] << 16 | g[playpalRgb[o + 1] & 0xFF] << 8 | g[playpalRgb[o + 2] & 0xFF];
            }
            for (int l = 0; l < maps; l++) {
                for (int i = 0; i < 256; i++) shade[p][l][i] = pal[colormaps[l * 256 + i] & 0xFF];
            }
        }
    }

    public Assets(Wad wad) {
        this.wad = wad;
        ByteBuffer playpal = wad.require("PLAYPAL");
        paletteCount = playpal.capacity() / 768;
        ByteBuffer colormap = wad.require("COLORMAP");
        int maps = Math.min(34, colormap.capacity() / 256);   // 32 niveaux + invulnérabilité + noir
        shade = new int[paletteCount][maps][256];
        playpalRgb = new byte[paletteCount * 768];
        playpal.get(0, playpalRgb);
        colormaps = new byte[maps * 256];
        colormap.get(0, colormaps);
        setGamma(0);
        loadTextures();
        for (Wad.Lump l : wad.between("F_START", "F_END")) {
            if (l.size() == 4096) {
                byte[] f = new byte[4096];
                wad.slice(l).get(0, f);
                flats.put(l.name(), f);
            }
        }
        for (Wad.Lump l : wad.between("S_START", "S_END")) {
            sprites.add(l.name(), Picture.decode(wad.slice(l)));
        }
    }

    private void loadTextures() {
        ByteBuffer pn = wad.require("PNAMES");
        int n = pn.getInt(0);
        String[] pnames = new String[n];
        for (int i = 0; i < n; i++) pnames[i] = str(pn, 4 + i * 8);
        Picture[] patches = new Picture[n];
        for (String lump : new String[]{"TEXTURE1", "TEXTURE2"}) {
            ByteBuffer t = wad.lump(lump).orElse(null);
            if (t == null) continue;
            int count = t.getInt(0);
            for (int i = 0; i < count; i++) {
                int o = t.getInt(4 + i * 4);
                String name = str(t, o);
                int w = t.getShort(o + 12) & 0xFFFF;
                int h = t.getShort(o + 14) & 0xFFFF;
                int pc = t.getShort(o + 20) & 0xFFFF;
                byte[] px = new byte[w * h];
                boolean[] solid = new boolean[w * h];
                for (int k = 0; k < pc; k++) {
                    int po = o + 22 + k * 10;
                    int ox = t.getShort(po);
                    int oy = t.getShort(po + 2);
                    int idx = t.getShort(po + 4) & 0xFFFF;
                    if (idx >= n) continue;
                    if (patches[idx] == null) {
                        ByteBuffer pb = wad.lump(pnames[idx]).orElse(null);
                        if (pb == null) continue;
                        patches[idx] = Picture.decode(pb);
                    }
                    blit(patches[idx], ox, oy, px, solid, w, h);
                }
                textures.putIfAbsent(name, new WallTexture(name, w, h, px, solid));
            }
        }
    }

    private static void blit(Picture p, int ox, int oy, byte[] dst, boolean[] solid, int w, int h) {
        for (int x = 0; x < p.width(); x++) {
            int dx = ox + x;
            if (dx < 0 || dx >= w) continue;
            for (int y = 0; y < p.height(); y++) {
                int dy = oy + y;
                if (dy < 0 || dy >= h) continue;
                int c = p.at(x, y);
                if (c >= 0) {
                    dst[dx * h + dy] = (byte) c;
                    solid[dx * h + dy] = true;
                }
            }
        }
    }

    private static String str(ByteBuffer b, int pos) {
        byte[] raw = new byte[8];
        b.get(pos, raw);
        int len = 0;
        while (len < 8 && raw[len] != 0) len++;
        return new String(raw, 0, len, StandardCharsets.US_ASCII).toUpperCase();
    }

    public WallTexture texture(String name) {
        WallTexture t = textures.get(name);
        if (t == null) throw new IllegalStateException("Texture manquante : " + name);
        return t;
    }

    // ================================================================== animations (p_spec.c)

    /** Séquences animées de Doom : premier et dernier nom, dans l'ordre du WAD. */
    private static final String[][] ANIMATED_FLATS = {
        {"NUKAGE1", "NUKAGE3"}, {"FWATER1", "FWATER4"}, {"SWATER1", "SWATER4"}, {"LAVA1", "LAVA4"},
        {"BLOOD1", "BLOOD3"}, {"RROCK05", "RROCK08"}, {"SLIME01", "SLIME04"}, {"SLIME05", "SLIME08"},
        {"SLIME09", "SLIME12"}};
    private static final String[][] ANIMATED_TEXTURES = {
        {"BLODGR1", "BLODGR4"}, {"SLADRIP1", "SLADRIP3"}, {"BLODRIP1", "BLODRIP4"}, {"FIREWALA", "FIREWALL"},
        {"GSTFONT1", "GSTFONT3"}, {"FIRELAV3", "FIRELAVA"}, {"FIREMAG1", "FIREMAG3"}, {"FIREBLU1", "FIREBLU2"},
        {"ROCKRED1", "ROCKRED3"}, {"BFALL1", "BFALL4"}, {"SFALL1", "SFALL4"}, {"WFALL1", "WFALL4"},
        {"DBRAIN1", "DBRAIN4"}};

    /** Images d'un flat animé, en commençant par lui-même ; liste à un élément s'il ne l'est pas. */
    public java.util.List<byte[]> flatFrames(String name) {
        return frames(name, flats, ANIMATED_FLATS);
    }

    public java.util.List<WallTexture> textureFrames(String name) {
        return frames(name, textures, ANIMATED_TEXTURES);
    }

    private static <T> java.util.List<T> frames(String name, Map<String, T> all, String[][] seqs) {
        T self = all.get(name);
        if (self == null) return java.util.List.of();
        java.util.List<String> order = new java.util.ArrayList<>(all.keySet());
        for (String[] seq : seqs) {
            int a = order.indexOf(seq[0]), b = order.indexOf(seq[1]), i = order.indexOf(name);
            if (a < 0 || b <= a || i < a || i > b) continue;
            java.util.List<T> out = new java.util.ArrayList<>();
            for (int k = 0; k <= b - a; k++) out.add(all.get(order.get(a + (i - a + k) % (b - a + 1))));
            return out;
        }
        return java.util.List.of(self);
    }

    /** null pour "-" (pas de texture) ou un nom inconnu. */
    public WallTexture textureOrNull(String name) {
        return name == null || name.isEmpty() || name.equals("-") ? null : textures.get(name);
    }

    public byte[] flatOrNull(String name) {
        return flats.get(name);
    }

    public byte[] flat(String name) {
        byte[] f = flats.get(name);
        if (f == null) throw new IllegalStateException("Flat manquant : " + name);
        return f;
    }

    /** Image d'interface (STBAR, PISGA0, STCFN065…), décodée à la demande. */
    public Picture picture(String name) {
        return pictures.computeIfAbsent(name, k -> Picture.decode(wad.require(k)));
    }

    /**
     * La version affinée (×{@link #SMOOTH}, Scale2x deux fois, voir {@link Picture#scale2x}) d'une
     * image de sprite ou d'arme, calculée au premier affichage puis gardée.
     */
    public synchronized Picture smooth(Picture p) {
        return smooth.computeIfAbsent(p, q -> q.scale2x().scale2x());
    }

    public boolean hasPicture(String name) {
        return wad.has(name);
    }

    public Sound sound(String name) {
        return sounds.computeIfAbsent(name, k -> {
            ByteBuffer b = wad.lump(k).orElse(null);
            if (b == null || b.capacity() < 8 || b.getShort(0) != 3) return null;
            int rate = b.getShort(2) & 0xFFFF;
            int count = b.getInt(4);
            // 16 octets de padding de chaque côté dans le format DMX
            int start = 8 + 16, len = Math.max(0, Math.min(count - 32, b.capacity() - start));
            byte[] s = new byte[len];
            b.get(start, s);
            return new Sound(rate, s);
        });
    }
}

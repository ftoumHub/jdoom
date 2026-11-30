package dev.hellftoum.jdoom.wad;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Lecture d'un fichier WAD (IWAD/PWAD) : répertoire de "lumps" nommés. */
public final class Wad {

    public record Lump(String name, int pos, int size) { }

    private final ByteBuffer data;
    private final List<Lump> lumps;
    private final Map<String, Lump> byName = new HashMap<>();

    private Wad(byte[] bytes) {
        this.data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        String ident = new String(bytes, 0, 4, StandardCharsets.US_ASCII);
        if (!ident.equals("IWAD") && !ident.equals("PWAD")) {
            throw new IllegalArgumentException("Pas un fichier WAD : " + ident);
        }
        int count = data.getInt(4);
        int dir = data.getInt(8);
        lumps = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int e = dir + i * 16;
            Lump l = new Lump(name(e + 8), data.getInt(e), data.getInt(e + 4));
            lumps.add(l);
            byName.put(l.name(), l);   // la dernière occurrence gagne, comme dans Doom
        }
    }

    public static Wad open(Path path) throws IOException {
        return new Wad(Files.readAllBytes(path));
    }

    String name(int pos) {
        StringBuilder sb = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            byte b = data.get(pos + i);
            if (b == 0) break;
            sb.append(Character.toUpperCase((char) (b & 0xFF)));
        }
        return sb.toString();
    }

    public boolean has(String name) {
        return byName.containsKey(name);
    }

    public Optional<ByteBuffer> lump(String name) {
        Lump l = byName.get(name);
        return l == null ? Optional.empty() : Optional.of(slice(l));
    }

    public ByteBuffer require(String name) {
        return lump(name).orElseThrow(() -> new IllegalStateException("Lump manquant : " + name));
    }

    public ByteBuffer slice(Lump l) {
        return data.slice(l.pos(), l.size()).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static final java.util.Set<String> MAP_LUMPS = java.util.Set.of(
        "THINGS", "LINEDEFS", "SIDEDEFS", "VERTEXES", "SEGS", "SSECTORS", "NODES", "SECTORS", "REJECT", "BLOCKMAP");

    /** Les lumps qui suivent un marqueur de carte (E1M1, MAP01…), indexés par nom. */
    public Map<String, ByteBuffer> mapLumps(String map) {
        int start = -1;
        for (int i = 0; i < lumps.size(); i++) {
            if (lumps.get(i).name().equals(map)) start = i;
        }
        if (start < 0) throw new IllegalArgumentException("Carte inconnue : " + map);
        Map<String, ByteBuffer> out = new HashMap<>();
        for (int i = start + 1; i < lumps.size() && MAP_LUMPS.contains(lumps.get(i).name()); i++) {
            out.put(lumps.get(i).name(), slice(lumps.get(i)));
        }
        return out;
    }

    /** Noms des cartes présentes (ExMy ou MAPxx), dans l'ordre du WAD. */
    public List<String> mapNames() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i + 1 < lumps.size(); i++) {
            String n = lumps.get(i).name();
            if (lumps.get(i + 1).name().equals("THINGS")
                && (n.matches("E\\dM\\d") || n.matches("MAP\\d\\d"))) out.add(n);
        }
        return out;
    }

    /** Lumps non vides entre deux marqueurs (ex. S_START / S_END), marqueurs imbriqués ignorés. */
    public List<Lump> between(String start, String end) {
        List<Lump> out = new ArrayList<>();
        boolean in = false;
        for (Lump l : lumps) {
            if (l.name().equals(start)) { in = true; continue; }
            if (l.name().equals(end)) { in = false; continue; }
            if (in && l.size() > 0) out.add(l);
        }
        return out;
    }
}

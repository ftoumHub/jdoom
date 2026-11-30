package dev.hellftoum.jdoom.map;

import dev.hellftoum.jdoom.map.DoomMap.Linedef;
import dev.hellftoum.jdoom.map.DoomMap.Node;
import dev.hellftoum.jdoom.map.DoomMap.Sector;
import dev.hellftoum.jdoom.map.DoomMap.Seg;
import dev.hellftoum.jdoom.map.DoomMap.Sidedef;
import dev.hellftoum.jdoom.map.DoomMap.Subsector;
import dev.hellftoum.jdoom.map.DoomMap.Thing;
import dev.hellftoum.jdoom.map.DoomMap.Vertex;
import dev.hellftoum.jdoom.wad.Wad;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Lecture des lumps d'une carte au format Doom (vanilla), avec vérification des références. */
public final class MapLoader {

    private MapLoader() { }

    public static DoomMap load(Wad wad, String name) {
        Map<String, ByteBuffer> l = wad.mapLumps(name);
        List<Vertex> vertices = read(l, "VERTEXES", 4, b -> new Vertex(b.getShort(), b.getShort()));
        List<Linedef> linedefs = read(l, "LINEDEFS", 14, b -> new Linedef(
            u16(b), u16(b), u16(b), u16(b), u16(b), side(u16(b)), side(u16(b))));
        List<Sidedef> sidedefs = read(l, "SIDEDEFS", 30, b -> new Sidedef(
            b.getShort(), b.getShort(), str8(b), str8(b), str8(b), u16(b)));
        List<Sector> sectors = read(l, "SECTORS", 26, b -> new Sector(
            b.getShort(), b.getShort(), str8(b), str8(b), b.getShort(), u16(b), u16(b)));
        List<Thing> things = read(l, "THINGS", 10, b -> new Thing(
            b.getShort(), b.getShort(), b.getShort(), u16(b), u16(b)));
        List<Seg> segs = read(l, "SEGS", 12, b -> new Seg(
            u16(b), u16(b), u16(b), u16(b), u16(b), b.getShort()));
        List<Subsector> subsectors = read(l, "SSECTORS", 4, b -> new Subsector(u16(b), u16(b)));
        List<Node> nodes = read(l, "NODES", 28, b -> new Node(
            b.getShort(), b.getShort(), b.getShort(), b.getShort(),
            new int[]{b.getShort(), b.getShort(), b.getShort(), b.getShort()},
            new int[]{b.getShort(), b.getShort(), b.getShort(), b.getShort()},
            u16(b), u16(b)));

        byte[] reject = null;
        ByteBuffer rj = l.get("REJECT");
        if (rj != null && rj.capacity() > 0) {
            reject = new byte[rj.capacity()];
            rj.get(0, reject);
        }
        DoomMap map = new DoomMap(name, vertices, linedefs, sidedefs, sectors, things, segs, subsectors, nodes, reject);
        validate(map);
        return map;
    }

    private static <T> List<T> read(Map<String, ByteBuffer> lumps, String name, int recordSize,
                                    Function<ByteBuffer, T> parser) {
        ByteBuffer b = lumps.get(name);
        if (b == null) throw new IllegalStateException("Lump de carte manquant : " + name);
        if (b.capacity() % recordSize != 0) {
            throw new IllegalStateException(name + " : taille " + b.capacity() + " non multiple de " + recordSize);
        }
        int n = b.capacity() / recordSize;
        List<T> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            b.position(i * recordSize);
            out.add(parser.apply(b));
        }
        return List.copyOf(out);
    }

    private static int u16(ByteBuffer b) {
        return b.getShort() & 0xFFFF;
    }

    private static int side(int raw) {
        return raw == 0xFFFF ? DoomMap.NO_SIDE : raw;
    }

    private static String str8(ByteBuffer b) {
        byte[] raw = new byte[8];
        b.get(raw);
        int len = 0;
        while (len < 8 && raw[len] != 0) len++;
        return new String(raw, 0, len, StandardCharsets.US_ASCII).toUpperCase();
    }

    private static void validate(DoomMap m) {
        int nv = m.vertices().size(), ns = m.sidedefs().size();
        for (Linedef l : m.linedefs()) {
            check(l.v1() < nv && l.v2() < nv, "linedef → sommet hors limites");
            check(l.front() >= 0 && l.front() < ns, "linedef sans côté avant valide");
            check(l.back() == DoomMap.NO_SIDE || l.back() < ns, "linedef → côté arrière hors limites");
        }
        for (Sidedef s : m.sidedefs()) check(s.sector() < m.sectors().size(), "sidedef → secteur hors limites");
        for (Seg s : m.segs()) check(s.linedef() < m.linedefs().size() && s.v1() < nv && s.v2() < nv, "seg invalide");
        for (Subsector s : m.subsectors()) check(s.firstSeg() + s.segCount() <= m.segs().size(), "sous-secteur invalide");
        for (Node n : m.nodes()) {
            for (int child : new int[]{n.right(), n.left()}) {
                boolean ss = (child & DoomMap.SUBSECTOR_FLAG) != 0;
                int idx = child & ~DoomMap.SUBSECTOR_FLAG;
                check(ss ? idx < m.subsectors().size() : idx < m.nodes().size(), "nœud BSP → enfant hors limites");
            }
        }
    }

    private static void check(boolean ok, String msg) {
        if (!ok) throw new IllegalStateException(msg);
    }
}

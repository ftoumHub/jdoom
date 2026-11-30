package dev.hellftoum.jdoom;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Niveau décrit en ASCII.
 * <pre>
 *  Murs  : #  STARTAN3   S  STONE2    W  BROWN96   M  COMPSTA1   T  TEKWALL4
 *  Vide  : .
 *  Objets: P  joueur     E  imp       B  baril     L  lampadaire
 *          H  medikit    s  stimpack  c  chargeur  A  boîte de balles
 * </pre>
 */
public record Level(GameMap map, double startX, double startY, List<Entity> entities,
                    List<String> wallTextures, String floorFlat, String ceilingFlat) {

    public static final Map<Character, String> WALLS = new LinkedHashMap<>();
    static {
        WALLS.put('#', "STARTAN3");
        WALLS.put('S', "STONE2");
        WALLS.put('W', "BROWN96");
        WALLS.put('M', "COMPSTA1");
        WALLS.put('T', "TEKWALL4");
    }

    public static final String[] E1M1 = {
        "########################",
        "#P.....#.......S.......#",
        "#......#..E....S...E...#",
        "#..c...#...B...S.......#",
        "#......###.#####..LH...#",
        "#....L.....B...........#",
        "####.###...........SSSS#",
        "#......#....E.B....S...#",
        "#..H...#...........S.E.#",
        "#......#WWWW.WWWW..S...#",
        "#..E.......W.W.........#",
        "#..........W.W.....A...#",
        "###.####...W.W..MMMM.MM#",
        "#......#.........M.....#",
        "#..E...#..L..E.B.M..E..#",
        "#......#.........M.....#",
        "#.A....TTTT.TTTTTT..s..#",
        "#..................H...#",
        "#....B.......B.........#",
        "#.....L.E..........E.L.#",
        "#..TT......MMM.........#",
        "#..TT...A..M.M....c....#",
        "#..........MEM...BB....#",
        "########################",
    };

    public static Level parse(String[] rows) {
        int h = rows.length;
        int w = rows[0].length();
        int[] cells = new int[w * h];
        List<String> textures = new ArrayList<>(WALLS.values());
        List<Character> wallChars = new ArrayList<>(WALLS.keySet());
        List<Entity> entities = new ArrayList<>();
        double sx = -1, sy = -1;
        for (int y = 0; y < h; y++) {
            if (rows[y].length() != w) {
                throw new IllegalArgumentException("Ligne " + y + " : largeur " + rows[y].length() + " au lieu de " + w);
            }
            for (int x = 0; x < w; x++) {
                char c = rows[y].charAt(x);
                double cx = x + 0.5, cy = y + 0.5;
                int wall = wallChars.indexOf(c);
                if (wall >= 0) {
                    cells[y * w + x] = wall + 1;
                    continue;
                }
                Entity.Kind kind = switch (c) {
                    case '.' -> null;
                    case 'P' -> { sx = cx; sy = cy; yield null; }
                    case 'E' -> Entity.Kind.IMP;
                    case 'B' -> Entity.Kind.BARREL;
                    case 'L' -> Entity.Kind.LAMP;
                    case 'H' -> Entity.Kind.MEDIKIT;
                    case 's' -> Entity.Kind.STIMPACK;
                    case 'c' -> Entity.Kind.CLIP;
                    case 'A' -> Entity.Kind.AMMOBOX;
                    default -> throw new IllegalArgumentException("Caractère inconnu '" + c + "' en " + x + "," + y);
                };
                if (kind != null) {
                    Entity e = new Entity(kind, cx, cy);
                    e.angle = (x * 7 + y * 3) % 8 * Math.PI / 4;   // orientation initiale variée
                    entities.add(e);
                }
            }
        }
        if (sx < 0) throw new IllegalArgumentException("Pas de départ joueur (P)");
        return new Level(new GameMap(w, h, cells), sx, sy, entities, textures, "FLOOR4_8", "CEIL3_5");
    }
}

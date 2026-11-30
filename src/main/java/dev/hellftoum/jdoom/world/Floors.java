package dev.hellftoum.jdoom.world;

import dev.hellftoum.jdoom.world.World.Result;

/** Sols mobiles et escaliers (p_floor.c). */
final class Floors {

    enum Type {
        LOWER_FLOOR, LOWER_TO_LOWEST, TURBO_LOWER, RAISE_FLOOR, RAISE_TO_NEAREST, RAISE_TO_TEXTURE,
        LOWER_AND_CHANGE, RAISE_24, RAISE_24_AND_CHANGE, RAISE_CRUSH, RAISE_TURBO, RAISE_512
    }

    private Floors() { }

    static final class FloorMove extends World.Mover {
        final World w;
        final boolean down;
        final int dest, speed;
        final boolean crush;
        String newPic;
        int newSpecial = -1;

        FloorMove(World w, int sector, boolean down, int dest, int speed, boolean crush) {
            super(sector);
            this.w = w;
            this.down = down;
            this.dest = dest;
            this.speed = speed;
            this.crush = crush;
        }

        @Override
        public boolean tick() {
            Result r = w.moveFloor(sector, speed, dest, down, crush);
            if (w.tics % 8 == 0) w.sound("DSSTNMOV", sector);
            if (r == Result.PASTDEST) {
                if (newPic != null) w.changeFloorPic(sector, newPic);
                if (newSpecial >= 0) w.special[sector] = newSpecial;
                w.sound("DSPSTOP", sector);
                return true;
            }
            return false;   // bloqué : on attend que la place se libère
        }
    }

    static boolean doFloor(World w, int line, Type type) {
        return doFloorTag(w, w.map.linedefs().get(line).tag(), type, line);
    }

    static boolean doFloorTag(World w, int tag, Type type) {
        return doFloorTag(w, tag, type, -1);
    }

    /** {@code line} sert de modèle pour les changements de flat (-1 : aucun). */
    private static boolean doFloorTag(World w, int tag, Type type, int line) {
        boolean any = false;
        for (int s : w.taggedBy(tag)) {
            if (w.busy(s)) continue;
            any = true;
            int f = w.floorH[s];
            int fs = World.FLOORSPEED;
            FloorMove m = switch (type) {
                case LOWER_FLOOR -> new FloorMove(w, s, true, w.highestFloorSurrounding(s), fs, false);
                case LOWER_TO_LOWEST -> new FloorMove(w, s, true, w.lowestFloorSurrounding(s), fs, false);
                case TURBO_LOWER -> {
                    int d = w.highestFloorSurrounding(s);
                    yield new FloorMove(w, s, true, d != f ? d + 8 : d, fs * 4, false);
                }
                case RAISE_FLOOR, RAISE_CRUSH -> {
                    int d = Math.min(w.lowestCeilingSurrounding(s), w.ceilH[s]);
                    if (type == Type.RAISE_CRUSH) d -= 8;
                    yield new FloorMove(w, s, false, d, fs, type == Type.RAISE_CRUSH);
                }
                case RAISE_TURBO -> new FloorMove(w, s, false, w.nextHighestFloor(s, f), fs * 4, false);
                case RAISE_TO_NEAREST -> new FloorMove(w, s, false, w.nextHighestFloor(s, f), fs, false);
                case RAISE_24 -> new FloorMove(w, s, false, f + 24, fs, false);
                case RAISE_512 -> new FloorMove(w, s, false, f + 512, fs, false);
                case RAISE_TO_TEXTURE -> new FloorMove(w, s, false, f + w.shortestLowerTexture(s), fs, false);
                case RAISE_24_AND_CHANGE -> {
                    FloorMove fm = new FloorMove(w, s, false, f + 24, fs, false);
                    if (line >= 0) {
                        int front = w.frontSectorOf(line);
                        w.changeFloorPic(s, w.floorPic[front]);
                        w.special[s] = w.special[front];
                    }
                    yield fm;
                }
                case LOWER_AND_CHANGE -> {
                    int d = w.lowestFloorSurrounding(s);
                    FloorMove fm = new FloorMove(w, s, true, d, fs, false);
                    // le secteur voisin qui sert de modèle est celui dont le sol est à la destination
                    for (int l : w.sectorLines[s]) {
                        int o = w.otherSector(l, s);
                        if (o >= 0 && w.floorH[o] == d) { fm.newPic = w.floorPic[o]; fm.newSpecial = w.special[o]; break; }
                    }
                    yield fm;
                }
            };
            w.add(m);
        }
        return any;
    }

    /** EV_BuildStairs : chaque marche suivante (même flat, derrière une ligne dont on est devant) monte de plus. */
    static boolean buildStairs(World w, int line, boolean turbo) {
        int stairSize = turbo ? 16 : 8;
        int speed = turbo ? World.FLOORSPEED * 4 : Math.max(1, World.FLOORSPEED / 4);
        boolean any = false;
        for (int s0 : w.tagged(line)) {
            if (w.busy(s0)) continue;
            any = true;
            int sec = s0;
            int height = w.floorH[sec] + stairSize;
            w.add(new FloorMove(w, sec, false, height, speed, false));
            String texture = w.floorPic[sec];
            boolean ok;
            do {
                ok = false;
                for (int l : w.sectorLines[sec]) {
                    if (!w.map.linedefs().get(l).twoSided()) continue;
                    if (w.frontSectorOf(l) != sec) continue;
                    int next = w.backSectorOf(l);
                    if (!w.floorPic[next].equals(texture)) continue;
                    height += stairSize;
                    if (w.busy(next)) continue;
                    sec = next;
                    w.add(new FloorMove(w, sec, false, height, speed, false));
                    ok = true;
                    break;
                }
            } while (ok);
        }
        return any;
    }
}

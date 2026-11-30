package dev.hellftoum.jdoom.world;

import dev.hellftoum.jdoom.world.World.Result;

/** Plates-formes et ascenseurs (p_plats.c) : le sol descend, attend, remonte. */
final class Plats {

    enum Type { PERPETUAL_RAISE, DOWN_WAIT_UP_STAY, RAISE_AND_CHANGE, RAISE_TO_NEAREST_AND_CHANGE, BLAZE_DWUS }

    enum Status { UP, DOWN, WAITING, IN_STASIS }

    private Plats() { }

    static final class Plat extends World.Mover {
        final World w;
        final Type type;
        int speed, low, high, wait, count, tag;
        boolean crush;
        Status status, oldStatus;

        Plat(World w, int sector, Type type) {
            super(sector);
            this.w = w;
            this.type = type;
        }

        @Override
        public boolean tick() {
            switch (status) {
                case UP -> {
                    Result r = w.moveFloor(sector, speed, high, false, crush);
                    if ((type == Type.RAISE_AND_CHANGE || type == Type.RAISE_TO_NEAREST_AND_CHANGE) && w.tics % 8 == 0) {
                        w.sound("DSSTNMOV", sector);
                    }
                    if (r == Result.CRUSHED && !crush) {
                        count = wait;
                        status = Status.DOWN;
                        w.sound("DSPSTART", sector);
                    } else if (r == Result.PASTDEST) {
                        count = wait;
                        status = Status.WAITING;
                        w.sound("DSPSTOP", sector);
                        if (type != Type.PERPETUAL_RAISE) return true;
                    }
                }
                case DOWN -> {
                    if (w.moveFloor(sector, speed, low, true) == Result.PASTDEST) {
                        count = wait;
                        status = Status.WAITING;
                        w.sound("DSPSTOP", sector);
                    }
                }
                case WAITING -> {
                    if (--count > 0) return false;
                    status = w.floorH[sector] == low ? Status.UP : Status.DOWN;
                    w.sound("DSPSTART", sector);
                }
                case IN_STASIS -> { }
            }
            return false;
        }
    }

    /** EV_DoPlat. {@code amount} : montée pour RAISE_AND_CHANGE. */
    static boolean doPlat(World w, int line, Type type, int amount) {
        if (type == Type.PERPETUAL_RAISE) activateInStasis(w, w.map.linedefs().get(line).tag());
        boolean any = false;
        for (int s : w.tagged(line)) {
            if (w.busy(s)) continue;
            any = true;
            Plat p = new Plat(w, s, type);
            p.tag = w.tag[s];
            p.wait = 35 * World.PLATWAIT;
            int floor = w.floorH[s];
            switch (type) {
                case RAISE_TO_NEAREST_AND_CHANGE -> {
                    p.speed = World.PLATSPEED / 2 == 0 ? 1 : World.PLATSPEED / 2;
                    w.changeFloorPic(s, w.floorPic[w.frontSectorOf(line)]);
                    p.high = w.nextHighestFloor(s, floor);
                    p.wait = 0;
                    p.status = Status.UP;
                    w.special[s] = 0;
                    w.sound("DSSTNMOV", s);
                }
                case RAISE_AND_CHANGE -> {
                    p.speed = 1;
                    w.changeFloorPic(s, w.floorPic[w.frontSectorOf(line)]);
                    p.high = floor + amount;
                    p.wait = 0;
                    p.status = Status.UP;
                    w.sound("DSSTNMOV", s);
                }
                case DOWN_WAIT_UP_STAY, BLAZE_DWUS -> {
                    p.speed = World.PLATSPEED * (type == Type.BLAZE_DWUS ? 8 : 4);
                    p.low = Math.min(w.lowestFloorSurrounding(s), floor);
                    p.high = floor;
                    p.status = Status.DOWN;
                    w.sound("DSPSTART", s);
                }
                case PERPETUAL_RAISE -> {
                    p.speed = World.PLATSPEED;
                    p.low = Math.min(w.lowestFloorSurrounding(s), floor);
                    p.high = Math.max(w.highestFloorSurrounding(s), floor);
                    p.status = (w.rng.pRandom() & 1) == 0 ? Status.UP : Status.DOWN;   // P_Random()&1 : 0 = up
                    w.sound("DSPSTART", s);
                }
            }
            w.add(p);
        }
        return any;
    }

    /** Spéciaux 54 / 89 : met en pause les plates-formes perpétuelles de l'étiquette. */
    static void stop(World w, int line) {
        int tag = w.map.linedefs().get(line).tag();
        for (int s = 0; s < w.tag.length; s++) {
            if (w.moverOf(s) instanceof Plat p && p.tag == tag && p.status != Status.IN_STASIS) {
                p.oldStatus = p.status;
                p.status = Status.IN_STASIS;
            }
        }
    }

    static void activateInStasis(World w, int tag) {
        for (int s = 0; s < w.tag.length; s++) {
            if (w.moverOf(s) instanceof Plat p && p.tag == tag && p.status == Status.IN_STASIS) {
                p.status = p.oldStatus;
            }
        }
    }
}

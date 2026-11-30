package dev.hellftoum.jdoom.world;

import dev.hellftoum.jdoom.world.World.Key;
import dev.hellftoum.jdoom.world.World.Result;

/** Portes verticales (p_doors.c) : le plafond du secteur-porte monte et descend. */
final class Doors {

    enum Type { NORMAL, CLOSE30_THEN_OPEN, CLOSE, OPEN, RAISE_IN_5_MINS, BLAZE_RAISE, BLAZE_OPEN, BLAZE_CLOSE }

    private Doors() { }

    static final class Door extends World.Mover {
        final World w;
        Type type;
        int topHeight, speed, direction, topWait, countdown;

        Door(World w, int sector, Type type) {
            super(sector);
            this.w = w;
            this.type = type;
            this.topWait = World.VDOORWAIT;
            this.speed = isBlaze() ? World.VDOORSPEED * 4 : World.VDOORSPEED;
        }

        boolean isBlaze() {
            return type == Type.BLAZE_RAISE || type == Type.BLAZE_OPEN || type == Type.BLAZE_CLOSE;
        }

        @Override
        public boolean tick() {
            switch (direction) {
                case 0 -> {                                   // attente en haut
                    if (--countdown > 0) return false;
                    if (type == Type.BLAZE_RAISE) { direction = -1; w.sound("DSBDCLS", sector); }
                    else if (type == Type.NORMAL) { direction = -1; w.sound("DSDORCLS", sector); }
                    else if (type == Type.CLOSE30_THEN_OPEN) { direction = 1; w.sound("DSDOROPN", sector); }
                }
                case 2 -> {                                   // attente initiale
                    if (--countdown > 0) return false;
                    if (type == Type.RAISE_IN_5_MINS) {
                        direction = 1;
                        type = Type.NORMAL;
                        w.sound("DSDOROPN", sector);
                    }
                }
                case -1 -> {                                  // descente
                    Result r = w.moveCeiling(sector, speed, w.floorH[sector], true);
                    if (r == Result.PASTDEST) {
                        switch (type) {
                            case BLAZE_RAISE, BLAZE_CLOSE -> { w.sound("DSBDCLS", sector); return true; }
                            case NORMAL, CLOSE -> { return true; }
                            case CLOSE30_THEN_OPEN -> { direction = 0; countdown = 35 * 30; }
                            default -> { }
                        }
                    } else if (r == Result.CRUSHED && type != Type.CLOSE && type != Type.BLAZE_CLOSE) {
                        direction = 1;                        // quelqu'un dessous : on rouvre
                        w.sound(isBlaze() ? "DSBDOPN" : "DSDOROPN", sector);
                    }
                }
                case 1 -> {                                   // montée
                    Result r = w.moveCeiling(sector, speed, topHeight, false);
                    if (r == Result.PASTDEST) {
                        switch (type) {
                            case BLAZE_RAISE, NORMAL -> { direction = 0; countdown = topWait; }
                            case CLOSE30_THEN_OPEN, BLAZE_OPEN, OPEN -> { return true; }
                            default -> { }
                        }
                    }
                }
                default -> { }
            }
            return false;
        }
    }

    /** EV_DoDoor : portes des secteurs étiquetés. */
    static boolean doDoor(World w, int line, Type type) {
        return doDoorTag(w, w.map.linedefs().get(line).tag(), type);
    }

    static boolean doDoorTag(World w, int tag, Type type) {
        boolean any = false;
        for (int s : w.taggedBy(tag)) {
            if (w.busy(s)) continue;
            any = true;
            Door d = new Door(w, s, type);
            switch (type) {
                case BLAZE_CLOSE, CLOSE -> {
                    d.topHeight = w.lowestCeilingSurrounding(s) - 4;
                    d.direction = -1;
                    w.sound(type == Type.BLAZE_CLOSE ? "DSBDCLS" : "DSDORCLS", s);
                }
                case CLOSE30_THEN_OPEN -> {
                    d.topHeight = w.ceilH[s];
                    d.direction = -1;
                    w.sound("DSDORCLS", s);
                }
                default -> {
                    d.topHeight = w.lowestCeilingSurrounding(s) - 4;
                    d.direction = 1;
                    if (d.topHeight != w.ceilH[s]) w.sound(d.isBlaze() ? "DSBDOPN" : "DSDOROPN", s);
                }
            }
            w.add(d);
        }
        return any;
    }

    /** EV_VerticalDoor : porte manuelle, le secteur est derrière la ligne. */
    static void verticalDoor(World w, int line) {
        int special = w.lineSpecial[line];
        Key need = switch (special) {
            case 26, 32 -> Key.BLUE;
            case 27, 34 -> Key.YELLOW;
            case 28, 33 -> Key.RED;
            default -> null;
        };
        if (need != null && !w.hasKey(need)) {
            w.say(lockedMessage(need, false));
            w.sound("DSOOF", w.frontSectorOf(line));
            return;
        }
        int s = w.backSectorOf(line);
        if (s < 0) return;
        if (w.moverOf(s) instanceof Door d) {
            if (special == 1 || special == 26 || special == 27 || special == 28 || special == 117) {
                if (d.direction == -1) d.direction = 1;    // elle descendait : on la rouvre
                else d.direction = -1;                     // sinon on la referme
            }
            return;
        }
        if (w.busy(s)) return;
        Type type = switch (special) {
            case 31, 32, 33, 34 -> Type.OPEN;
            case 117 -> Type.BLAZE_RAISE;
            case 118 -> Type.BLAZE_OPEN;
            default -> Type.NORMAL;
        };
        if (type == Type.OPEN || type == Type.BLAZE_OPEN) w.lineSpecial[line] = 0;
        Door d = new Door(w, s, type);
        d.direction = 1;
        d.topHeight = w.lowestCeilingSurrounding(s) - 4;
        w.sound(d.isBlaze() ? "DSBDOPN" : "DSDOROPN", s);
        w.add(d);
    }

    /** Portes à clé actionnées par interrupteur (99, 133-137). */
    static boolean lockedDoor(World w, int line, Key need, Type type) {
        if (!w.hasKey(need)) {
            w.say(lockedMessage(need, true));
            w.sound("DSOOF", w.frontSectorOf(line));
            return false;
        }
        return doDoor(w, line, type);
    }

    static String lockedMessage(Key k, boolean object) {
        String color = switch (k) {
            case BLUE -> "BLEUE";
            case YELLOW -> "JAUNE";
            case RED -> "ROUGE";
        };
        return object ? "IL FAUT UNE CLE " + color + " POUR ACTIVER CET OBJET."
                      : "IL FAUT UNE CLE " + color + " POUR OUVRIR CETTE PORTE.";
    }

    /** Secteur spécial 10 : la porte se ferme 30 s après le début. */
    static Door closeIn30(World w, int s) {
        Door d = new Door(w, s, Type.NORMAL);
        w.special[s] = 0;
        d.direction = 0;
        d.countdown = 30 * 35;
        return d;
    }

    /** Secteur spécial 14 : la porte s'ouvre au bout de 5 minutes. */
    static Door raiseIn5Minutes(World w, int s) {
        Door d = new Door(w, s, Type.RAISE_IN_5_MINS);
        w.special[s] = 0;
        d.direction = 2;
        d.topHeight = w.lowestCeilingSurrounding(s) - 4;
        d.countdown = 5 * 60 * 35;
        return d;
    }
}

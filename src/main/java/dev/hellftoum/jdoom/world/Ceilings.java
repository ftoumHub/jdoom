package dev.hellftoum.jdoom.world;

import dev.hellftoum.jdoom.world.World.Result;

/**
 * Plafonds mobiles et broyeurs (p_ceilng.c). Un broyeur qui rencontre quelque chose ralentit
 * à 1/8 de sa vitesse et l'écrase (dégâts gérés par l'occupant du secteur), comme dans Doom.
 */
final class Ceilings {

    enum Type { LOWER_TO_FLOOR, RAISE_TO_HIGHEST, LOWER_AND_CRUSH, CRUSH_AND_RAISE, FAST_CRUSH_AND_RAISE, SILENT_CRUSH_AND_RAISE }

    private Ceilings() { }

    static final class Ceiling extends World.Mover {
        final World w;
        final Type type;
        int top, bottom, speed, direction, oldDirection, tag;
        /** Ralenti à 1/8 pendant qu'il écrase quelque chose (CEILSPEED / 8). */
        boolean slow;

        Ceiling(World w, int sector, Type type) {
            super(sector);
            this.w = w;
            this.type = type;
        }

        boolean isCrusher() {
            return type == Type.CRUSH_AND_RAISE || type == Type.FAST_CRUSH_AND_RAISE || type == Type.SILENT_CRUSH_AND_RAISE;
        }

        @Override
        public boolean tick() {
            if (direction == 0) return false;                       // en pause
            if (slow && w.tics % 8 != 0) return false;
            if (type != Type.SILENT_CRUSH_AND_RAISE && w.tics % 8 == 0) w.sound("DSSTNMOV", sector);
            if (direction == 1) {
                slow = false;
                if (w.moveCeiling(sector, speed, top, false) == Result.PASTDEST) {
                    if (!isCrusher()) return true;
                    if (type == Type.SILENT_CRUSH_AND_RAISE) w.sound("DSPSTOP", sector);
                    direction = -1;
                }
            } else {
                boolean crushes = isCrusher() || type == Type.LOWER_AND_CRUSH;
                Result r = w.moveCeiling(sector, speed, bottom, true, crushes);
                if (r == Result.PASTDEST) {
                    if (!isCrusher()) return true;
                    if (type == Type.SILENT_CRUSH_AND_RAISE) w.sound("DSPSTOP", sector);
                    direction = 1;
                    slow = false;
                } else if (r == Result.CRUSHED && type != Type.FAST_CRUSH_AND_RAISE && crushes) {
                    slow = true;                                    // Doom ralentit et continue d'écraser
                }
            }
            return false;
        }
    }

    static boolean doCeiling(World w, int line, Type type) {
        int tagValue = w.map.linedefs().get(line).tag();
        if (type == Type.CRUSH_AND_RAISE || type == Type.FAST_CRUSH_AND_RAISE || type == Type.SILENT_CRUSH_AND_RAISE) {
            activateInStasis(w, tagValue);
        }
        boolean any = false;
        for (int s : w.tagged(line)) {
            if (w.busy(s)) continue;
            any = true;
            Ceiling c = new Ceiling(w, s, type);
            c.tag = tagValue;
            c.speed = World.CEILSPEED;
            switch (type) {
                case FAST_CRUSH_AND_RAISE, CRUSH_AND_RAISE, SILENT_CRUSH_AND_RAISE -> {
                    c.top = w.ceilH[s];
                    c.bottom = w.floorH[s] + 8;
                    c.direction = -1;
                    if (type == Type.FAST_CRUSH_AND_RAISE) c.speed *= 2;
                }
                case LOWER_AND_CRUSH -> { c.bottom = w.floorH[s] + 8; c.direction = -1; }
                case LOWER_TO_FLOOR -> { c.bottom = w.floorH[s]; c.direction = -1; }
                case RAISE_TO_HIGHEST -> { c.top = w.highestCeilingSurrounding(s); c.direction = 1; }
            }
            w.add(c);
        }
        return any;
    }

    /** Spéciaux 57 / 74 : arrête les broyeurs de l'étiquette. */
    static boolean stop(World w, int line) {
        int tagValue = w.map.linedefs().get(line).tag();
        boolean any = false;
        for (int s = 0; s < w.tag.length; s++) {
            if (w.moverOf(s) instanceof Ceiling c && c.tag == tagValue && c.direction != 0) {
                c.oldDirection = c.direction;
                c.direction = 0;
                any = true;
            }
        }
        return any;
    }

    static void activateInStasis(World w, int tagValue) {
        for (int s = 0; s < w.tag.length; s++) {
            if (w.moverOf(s) instanceof Ceiling c && c.tag == tagValue && c.direction == 0) {
                c.direction = c.oldDirection;
            }
        }
    }
}

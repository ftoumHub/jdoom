package dev.hellftoum.jdoom.world;

import dev.hellftoum.jdoom.world.Ceilings.Type;
import dev.hellftoum.jdoom.world.World.Key;

import java.util.Set;

/**
 * Table des actions de lignes de Doom 1 : P_UseSpecialLine (S1/SR, portes manuelles)
 * et P_CrossSpecialLine (W1/WR). Les déclencheurs au tir (G1/GR) viendront avec les armes.
 */
final class Specials {

    private Specials() { }

    private static final Set<Integer> WALK = Set.of(
        // W1
        2, 3, 4, 5, 6, 8, 10, 12, 13, 16, 17, 19, 22, 25, 30, 35, 36, 37, 38, 39, 40, 44, 52, 53, 54, 56, 57,
        58, 59, 100, 104, 108, 109, 110, 119, 121, 124, 130, 141,
        // WR
        72, 73, 74, 75, 76, 77, 79, 80, 81, 82, 83, 84, 86, 87, 88, 89, 90, 91, 92, 93, 94, 95, 96, 97, 98,
        105, 106, 107, 120, 128, 129);

    static boolean isWalk(int special) {
        return WALK.contains(special);
    }

    // ================================================================== franchissement

    static void cross(World w, int line, int side) {
        int sp = w.lineSpecial[line];
        boolean once = true;   // W1 : la ligne perd son action
        switch (sp) {
            case 2 -> Doors.doDoor(w, line, Doors.Type.OPEN);
            case 3 -> Doors.doDoor(w, line, Doors.Type.CLOSE);
            case 4 -> Doors.doDoor(w, line, Doors.Type.NORMAL);
            case 5 -> Floors.doFloor(w, line, Floors.Type.RAISE_FLOOR);
            case 6 -> Ceilings.doCeiling(w, line, Type.FAST_CRUSH_AND_RAISE);
            case 8 -> Floors.buildStairs(w, line, false);
            case 10 -> Plats.doPlat(w, line, Plats.Type.DOWN_WAIT_UP_STAY, 0);
            case 12 -> w.lightTurnOn(line, 0);
            case 13 -> w.lightTurnOn(line, 255);
            case 16 -> Doors.doDoor(w, line, Doors.Type.CLOSE30_THEN_OPEN);
            case 17 -> w.startStrobing(line);
            case 19 -> Floors.doFloor(w, line, Floors.Type.LOWER_FLOOR);
            case 22 -> Plats.doPlat(w, line, Plats.Type.RAISE_TO_NEAREST_AND_CHANGE, 0);
            case 25 -> Ceilings.doCeiling(w, line, Type.CRUSH_AND_RAISE);
            case 30 -> Floors.doFloor(w, line, Floors.Type.RAISE_TO_TEXTURE);
            case 35 -> w.lightTurnOn(line, 35);
            case 36 -> Floors.doFloor(w, line, Floors.Type.TURBO_LOWER);
            case 37 -> Floors.doFloor(w, line, Floors.Type.LOWER_AND_CHANGE);
            case 38 -> Floors.doFloor(w, line, Floors.Type.LOWER_TO_LOWEST);
            case 39 -> { if (side == 0) w.teleport(line, side); else return; }
            case 40 -> { Ceilings.doCeiling(w, line, Type.RAISE_TO_HIGHEST); Floors.doFloor(w, line, Floors.Type.LOWER_TO_LOWEST); }
            case 44 -> Ceilings.doCeiling(w, line, Type.LOWER_AND_CRUSH);
            case 52 -> w.exitLevel(false);
            case 53 -> Plats.doPlat(w, line, Plats.Type.PERPETUAL_RAISE, 0);
            case 54 -> Plats.stop(w, line);
            case 56 -> Floors.doFloor(w, line, Floors.Type.RAISE_CRUSH);
            case 57 -> Ceilings.stop(w, line);
            case 58 -> Floors.doFloor(w, line, Floors.Type.RAISE_24);
            case 59 -> Floors.doFloor(w, line, Floors.Type.RAISE_24_AND_CHANGE);
            case 100 -> Floors.buildStairs(w, line, true);
            case 104 -> w.lightsOff(line);
            case 108 -> Doors.doDoor(w, line, Doors.Type.BLAZE_RAISE);
            case 109 -> Doors.doDoor(w, line, Doors.Type.BLAZE_OPEN);
            case 110 -> Doors.doDoor(w, line, Doors.Type.BLAZE_CLOSE);
            case 119 -> Floors.doFloor(w, line, Floors.Type.RAISE_TO_NEAREST);
            case 121 -> Plats.doPlat(w, line, Plats.Type.BLAZE_DWUS, 0);
            case 124 -> w.exitLevel(true);
            case 130 -> Floors.doFloor(w, line, Floors.Type.RAISE_TURBO);
            case 141 -> Ceilings.doCeiling(w, line, Type.SILENT_CRUSH_AND_RAISE);
            default -> {
                once = false;
                switch (sp) {   // WR : répétables
                    case 72 -> Ceilings.doCeiling(w, line, Type.LOWER_AND_CRUSH);
                    case 73 -> Ceilings.doCeiling(w, line, Type.CRUSH_AND_RAISE);
                    case 74 -> Ceilings.stop(w, line);
                    case 75 -> Doors.doDoor(w, line, Doors.Type.CLOSE);
                    case 76 -> Doors.doDoor(w, line, Doors.Type.CLOSE30_THEN_OPEN);
                    case 77 -> Ceilings.doCeiling(w, line, Type.FAST_CRUSH_AND_RAISE);
                    case 79 -> w.lightTurnOn(line, 35);
                    case 80 -> w.lightTurnOn(line, 0);
                    case 81 -> w.lightTurnOn(line, 255);
                    case 82 -> Floors.doFloor(w, line, Floors.Type.LOWER_TO_LOWEST);
                    case 83 -> Floors.doFloor(w, line, Floors.Type.LOWER_FLOOR);
                    case 84 -> Floors.doFloor(w, line, Floors.Type.LOWER_AND_CHANGE);
                    case 86 -> Doors.doDoor(w, line, Doors.Type.OPEN);
                    case 87 -> Plats.doPlat(w, line, Plats.Type.PERPETUAL_RAISE, 0);
                    case 88 -> Plats.doPlat(w, line, Plats.Type.DOWN_WAIT_UP_STAY, 0);
                    case 89 -> Plats.stop(w, line);
                    case 90 -> Doors.doDoor(w, line, Doors.Type.NORMAL);
                    case 91 -> Floors.doFloor(w, line, Floors.Type.RAISE_FLOOR);
                    case 92 -> Floors.doFloor(w, line, Floors.Type.RAISE_24);
                    case 93 -> Floors.doFloor(w, line, Floors.Type.RAISE_24_AND_CHANGE);
                    case 94 -> Floors.doFloor(w, line, Floors.Type.RAISE_CRUSH);
                    case 95 -> Plats.doPlat(w, line, Plats.Type.RAISE_TO_NEAREST_AND_CHANGE, 0);
                    case 96 -> Floors.doFloor(w, line, Floors.Type.RAISE_TO_TEXTURE);
                    case 97 -> w.teleport(line, side);
                    case 98 -> Floors.doFloor(w, line, Floors.Type.TURBO_LOWER);
                    case 105 -> Doors.doDoor(w, line, Doors.Type.BLAZE_RAISE);
                    case 106 -> Doors.doDoor(w, line, Doors.Type.BLAZE_OPEN);
                    case 107 -> Doors.doDoor(w, line, Doors.Type.BLAZE_CLOSE);
                    case 120 -> Plats.doPlat(w, line, Plats.Type.BLAZE_DWUS, 0);
                    case 128 -> Floors.doFloor(w, line, Floors.Type.RAISE_TO_NEAREST);
                    case 129 -> Floors.doFloor(w, line, Floors.Type.RAISE_TURBO);
                    default -> { }
                }
            }
        }
        if (once) w.lineSpecial[line] = 0;
    }

    // ================================================================== utilisation

    static void use(World w, int line) {
        int sp = w.lineSpecial[line];
        switch (sp) {
            // portes manuelles (le secteur est derrière la ligne)
            case 1, 26, 27, 28, 31, 32, 33, 34, 117, 118 -> Doors.verticalDoor(w, line);

            // S1 : interrupteurs à usage unique
            case 7 -> s1(w, line, Floors.buildStairs(w, line, false));
            case 9 -> s1(w, line, false);                                   // donut : pas encore
            case 11 -> { w.changeSwitchTexture(line, false); w.exitLevel(false); }
            case 14 -> s1(w, line, Plats.doPlat(w, line, Plats.Type.RAISE_AND_CHANGE, 32));
            case 15 -> s1(w, line, Plats.doPlat(w, line, Plats.Type.RAISE_AND_CHANGE, 24));
            case 18 -> s1(w, line, Floors.doFloor(w, line, Floors.Type.RAISE_TO_NEAREST));
            case 20 -> s1(w, line, Plats.doPlat(w, line, Plats.Type.RAISE_TO_NEAREST_AND_CHANGE, 0));
            case 21 -> s1(w, line, Plats.doPlat(w, line, Plats.Type.DOWN_WAIT_UP_STAY, 0));
            case 23 -> s1(w, line, Floors.doFloor(w, line, Floors.Type.LOWER_TO_LOWEST));
            case 29 -> s1(w, line, Doors.doDoor(w, line, Doors.Type.NORMAL));
            case 41 -> s1(w, line, Ceilings.doCeiling(w, line, Type.LOWER_TO_FLOOR));
            case 49 -> s1(w, line, Ceilings.doCeiling(w, line, Type.CRUSH_AND_RAISE));
            case 50 -> s1(w, line, Doors.doDoor(w, line, Doors.Type.CLOSE));
            case 51 -> { w.changeSwitchTexture(line, false); w.exitLevel(true); }
            case 55 -> s1(w, line, Floors.doFloor(w, line, Floors.Type.RAISE_CRUSH));
            case 71 -> s1(w, line, Floors.doFloor(w, line, Floors.Type.TURBO_LOWER));
            case 101 -> s1(w, line, Floors.doFloor(w, line, Floors.Type.RAISE_FLOOR));
            case 102 -> s1(w, line, Floors.doFloor(w, line, Floors.Type.LOWER_FLOOR));
            case 103 -> s1(w, line, Doors.doDoor(w, line, Doors.Type.OPEN));
            case 111 -> s1(w, line, Doors.doDoor(w, line, Doors.Type.BLAZE_RAISE));
            case 112 -> s1(w, line, Doors.doDoor(w, line, Doors.Type.BLAZE_OPEN));
            case 113 -> s1(w, line, Doors.doDoor(w, line, Doors.Type.BLAZE_CLOSE));
            case 122 -> s1(w, line, Plats.doPlat(w, line, Plats.Type.BLAZE_DWUS, 0));
            case 127 -> s1(w, line, Floors.buildStairs(w, line, true));
            case 131 -> s1(w, line, Floors.doFloor(w, line, Floors.Type.RAISE_TURBO));
            case 133 -> s1(w, line, Doors.lockedDoor(w, line, Key.BLUE, Doors.Type.BLAZE_OPEN));
            case 135 -> s1(w, line, Doors.lockedDoor(w, line, Key.RED, Doors.Type.BLAZE_OPEN));
            case 137 -> s1(w, line, Doors.lockedDoor(w, line, Key.YELLOW, Doors.Type.BLAZE_OPEN));
            case 140 -> s1(w, line, Floors.doFloor(w, line, Floors.Type.RAISE_512));

            // SR : interrupteurs réutilisables
            case 42 -> sr(w, line, Doors.doDoor(w, line, Doors.Type.CLOSE));
            case 43 -> sr(w, line, Ceilings.doCeiling(w, line, Type.LOWER_TO_FLOOR));
            case 45 -> sr(w, line, Floors.doFloor(w, line, Floors.Type.LOWER_FLOOR));
            case 60 -> sr(w, line, Floors.doFloor(w, line, Floors.Type.LOWER_TO_LOWEST));
            case 61 -> sr(w, line, Doors.doDoor(w, line, Doors.Type.OPEN));
            case 62 -> sr(w, line, Plats.doPlat(w, line, Plats.Type.DOWN_WAIT_UP_STAY, 1));
            case 63 -> sr(w, line, Doors.doDoor(w, line, Doors.Type.NORMAL));
            case 64 -> sr(w, line, Floors.doFloor(w, line, Floors.Type.RAISE_FLOOR));
            case 65 -> sr(w, line, Floors.doFloor(w, line, Floors.Type.RAISE_CRUSH));
            case 66 -> sr(w, line, Plats.doPlat(w, line, Plats.Type.RAISE_AND_CHANGE, 24));
            case 67 -> sr(w, line, Plats.doPlat(w, line, Plats.Type.RAISE_AND_CHANGE, 32));
            case 68 -> sr(w, line, Plats.doPlat(w, line, Plats.Type.RAISE_TO_NEAREST_AND_CHANGE, 0));
            case 69 -> sr(w, line, Floors.doFloor(w, line, Floors.Type.RAISE_TO_NEAREST));
            case 70 -> sr(w, line, Floors.doFloor(w, line, Floors.Type.TURBO_LOWER));
            case 99 -> sr(w, line, Doors.lockedDoor(w, line, Key.BLUE, Doors.Type.BLAZE_OPEN));
            case 114 -> sr(w, line, Doors.doDoor(w, line, Doors.Type.BLAZE_RAISE));
            case 115 -> sr(w, line, Doors.doDoor(w, line, Doors.Type.BLAZE_OPEN));
            case 116 -> sr(w, line, Doors.doDoor(w, line, Doors.Type.BLAZE_CLOSE));
            case 123 -> sr(w, line, Plats.doPlat(w, line, Plats.Type.BLAZE_DWUS, 0));
            case 132 -> sr(w, line, Floors.doFloor(w, line, Floors.Type.RAISE_TURBO));
            case 134 -> sr(w, line, Doors.lockedDoor(w, line, Key.RED, Doors.Type.BLAZE_OPEN));
            case 136 -> sr(w, line, Doors.lockedDoor(w, line, Key.YELLOW, Doors.Type.BLAZE_OPEN));
            case 138 -> { w.lightTurnOn(line, 255); w.changeSwitchTexture(line, true); }
            case 139 -> { w.lightTurnOn(line, 35); w.changeSwitchTexture(line, true); }
            default -> { }
        }
    }

    /** Un interrupteur S1 ne bascule (et ne se désactive) que si l'action a démarré, comme dans Doom. */
    private static void s1(World w, int line, boolean activated) {
        if (activated) w.changeSwitchTexture(line, false);
    }

    private static void sr(World w, int line, boolean activated) {
        if (activated) w.changeSwitchTexture(line, true);
    }
}

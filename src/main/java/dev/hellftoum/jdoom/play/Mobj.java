package dev.hellftoum.jdoom.play;

/**
 * Objet du monde (mobj_t) : monstre, projectile, effet, bonus, décor, et le joueur lui-même.
 * Unités Doom, angles en radians dans le sens trigonométrique.
 */
public final class Mobj implements java.io.Serializable {

    public final MobjType type;
    public double x, y, z;
    public double momX, momY, momZ;
    public double angle;
    public double radius, height;
    public double floorZ, ceilingZ;
    public int sector;
    public int flags;
    public int health;

    public State state;
    public int tics;

    // IA
    public Mobj target;
    /** Pour les projectiles : celui qui a tiré (target dans Doom). */
    public Mobj owner;
    public int moveDir = Enemy.NODIR;
    public int moveCount;
    public int reactionTime;
    public int threshold;
    public boolean removed;

    /** Vrai pour le mobj du joueur. */
    public boolean isPlayer;
    /** Objet de la carte d'où il vient (spawnpoint), pour la réapparition en cauchemar ; null sinon. */
    public dev.hellftoum.jdoom.map.DoomMap.Thing spawnPoint;

    // chaînage dans la grille des objets (bnext, bprev du BLOCKMAP)
    Mobj bnext, bprev;
    int blockCell = -1;

    Mobj(MobjType type, double x, double y, double z) {
        this.type = type;
        this.x = x;
        this.y = y;
        this.z = z;
        this.radius = type.radius;
        this.height = type.height;
        this.flags = type.flags;
        this.health = type.health;
        this.reactionTime = type.reactionTime;
    }

    public boolean has(int flag) {
        return (flags & flag) != 0;
    }

    public boolean alive() {
        return health > 0 && !removed;
    }

    // ------------------------------------------------------------------ rendu

    public String sprite() {
        return state.sprite;
    }

    public char frame() {
        return state.frame;
    }

    public boolean bright() {
        return state.bright;
    }

    public boolean fuzz() {
        return has(MobjType.SHADOW);
    }

    @Override
    public String toString() {
        return type.name + "@" + (int) x + "," + (int) y + " " + state;
    }
}

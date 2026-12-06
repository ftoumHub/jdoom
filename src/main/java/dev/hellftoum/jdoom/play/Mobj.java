package dev.hellftoum.jdoom.play;

/**
 * Objet du monde (mobj_t) : monstre, projectile, effet, bonus, décor, et le joueur lui-même.
 * Unités Doom, angles en radians dans le sens trigonométrique.
 */
public final class Mobj implements java.io.Serializable {

    public final MobjType type;
    public double x, y, z;
    /** Position au début du tic en cours, pour dessiner entre deux tics ({@link #renderX}). */
    public double prevX, prevY, prevZ;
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
        this.prevX = x;
        this.prevY = y;
        this.prevZ = z;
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

    /**
     * Interpolation entre tics (r_main.c des portages à cadence libre, absent de Doom) : la
     * position dessinée à la fraction {@code frac} ∈ [0, 1] du tic, entre le début et la fin du
     * dernier tic joué. Un saut de plus de {@link #SNAP} unités (téléporteur, réapparition) n'est
     * pas interpolé.
     */
    public double renderX(double frac) {
        return snapped() ? x : prevX + (x - prevX) * frac;
    }

    public double renderY(double frac) {
        return snapped() ? y : prevY + (y - prevY) * frac;
    }

    public double renderZ(double frac) {
        return snapped() ? z : prevZ + (z - prevZ) * frac;
    }

    /** Au-delà, un déplacement en un tic est un saut : MAXMOVE (30) et les chutes rapides restent en deçà. */
    static final double SNAP = 64;

    private boolean snapped() {
        return Math.abs(x - prevX) > SNAP || Math.abs(y - prevY) > SNAP || Math.abs(z - prevZ) > SNAP;
    }

    /** Début d'un tic : la position actuelle devient la position de départ. */
    void savePrevious() {
        prevX = x;
        prevY = y;
        prevZ = z;
    }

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

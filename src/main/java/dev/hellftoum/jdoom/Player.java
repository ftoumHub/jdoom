package dev.hellftoum.jdoom;

/** Position, orientation (vecteur direction + plan caméra) et état du joueur. */
public final class Player {

    /** 16 unités Doom. */
    public static final double RADIUS = 0.25;

    public double x;
    public double y;
    public double dirX = 1;
    public double dirY = 0;
    /** Plan caméra perpendiculaire à dir, même longueur → FOV horizontal de 90°, comme Doom. */
    public double planeX = 0;
    public double planeY = 1;

    public int health = 100;
    public int armor = 0;
    public int ammo = 50;
    public static final int MAX_AMMO = 200;

    public Player(double x, double y) {
        this.x = x;
        this.y = y;
    }

    public void rotate(double angle) {
        double c = Math.cos(angle), s = Math.sin(angle);
        double odx = dirX;
        dirX = dirX * c - dirY * s;
        dirY = odx * s + dirY * c;
        double opx = planeX;
        planeX = planeX * c - planeY * s;
        planeY = opx * s + planeY * c;
    }

    /** Glissement le long des murs : on résout X puis Y séparément. */
    public void move(double dx, double dy, Game game) {
        double nx = x + dx;
        if (!game.blocked(nx, y, RADIUS, null)) x = nx;
        double ny = y + dy;
        if (!game.blocked(x, ny, RADIUS, null)) y = ny;
    }

    public boolean isDead() {
        return health <= 0;
    }
}

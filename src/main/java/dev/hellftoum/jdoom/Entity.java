package dev.hellftoum.jdoom;

/** Objet du monde rendu en sprite : monstre, bonus, décor, projectile ou effet. */
public final class Entity {

    public enum Kind {
        //          sprite  rayon  solide tirable
        IMP        ("TROO", 0.31,  true,  true),
        BARREL     ("BAR1", 0.17,  true,  true),
        LAMP       ("COLU", 0.25,  true,  false),
        MEDIKIT    ("MEDI", 0.31,  false, false),
        STIMPACK   ("STIM", 0.31,  false, false),
        CLIP       ("CLIP", 0.31,  false, false),
        AMMOBOX    ("AMMO", 0.31,  false, false),
        FIREBALL   ("BAL1", 0.10,  false, false),
        PUFF       ("PUFF", 0.0,   false, false),
        BLOOD      ("BLUD", 0.0,   false, false);

        public final String sprite;
        public final double radius;
        public final boolean solid;
        public final boolean shootable;

        Kind(String sprite, double radius, boolean solid, boolean shootable) {
            this.sprite = sprite;
            this.radius = radius;
            this.solid = solid;
            this.shootable = shootable;
        }

        public boolean isPickup() {
            return this == MEDIKIT || this == STIMPACK || this == CLIP || this == AMMOBOX;
        }
    }

    public enum State { IDLE, CHASE, ATTACK, PAIN, DYING, DEAD }

    public final Kind kind;
    public double x;
    public double y;
    /** Altitude du pied du sprite, en cases (64 unités). */
    public double z;
    public double vx;
    public double vy;
    /** Orientation, en radians, repère "y vers le haut" de Doom (cf. Renderer). */
    public double angle;
    public State state = State.IDLE;
    public double stateTime;
    public double cooldown;
    public int health;
    public boolean removed;
    public boolean actionDone;
    public double distSq;

    public Entity(Kind kind, double x, double y) {
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.health = switch (kind) {
            case IMP -> 60;
            case BARREL -> 20;
            default -> 1;
        };
        this.cooldown = 1.0;
    }

    public void setState(State s) {
        state = s;
        stateTime = 0;
        actionDone = false;
    }

    public boolean isAlive() {
        return state != State.DYING && state != State.DEAD && !removed;
    }

    public boolean blocks() {
        return kind.solid && isAlive();
    }

    public boolean canBeShot() {
        return kind.shootable && isAlive();
    }
}

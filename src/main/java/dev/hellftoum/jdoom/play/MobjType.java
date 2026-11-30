package dev.hellftoum.jdoom.play;

/** Type d'objet (mobjinfo_t) : états, caractéristiques, sons, drapeaux. Valeurs d'info.c. */
public final class MobjType implements java.io.Serializable {

    /** Tous les types par nom : au chargement d'une sauvegarde, on retrouve l'instance d'info.c. */
    private static final java.util.Map<String, MobjType> BY_NAME = new java.util.HashMap<>();

    // drapeaux (p_mobj.h)
    public static final int SPECIAL = 1, SOLID = 2, SHOOTABLE = 4, NOSECTOR = 8, NOBLOCKMAP = 16,
        AMBUSH = 32, JUSTHIT = 64, JUSTATTACKED = 128, SPAWNCEILING = 256, NOGRAVITY = 512,
        DROPOFF = 0x400, PICKUP = 0x800, NOCLIP = 0x1000, FLOAT = 0x4000, MISSILE = 0x10000,
        DROPPED = 0x20000, SHADOW = 0x40000, NOBLOOD = 0x80000, CORPSE = 0x100000, INFLOAT = 0x200000,
        COUNTKILL = 0x400000, COUNTITEM = 0x800000, SKULLFLY = 0x1000000;

    public final String name;
    public int doomedNum = -1;
    public int spawnState = State.NULL, seeState = State.NULL, painState = State.NULL, meleeState = State.NULL,
        missileState = State.NULL, deathState = State.NULL, xdeathState = State.NULL;
    public int health = 1000, reactionTime = 8, painChance, speed, radius = 20, height = 16, mass = 100, damage;
    public int flags;
    public String seeSound, attackSound, painSound, deathSound, activeSound;
    /** Variantes de son : DSPOSIT1..3 → 3. */
    public int seeVariants = 1, deathVariants = 1;

    MobjType(String name) {
        this.name = name;
        BY_NAME.put(name, this);
    }

    /** Une sauvegarde désigne le type ; on garde l'unique instance (les tests font {@code type == Info.TROOP}). */
    @java.io.Serial
    private Object readResolve() {
        Info.init();
        MobjType t = BY_NAME.get(name);
        if (t == null) throw new IllegalStateException("Type d'objet inconnu : " + name);
        return t;
    }

    public boolean has(int flag) {
        return (flags & flag) != 0;
    }

    @Override
    public String toString() {
        return name;
    }
}

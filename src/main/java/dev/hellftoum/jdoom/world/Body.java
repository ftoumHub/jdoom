package dev.hellftoum.jdoom.world;

/** Ce que le monde a besoin de savoir du joueur (et qu'il peut modifier : téléportation). */
public interface Body {

    double RADIUS = 16;
    double HEIGHT = 56;

    double x();
    double y();
    double z();
    double angle();

    void teleport(double x, double y, double z, double angle);

    /** Corps immobile (rendu d'une carte figée, tests). */
    static Body fixed(double x, double y, double z, double angle) {
        return new Body() {
            public double x() { return x; }
            public double y() { return y; }
            public double z() { return z; }
            public double angle() { return angle; }
            public void teleport(double nx, double ny, double nz, double na) { }
        };
    }
}

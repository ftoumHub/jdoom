package dev.hellftoum.jdoom;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GameTest {

    private static final String[] CORRIDOR = {
        "#########",
        "#P.....E#",
        "#########",
    };

    private static void tics(Game g, int n) {
        Input none = new Input();
        for (int i = 0; i < n; i++) g.update(Game.TIC, none);
    }

    /** Tire jusqu'à ce que la condition soit vraie (cadence réelle du pistolet). */
    private static void shootUntil(Game g, java.util.function.BooleanSupplier done) {
        for (int i = 0; i < 40 && !done.getAsBoolean(); i++) {
            g.refire = false;
            g.fireBullet();
        }
    }

    @Test
    void le_niveau_E1M1_se_charge() {
        Level level = Level.parse(Level.E1M1);
        assertEquals(24, level.map().width());
        assertEquals(24, level.map().height());
        assertTrue(level.entities().stream().anyMatch(e -> e.kind == Entity.Kind.IMP));
        assertFalse(level.map().isWall(level.startX(), level.startY()));
    }

    @Test
    void largeur_incoherente_rejetee() {
        assertThrows(IllegalArgumentException.class, () -> Level.parse(new String[]{"###", "#P", "###"}));
    }

    @Test
    void le_joueur_ne_traverse_pas_les_murs() {
        Game game = new Game(CORRIDOR, 1);
        Player p = game.player;
        for (int i = 0; i < 100; i++) p.move(0, -0.1, game);
        assertTrue(p.y - Player.RADIUS >= 1.0, "y=" + p.y);
    }

    @Test
    void glissement_le_long_du_mur() {
        Game game = new Game(CORRIDOR, 1);
        double x0 = game.player.x;
        game.player.move(0.2, -0.2, game);
        assertTrue(game.player.x > x0);
    }

    @Test
    void lancer_de_rayon_unitaire_donne_la_distance_euclidienne() {
        Game game = new Game(new String[]{"#####", "#P..#", "#####"}, 1);
        assertEquals(2.5, game.map.cast(game.player.x, game.player.y, 1, 0).dist(), 1e-9);
    }

    @Test
    void tirer_finit_par_tuer_l_imp() {
        Game game = new Game(CORRIDOR, 7);
        Entity imp = game.entities.getFirst();
        shootUntil(game, () -> !imp.isAlive());
        assertEquals(Entity.State.DYING, imp.state);
        assertTrue(game.player.ammo < 50);
    }

    @Test
    void un_mur_protege_l_imp() {
        Game game = new Game(new String[]{"#######", "#P.#.E#", "#######"}, 7);
        game.fireBullet();
        assertEquals(60, game.entities.getFirst().health);
    }

    @Test
    void un_baril_explose_et_blesse_l_imp_voisin() {
        Game game = new Game(new String[]{"#########", "#P...BE.#", "#########"}, 7);
        Entity barrel = game.entities.get(0), imp = game.entities.get(1);
        shootUntil(game, () -> !barrel.isAlive());
        tics(game, 12);   // l'explosion survient à la frame C
        assertTrue(imp.health < 60, "santé de l'imp : " + imp.health);
    }

    @Test
    void victoire_quand_tous_les_monstres_sont_morts() {
        Game game = new Game(CORRIDOR, 7);
        game.entities.getFirst().setState(Entity.State.DEAD);
        tics(game, 1);
        assertEquals(Game.Outcome.WON, game.outcome);
    }

    @Test
    void l_imp_se_reveille_approche_et_attaque() {
        Game game = new Game(CORRIDOR, 3);
        Entity imp = game.entities.getFirst();
        double d0 = imp.x - game.player.x;
        tics(game, 35 * 10);
        assertNotEquals(Entity.State.IDLE, imp.state);
        assertTrue(imp.x - game.player.x < d0);
        assertTrue(game.player.health < 100);
    }

    @Test
    void une_boule_de_feu_s_ecrase_sur_un_mur() {
        Game game = new Game(new String[]{"#######", "#P.#.E#", "#######"}, 3);
        Entity ball = new Entity(Entity.Kind.FIREBALL, 4.5, 1.5);
        ball.vx = -5;
        ball.setState(Entity.State.CHASE);
        game.entities.add(ball);
        tics(game, 20);
        assertNotEquals(Entity.State.CHASE, ball.state);
        assertEquals(100, game.player.health);
    }

    @Test
    void ramasser_un_medikit_soigne() {
        Game game = new Game(new String[]{"#####", "#PH.#", "#####"}, 1);
        game.player.health = 50;
        game.player.x = 2.5;
        tics(game, 1);
        assertEquals(75, game.player.health);
        assertTrue(game.bonusCount > 0);
    }

    @Test
    void rotation_des_sprites_vue_de_face_et_de_dos() {
        Entity e = new Entity(Entity.Kind.IMP, 5, 5);
        e.angle = Math.PI;                                   // regarde vers l'ouest
        assertEquals(0, Renderer.rotation(e, 2, 5));         // spectateur à l'ouest : face
        assertEquals(4, Renderer.rotation(e, 8, 5));         // spectateur à l'est : dos
    }
}

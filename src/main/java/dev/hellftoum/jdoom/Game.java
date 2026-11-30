package dev.hellftoum.jdoom;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Logique de jeu, indépendante du rendu. Temps en secondes ; les durées reprennent
 * celles de Doom (1 tic = 1/35 s) quand c'est pertinent.
 */
public final class Game {

    /** Sortie sonore ; positionnée pour atténuer avec la distance. */
    public interface Sfx {
        void play(String lump, double x, double y);

        /** Son sans position (menus, écrans), à plein volume. */
        default void ui(String lump) { }

        Sfx NONE = (l, x, y) -> { };
    }

    public enum Outcome { PLAYING, DEAD, WON }

    public static final double TIC = 1.0 / 35;
    public static final double EYE_HEIGHT = 41 / 64.0;

    private static final double MOVE_SPEED = 3.6;     // cases / s
    private static final double TURN_SPEED = 2.8;     // rad / s
    private static final double IMP_SPEED = 1.6;
    private static final double IMP_SIGHT = 20;
    private static final double FIREBALL_SPEED = 10 * 35 / 64.0;   // 10 unités / tic
    private static final double MELEE_RANGE = 1.15;

    /** Arme : frames du pistolet (tics) — A 4, B 6 (tir + flash), C 4, B 5. */
    private static final int[] PISTOL_TICS = {4, 6, 4, 5};
    private static final char[] PISTOL_FRAMES = {'A', 'B', 'C', 'B'};

    private final String[] levelRows;
    private final Random rng;
    private Sfx sfx = Sfx.NONE;

    public Level level;
    public GameMap map;
    public Player player;
    public List<Entity> entities;
    private final List<Entity> spawned = new ArrayList<>();
    public Outcome outcome;

    /** -1 = arme au repos, sinon temps écoulé dans la séquence de tir. */
    public double weaponTime = -1;
    public boolean refire;
    public double damageCount;
    public double bonusCount;
    public double bobPhase;
    public double bobAmount;
    public double deathTime;
    public double time;
    public String message = "";
    public double messageTime;
    public double hurtFace;
    public boolean automap;

    public Game(String[] levelRows, long seed) {
        this.levelRows = levelRows;
        this.rng = new Random(seed);
        reset();
    }

    public void setSfx(Sfx sfx) {
        this.sfx = sfx;
    }

    public void reset() {
        level = Level.parse(levelRows);
        map = level.map();
        player = new Player(level.startX(), level.startY());
        entities = new ArrayList<>(level.entities());
        outcome = Outcome.PLAYING;
        weaponTime = -1;
        damageCount = bonusCount = deathTime = 0;
        show("TUEZ TOUS LES MONSTRES !");
    }

    public void show(String msg) {
        message = msg;
        messageTime = 4;
    }

    public long enemiesAlive() {
        return entities.stream().filter(e -> e.kind == Entity.Kind.IMP && e.isAlive()).count();
    }

    public long enemiesTotal() {
        return entities.stream().filter(e -> e.kind == Entity.Kind.IMP).count();
    }

    // ================================================================== update

    public void update(double dt, Input in) {
        if (in.consumeAutomapToggle()) automap = !automap;
        if (in.consumeRestart() && outcome != Outcome.PLAYING) {
            reset();
            return;
        }
        time += dt;
        damageCount = Math.max(0, damageCount - dt / TIC);
        bonusCount = Math.max(0, bonusCount - dt / TIC);
        messageTime = Math.max(0, messageTime - dt);
        hurtFace = Math.max(0, hurtFace - dt);

        if (outcome == Outcome.PLAYING) {
            updatePlayer(dt, in);
            updatePickups();
        } else {
            bobAmount = Math.max(0, bobAmount - dt * 4);
            if (outcome == Outcome.DEAD) deathTime += dt;
        }
        updateWeapon(dt, in);

        for (Entity e : entities) {
            if (e.removed) continue;
            e.stateTime += dt;
            switch (e.kind) {
                case IMP -> updateImp(e, dt);
                case FIREBALL -> updateFireball(e, dt);
                case BARREL -> updateBarrel(e);
                case PUFF, BLOOD -> { if (e.stateTime > 0.4) e.removed = true; }
                default -> { }
            }
        }
        entities.addAll(spawned);
        spawned.clear();
        entities.removeIf(e -> e.removed);

        if (outcome == Outcome.PLAYING) {
            if (player.isDead()) {
                outcome = Outcome.DEAD;
                show("VOUS ETES MORT. R POUR RECOMMENCER.");
                messageTime = Double.MAX_VALUE;
            } else if (enemiesAlive() == 0) {
                outcome = Outcome.WON;
                show("NIVEAU TERMINE ! R POUR REJOUER.");
                messageTime = Double.MAX_VALUE;
            }
        }
    }

    private void updatePlayer(double dt, Input in) {
        double speed = MOVE_SPEED * (in.run() ? 1.8 : 1.0) * dt;
        double mx = 0, my = 0;
        if (in.forward())     { mx += player.dirX; my += player.dirY; }
        if (in.backward())    { mx -= player.dirX; my -= player.dirY; }
        if (in.strafeLeft())  { mx += player.dirY; my -= player.dirX; }
        if (in.strafeRight()) { mx -= player.dirY; my += player.dirX; }
        double len = Math.hypot(mx, my);
        double targetBob = 0;
        if (len > 0) {
            player.move(mx / len * speed, my / len * speed, this);
            bobPhase += dt * (in.run() ? 11 : 8);
            targetBob = in.run() ? 1.0 : 0.7;
        }
        bobAmount += (targetBob - bobAmount) * Math.min(1, dt * 8);
        double turn = TURN_SPEED * (in.run() ? 1.3 : 1.0) * dt;
        if (in.turnLeft())  player.rotate(-turn);
        if (in.turnRight()) player.rotate(turn);
    }

    /** Hauteur de l'œil (en cases), avec balancement de la tête, et chute à la mort. */
    public double viewZ() {
        if (outcome == Outcome.DEAD) {
            return Math.max(0.12, EYE_HEIGHT - deathTime * 1.5);
        }
        return EYE_HEIGHT + Math.sin(bobPhase * 2) * 0.035 * bobAmount;
    }

    // ================================================================== arme

    public char weaponFrame() {
        if (weaponTime < 0) return 'A';
        int tic = (int) (weaponTime / TIC), acc = 0;
        for (int i = 0; i < PISTOL_TICS.length; i++) {
            acc += PISTOL_TICS[i];
            if (tic < acc) return PISTOL_FRAMES[i];
        }
        return 'A';
    }

    public boolean muzzleFlash() {
        if (weaponTime < 0) return false;
        int tic = (int) (weaponTime / TIC);
        return tic >= 4 && tic < 11;
    }

    private void updateWeapon(double dt, Input in) {
        boolean wantFire = in.fire() && outcome == Outcome.PLAYING;
        if (weaponTime < 0) {
            if (wantFire) {
                if (player.ammo > 0) {
                    weaponTime = 0;
                } else if (messageTime <= 0) {
                    show("PLUS DE MUNITIONS !");
                }
            } else {
                refire = false;
            }
            return;
        }
        double before = weaponTime;
        weaponTime += dt;
        double shotAt = 4 * TIC;
        if (before < shotAt && weaponTime >= shotAt) {
            fireBullet();
        }
        if (weaponTime >= 19 * TIC) {
            weaponTime = -1;
            if (wantFire && player.ammo > 0) {
                refire = true;
                weaponTime = 0;
            }
        }
    }

    /** Tir instantané (hitscan) avec dispersion après le premier coup, comme le pistolet de Doom. */
    public void fireBullet() {
        if (player.ammo <= 0) return;
        player.ammo--;
        sfx.play("DSPISTOL", player.x, player.y);
        double spread = refire ? (rng.nextDouble() - rng.nextDouble()) * 0.1 : 0;
        double c = Math.cos(spread), s = Math.sin(spread);
        double dx = player.dirX * c - player.dirY * s;
        double dy = player.dirX * s + player.dirY * c;
        double wall = map.cast(player.x, player.y, dx, dy).dist();

        Entity best = null;
        double bestT = wall;
        for (Entity e : entities) {
            if (!e.canBeShot()) continue;
            double ex = e.x - player.x, ey = e.y - player.y;
            double t = ex * dx + ey * dy;
            if (t <= 0.1 || t >= bestT) continue;
            double lateral = Math.abs(ex * dy - ey * dx);
            if (lateral < e.kind.radius + 0.05) {
                best = e;
                bestT = t;
            }
        }
        double hz = viewZ() - 0.1 + rng.nextDouble() * 0.15;
        if (best != null) {
            Entity.Kind fx = best.kind == Entity.Kind.IMP ? Entity.Kind.BLOOD : Entity.Kind.PUFF;
            spawnEffect(fx, player.x + dx * (bestT - 0.2), player.y + dy * (bestT - 0.2), hz);
            damage(best, 5 * (1 + rng.nextInt(3)));
        } else {
            spawnEffect(Entity.Kind.PUFF, player.x + dx * (wall - 0.05), player.y + dy * (wall - 0.05), hz);
        }
    }

    private void spawnEffect(Entity.Kind kind, double x, double y, double z) {
        Entity e = new Entity(kind, x, y);
        e.z = z;
        e.setState(Entity.State.CHASE);
        spawned.add(e);
    }

    // ================================================================== dégâts

    public void damage(Entity e, int amount) {
        if (!e.isAlive()) return;
        e.health -= amount;
        if (e.health <= 0) {
            e.setState(Entity.State.DYING);
            if (e.kind == Entity.Kind.IMP) sfx.play("DSBGDTH1", e.x, e.y);
            if (e.kind == Entity.Kind.BARREL) sfx.play("DSBAREXP", e.x, e.y);
            return;
        }
        if (e.kind == Entity.Kind.IMP) {
            if (e.state == Entity.State.IDLE) wake(e);
            if (rng.nextInt(256) < 200) {         // painchance de l'imp
                e.setState(Entity.State.PAIN);
                sfx.play("DSPOPAIN", e.x, e.y);
            }
        }
    }

    private void hurtPlayer(int amount) {
        if (outcome != Outcome.PLAYING) return;
        player.health = Math.max(0, player.health - amount);
        damageCount = Math.min(100, damageCount + amount);
        hurtFace = 0.6;
        sfx.play(player.isDead() ? "DSPLDETH" : "DSPLPAIN", player.x, player.y);
    }

    /** Dégâts de zone façon Doom : 128 - distance (en unités), si ligne de vue. */
    private void radiusDamage(Entity source) {
        for (Entity e : entities) {
            if (e == source || !e.canBeShot()) continue;
            double d = Math.max(Math.abs(e.x - source.x), Math.abs(e.y - source.y)) * 64 - e.kind.radius * 64;
            int dmg = (int) (128 - Math.max(0, d));
            if (dmg > 0 && map.lineOfSight(source.x, source.y, e.x, e.y)) damage(e, dmg);
        }
        double d = Math.max(Math.abs(player.x - source.x), Math.abs(player.y - source.y)) * 64 - Player.RADIUS * 64;
        int dmg = (int) (128 - Math.max(0, d));
        if (dmg > 0 && map.lineOfSight(source.x, source.y, player.x, player.y)) hurtPlayer(dmg);
    }

    // ================================================================== monstres

    private void wake(Entity e) {
        e.setState(Entity.State.CHASE);
        e.cooldown = 0.5 + rng.nextDouble();
        sfx.play(rng.nextBoolean() ? "DSBGSIT1" : "DSBGSIT2", e.x, e.y);
    }

    private void face(Entity e, double tx, double ty) {
        e.angle = Math.atan2(-(ty - e.y), tx - e.x);   // repère y vers le haut
    }

    private void updateImp(Entity e, double dt) {
        double dx = player.x - e.x, dy = player.y - e.y;
        double dist = Math.hypot(dx, dy);
        boolean playing = outcome == Outcome.PLAYING;
        boolean sees = playing && dist < IMP_SIGHT && map.lineOfSight(e.x, e.y, player.x, player.y);

        switch (e.state) {
            case IDLE -> { if (sees) wake(e); }
            case CHASE -> {
                if (!playing) return;
                face(e, player.x, player.y);
                if (dist > 0.9) {
                    double step = IMP_SPEED * dt;
                    double nx = e.x + dx / dist * step;
                    if (!blocked(nx, e.y, e.kind.radius, e)) e.x = nx;
                    double ny = e.y + dy / dist * step;
                    if (!blocked(e.x, ny, e.kind.radius, e)) e.y = ny;
                }
                e.cooldown -= dt;
                if (e.cooldown <= 0 && sees) e.setState(Entity.State.ATTACK);
                if (rng.nextInt(800) == 0) sfx.play("DSBGACT", e.x, e.y);
            }
            case ATTACK -> {
                face(e, player.x, player.y);
                if (!e.actionDone && e.stateTime >= 16 * TIC) {
                    e.actionDone = true;
                    if (dist < MELEE_RANGE) {
                        sfx.play("DSCLAW", e.x, e.y);
                        hurtPlayer(3 * (1 + rng.nextInt(8)));
                    } else if (playing) {
                        launchFireball(e);
                    }
                }
                if (e.stateTime >= 24 * TIC) {
                    e.setState(Entity.State.CHASE);
                    e.cooldown = 1.0 + rng.nextDouble() * 1.5;
                }
            }
            case PAIN -> { if (e.stateTime >= 6 * TIC) e.setState(Entity.State.CHASE); }
            case DYING -> { if (e.stateTime >= 5 * 6 * TIC) e.setState(Entity.State.DEAD); }
            case DEAD -> { }
        }
    }

    private void launchFireball(Entity imp) {
        double dx = player.x - imp.x, dy = player.y - imp.y;
        double d = Math.hypot(dx, dy);
        Entity b = new Entity(Entity.Kind.FIREBALL, imp.x + dx / d * 0.4, imp.y + dy / d * 0.4);
        b.z = 0.5;
        b.vx = dx / d * FIREBALL_SPEED;
        b.vy = dy / d * FIREBALL_SPEED;
        b.setState(Entity.State.CHASE);
        spawned.add(b);
        sfx.play("DSFIRSHT", imp.x, imp.y);
    }

    private void updateFireball(Entity b, double dt) {
        if (b.state == Entity.State.DYING) {
            if (b.stateTime > 3 * 6 * TIC) b.removed = true;
            return;
        }
        double nx = b.x + b.vx * dt, ny = b.y + b.vy * dt;
        boolean hitPlayer = Math.hypot(player.x - nx, player.y - ny) < Player.RADIUS + b.kind.radius;
        boolean hitThing = false;
        for (Entity e : entities) {
            if (e != b && e.kind == Entity.Kind.BARREL && e.isAlive()
                && Math.hypot(e.x - nx, e.y - ny) < e.kind.radius + b.kind.radius) {
                damage(e, 3 * (1 + rng.nextInt(8)));
                hitThing = true;
            }
        }
        if (hitPlayer && outcome == Outcome.PLAYING) hurtPlayer(3 * (1 + rng.nextInt(8)));
        if (hitPlayer || hitThing || map.isWall(nx, ny)) {
            b.setState(Entity.State.DYING);
            sfx.play("DSFIRXPL", b.x, b.y);
            return;
        }
        b.x = nx;
        b.y = ny;
    }

    private void updateBarrel(Entity e) {
        if (e.state == Entity.State.DYING) {
            if (!e.actionDone && e.stateTime >= 10 * TIC) {   // frame C de BEXP
                e.actionDone = true;
                radiusDamage(e);
            }
            if (e.stateTime >= 5 * 5 * TIC) e.removed = true;
        }
    }

    // ================================================================== bonus

    private void updatePickups() {
        for (Entity e : entities) {
            if (e.removed || !e.kind.isPickup()) continue;
            if (Math.hypot(e.x - player.x, e.y - player.y) > 0.55) continue;
            boolean taken = switch (e.kind) {
                case MEDIKIT -> heal(25, "VOUS AVEZ PRIS UN MEDIKIT.");
                case STIMPACK -> heal(10, "VOUS AVEZ PRIS UN STIMPACK.");
                case CLIP -> addAmmo(10, "VOUS AVEZ PRIS UN CHARGEUR.");
                case AMMOBOX -> addAmmo(50, "VOUS AVEZ PRIS UNE BOITE DE BALLES.");
                default -> false;
            };
            if (taken) {
                e.removed = true;
                bonusCount = Math.min(bonusCount + 6, 24);
                sfx.play("DSITEMUP", player.x, player.y);
            }
        }
    }

    private boolean heal(int amount, String msg) {
        if (player.health >= 100) return false;
        player.health = Math.min(100, player.health + amount);
        show(msg);
        return true;
    }

    private boolean addAmmo(int amount, String msg) {
        if (player.ammo >= Player.MAX_AMMO) return false;
        player.ammo = Math.min(Player.MAX_AMMO, player.ammo + amount);
        show(msg);
        return true;
    }

    // ================================================================== collisions

    public boolean blocked(double x, double y, double r, Entity self) {
        if (map.collides(x, y, r)) return true;
        for (Entity e : entities) {
            if (e == self || !e.blocks()) continue;
            double min = r + e.kind.radius;
            if (Math.abs(e.x - x) < min && Math.abs(e.y - y) < min) return true;
        }
        if (self != null) {
            double min = r + Player.RADIUS;
            if (Math.abs(player.x - x) < min && Math.abs(player.y - y) < min) return true;
        }
        return false;
    }
}

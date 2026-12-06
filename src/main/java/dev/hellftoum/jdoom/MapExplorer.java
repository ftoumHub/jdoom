package dev.hellftoum.jdoom;

import dev.hellftoum.jdoom.map.DoomMap;
import dev.hellftoum.jdoom.map.DoomMap.Linedef;
import dev.hellftoum.jdoom.map.DoomMap.Vertex;
import dev.hellftoum.jdoom.map.MapLoader;
import dev.hellftoum.jdoom.play.GameLevel;
import dev.hellftoum.jdoom.play.PlayerState;
import dev.hellftoum.jdoom.play.Skill;
import dev.hellftoum.jdoom.play.Weapon;
import dev.hellftoum.jdoom.wad.Wad;
import dev.hellftoum.jdoom.world.Body;
import dev.hellftoum.jdoom.world.DoomRandom;
import dev.hellftoum.jdoom.world.World;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Le joueur qui parcourt les cartes du WAD, avec les règles de déplacement de Doom :
 * rayon 16, marche de 24 unités au plus, 56 unités de hauteur libre, gravité.
 * Il actionne les portes et interrupteurs (Espace ou E), tire (Ctrl ou clic gauche), change
 * d'arme (1 à 7), déclenche les lignes qu'il franchit, se laisse porter par les ascenseurs,
 * encaisse les coups (recul) et enchaîne les niveaux à la sortie ; mort, il recommence le niveau.
 */
public final class MapExplorer implements Body {

    public static final double MAX_STEP = 24;
    public static final double VIEW_HEIGHT = 41;
    private static final double GRAVITY = 35 * 35;   // 1 unité / tic²
    private static final double WALK = 300, RUN = 520;   // unités / s
    private static final double TURN = 2.8;

    private final Wad wad;
    private final List<String> mapNames;
    private int mapIndex;

    public DoomMap map;
    public World world;
    public GameLevel level;
    /** Ce que le joueur garde d'un niveau à l'autre : santé, armure, armes, munitions. */
    public PlayerState ps = new PlayerState();
    private double ticAccumulator;
    /** Le hasard de la partie (P_Random) : remis à zéro en début de partie seulement, comme G_InitNew. */
    public DoomRandom rng = new DoomRandom();
    public Skill skill;
    public double x, y, z;
    /** Radians, 0 = est, sens trigonométrique (repère Doom). */
    public double angle;
    /** Pixels (du rendu 640×400) par unité Doom. */
    public double zoom = 0.6;
    public boolean overview;
    public boolean showThings = true;
    public boolean showGrid;
    /** Vue 3D (sinon automap). */
    public boolean view3d = true;
    public boolean showInfo = true;
    public int sectorIndex;
    public int subsectorIndex;
    /** Hauteur de l'œil au-dessus des pieds (41 au repos), lissée lors des marches. */
    public double viewHeight = VIEW_HEIGHT;
    public double bobPhase, bobAmount;
    private double momZ;
    private boolean teleported;
    private double exitTimer = -1;
    private int[] walkLines = new int[0];
    private Game.Sfx sfx = Game.Sfx.NONE;

    private final boolean noMonsters;
    /**
     * Vrai : à la sortie, on enchaîne seul le niveau suivant après un message (exploration,
     * tests). Faux : la sortie reste signalée dans {@code world.exit} et la partie
     * ({@link DoomGame}) passe par l'écran de fin de niveau.
     */
    public boolean autoAdvance = true;
    /** Radians par pixel de souris (sensibilité du menu d'options). */
    public double mouseTurnScale = 0.004;

    public MapExplorer(Wad wad, String startMap) {
        this(wad, startMap, false);
    }

    /** {@code noMonsters} : niveaux sans monstres (option --nomonsters, tests des mécanismes). */
    public MapExplorer(Wad wad, String startMap, boolean noMonsters) {
        this(wad, startMap, noMonsters, Skill.MEDIUM);
    }

    /** G_InitNew : nouvelle partie dans la difficulté donnée. */
    public MapExplorer(Wad wad, String startMap, boolean noMonsters, Skill skill) {
        this(wad, noMonsters, skill);
        int i = mapNames.indexOf(startMap);
        load(i < 0 ? 0 : i);
    }

    /** Sans niveau chargé : pour {@link #restore}. */
    private MapExplorer(Wad wad, boolean noMonsters, Skill skill) {
        this.noMonsters = noMonsters;
        this.skill = skill;
        rng.clear();
        this.wad = wad;
        this.mapNames = wad.mapNames();
    }

    // ================================================================== sauvegarde (G_DoSaveGame, G_DoLoadGame)

    /** L'état complet de la partie en cours, à écrire dans un emplacement de sauvegarde. */
    public SaveGame snapshot(String description, boolean didSecret) {
        return new SaveGame(description, map.name(), skill, didSecret, world, level,
            new double[]{x, y, z, angle, momZ, viewHeight, bobPhase, bobAmount, ticAccumulator});
    }

    /** Reprend une partie sauvegardée : carte relue dans le WAD, état restauré tel quel. */
    public static MapExplorer restore(Wad wad, SaveGame s, boolean noMonsters) {
        MapExplorer ex = new MapExplorer(wad, noMonsters, s.skill);
        ex.mapIndex = Math.max(0, ex.mapNames.indexOf(s.mapName));
        ex.map = MapLoader.load(wad, s.mapName);
        ex.world = s.world;
        ex.world.restore(ex.map, ex);
        ex.level = s.level;
        ex.level.restore(ex);
        ex.ps = s.level.ps;
        ex.rng = s.world.rng;
        double[] p = s.player;
        ex.x = p[0];
        ex.y = p[1];
        ex.z = p[2];
        ex.angle = p[3];
        ex.momZ = p[4];
        ex.viewHeight = p[5];
        ex.bobPhase = p[6];
        ex.bobAmount = p[7];
        ex.ticAccumulator = p[8];
        ex.exitTimer = -1;
        ex.locate();
        ex.findWalkLines();
        return ex;
    }

    public List<String> mapNames() {
        return mapNames;
    }

    public void setSfx(Game.Sfx sfx) {
        this.sfx = sfx;
        world.setSfx(sfx);
        level.setSfx(sfx);
    }

    /** G_PlayerFinishLevel : on garde armes et santé, on perd bonus temporaires et clés. */
    private void finishLevelState() {
        ps.invulnerability = ps.invisibility = ps.ironFeet = ps.infrared = ps.strength = 0;
        ps.allMap = false;
        ps.extraLight = ps.damageCount = ps.bonusCount = 0;
        ps.kills = ps.items = ps.secrets = 0;
        ps.attacker = null;
        ps.flashState = null;
        ps.pendingWeapon = null;
        ps.attackDown = false;
        ps.refire = 0;
    }

    /** Mort : on recommence le niveau en début de partie (pistolet, 100 %). */
    public void restartLevel() {
        ps = new PlayerState();
        load(mapIndex);
    }

    public void load(int index) {
        mapIndex = Math.floorMod(index, mapNames.size());
        map = MapLoader.load(wad, mapNames.get(mapIndex));
        DoomMap.Thing start = map.playerStart();
        x = start.x();
        y = start.y();
        angle = Math.toRadians(start.angle());
        z = map.sectors().get(map.sectorIndexAt(x, y)).floor();
        world = new World(map, this, rng);
        world.setSfx(sfx);
        finishLevelState();
        level = new GameLevel(world, this, ps, skill, noMonsters);
        level.setSfx(sfx);
        ticAccumulator = 0;
        locate();
        viewHeight = VIEW_HEIGHT;
        momZ = 0;
        exitTimer = -1;
        findWalkLines();
    }

    /** Lignes à déclenchement au passage, pour ne tester qu'elles en se déplaçant. */
    private void findWalkLines() {
        List<Integer> walk = new ArrayList<>();
        for (int i = 0; i < map.linedefs().size(); i++) if (world.isWalkSpecial(i)) walk.add(i);
        walkLines = walk.stream().mapToInt(Integer::intValue).toArray();
    }

    public void load(String name) {
        int i = mapNames.indexOf(name);
        load(i < 0 ? 0 : i);
    }

    /** Fraction du tic en cours déjà écoulée, de 0 à 1 : où dessiner entre deux tics. */
    public double ticFraction() {
        return Math.clamp(ticAccumulator / World.TIC, 0, 1);
    }

    // ================================================================== Body

    @Override public double x() { return x; }
    @Override public double y() { return y; }
    @Override public double z() { return z; }
    @Override public double angle() { return angle; }

    @Override
    public void teleport(double nx, double ny, double nz, double nangle) {
        x = nx;
        y = ny;
        z = nz;
        angle = nangle;
        momZ = 0;
        viewHeight = VIEW_HEIGHT;
        teleported = true;
        locate();
    }

    /** Hauteur de l'œil (unités Doom), balancement compris. */
    public double viewZ() {
        return z + viewHeight + Math.sin(bobPhase * 2) * 4 * bobAmount;
    }

    private void locate() {
        subsectorIndex = map.subsectorAt(x, y);
        sectorIndex = map.sectorIndexOfSubsector(subsectorIndex);
    }

    // ================================================================== update

    public void update(double dt, Input in) {
        if (in.consume(KeyEvent.VK_PAGE_DOWN)) load(mapIndex + 1);     // aide à la mise au point
        if (in.consume(KeyEvent.VK_PAGE_UP)) load(mapIndex - 1);
        if (in.consume(KeyEvent.VK_T)) showThings = !showThings;
        if (in.consume(KeyEvent.VK_G)) showGrid = !showGrid;
        if (in.consume(KeyEvent.VK_F)) overview = !overview;
        if (in.consumeAutomapToggle()) view3d = !view3d;
        if (in.consume(KeyEvent.VK_I)) showInfo = !showInfo;
        boolean usePressed = in.consume(KeyEvent.VK_SPACE) | in.consume(KeyEvent.VK_E);
        if (level.playerDead()) {
            level.fireHeld = false;
            if (usePressed) restartLevel();
            step(dt);
            return;
        }
        if (usePressed) world.use();
        level.fireHeld = in.isDown(KeyEvent.VK_CONTROL) || in.mouseFire();
        for (int slot = 1; slot <= 7; slot++) {
            if (in.consume(KeyEvent.VK_0 + slot) || in.consume(KeyEvent.VK_NUMPAD0 + slot)) {
                level.wantedWeapon = Weapon.bySlot(slot, ps.readyWeapon, ps.owned);
            }
        }
        // AZERTY : les chiffres sont sous & é " ' ( - è
        int[] azerty = {KeyEvent.VK_AMPERSAND, 0, KeyEvent.VK_QUOTEDBL, KeyEvent.VK_QUOTE, KeyEvent.VK_LEFT_PARENTHESIS,
            KeyEvent.VK_MINUS, 0};
        for (int i = 0; i < azerty.length; i++) {
            if (azerty[i] != 0 && in.consume(azerty[i])) level.wantedWeapon = Weapon.bySlot(i + 1, ps.readyWeapon, ps.owned);
        }
        turn(in.consumeMouseDx() * mouseTurnScale);

        double zoomFactor = Math.pow(1.15, -in.consumeWheel());
        if (in.isDown(KeyEvent.VK_ADD) || in.isDown(KeyEvent.VK_EQUALS)) zoomFactor *= Math.pow(2, dt * 1.5);
        if (in.isDown(KeyEvent.VK_SUBTRACT) || in.isDown(KeyEvent.VK_MINUS)) zoomFactor /= Math.pow(2, dt * 1.5);
        zoom = Math.clamp(zoom * zoomFactor, 0.05, 4);

        double speed = (in.run() ? RUN : WALK) * dt;
        double cos = Math.cos(angle), sin = Math.sin(angle);
        double mx = 0, my = 0;
        if (in.forward())     { mx += cos; my += sin; }
        if (in.backward())    { mx -= cos; my -= sin; }
        if (in.strafeLeft())  { mx -= sin; my += cos; }
        if (in.strafeRight()) { mx += sin; my -= cos; }
        double len = Math.hypot(mx, my);
        double targetBob = 0;
        if (len > 0) {
            move(mx / len * speed, my / len * speed);
            bobPhase += dt * (in.run() ? 11 : 8);
            targetBob = in.run() ? 1 : 0.7;
        }
        bobAmount += (targetBob - bobAmount) * Math.min(1, dt * 8);
        double turn = TURN * (in.run() ? 1.3 : 1) * dt;
        if (in.turnLeft())  angle += turn;
        if (in.turnRight()) angle -= turn;

        step(dt);
    }

    private void turn(double radians) {
        angle -= radians;
    }

    /** Fait vivre le niveau par tics de 1/35 s, puis gravité et ascenseurs. Séparé pour les tests. */
    public void step(double dt) {
        boolean onGround = z <= world.floorUnder(x, y) + 0.01;
        ticAccumulator += dt;
        while (ticAccumulator >= World.TIC - 1e-9) {
            ticAccumulator -= World.TIC;
            level.tick();
            knockback();
        }
        world.messageTime = Math.max(0, world.messageTime - dt);
        if (onGround && momZ == 0) z = world.floorUnder(x, y);   // collé au sol qui bouge (P_ChangeSector)
        fall(dt);
        locate();
        if (level.playerDead()) {
            viewHeight = Math.max(6, viewHeight - dt * 35);         // P_DeathThink : on s'effondre
            bobAmount = 0;
        }
        checkExit(dt);
    }

    /** Recul reçu des coups (élan du mobj joueur) et rotation imposée par le poing ou la scie. */
    private void knockback() {
        var p = level.player;
        if (p.momX != 0 || p.momY != 0) {
            move(p.momX, p.momY);
            p.momX *= 0xe800 / 65536.0;
            p.momY *= 0xe800 / 65536.0;
            if (Math.abs(p.momX) < 0.0625 && Math.abs(p.momY) < 0.0625) p.momX = p.momY = 0;
        }
        if (!Double.isNaN(level.turnPlayer)) {
            angle = level.turnPlayer;
            level.turnPlayer = Double.NaN;
        }
    }

    /** Gravité vers le sol, et retour progressif de l'œil à 41 (P_CalcHeight). */
    private void fall(double dt) {
        double floor = world.floorUnder(x, y);
        if (z < floor) {
            z = floor;                     // un sol qui monte nous pousse
            momZ = 0;
        } else if (z > floor) {
            momZ -= GRAVITY * dt;
            z += momZ * dt;
            if (z <= floor) {
                if (momZ < -8 * 35) viewHeight -= Math.min(16, -momZ / 35);   // amorti à l'atterrissage
                z = floor;
                momZ = 0;
            }
        } else {
            momZ = 0;
        }
        // le plafond qui descend écrase la vue, pas le joueur
        double room = world.ceilingAbove(x, y) - z - 4;
        viewHeight += (VIEW_HEIGHT - viewHeight) * Math.min(1, dt * 35 / 8) + (viewHeight < VIEW_HEIGHT ? dt * 8 : 0);
        viewHeight = Math.min(Math.min(VIEW_HEIGHT, room), Math.max(VIEW_HEIGHT / 2, viewHeight));
    }

    private void checkExit(double dt) {
        if (world.exit == World.Exit.NONE || !autoAdvance) return;
        if (exitTimer < 0) {
            exitTimer = 1.5;
            world.message = world.exit == World.Exit.SECRET ? "SORTIE SECRETE !" : "NIVEAU TERMINE !";
            world.messageTime = 2;
            return;
        }
        exitTimer -= dt;
        if (exitTimer <= 0) load(nextMap(map.name(), world.exit == World.Exit.SECRET, mapNames));
    }

    /** Enchaînement des niveaux de Doom (G_DoCompleted), y compris les sorties secrètes. */
    public static String nextMap(String current, boolean secret, List<String> names) {
        String next;
        Matcher em = Pattern.compile("E(\\d)M(\\d)").matcher(current);
        Matcher mp = Pattern.compile("MAP(\\d\\d)").matcher(current);
        if (em.matches()) {
            int e = Integer.parseInt(em.group(1)), m = Integer.parseInt(em.group(2));
            if (secret) next = "E" + e + "M9";
            else if (m == 9) next = "E" + e + "M" + new int[]{4, 6, 7, 3}[Math.min(e, 4) - 1];
            else if (m == 8) next = "E" + (e + 1) + "M1";
            else next = "E" + e + "M" + (m + 1);
        } else if (mp.matches()) {
            int n = Integer.parseInt(mp.group(1));
            if (secret) next = n == 15 ? "MAP31" : "MAP32";
            else if (n == 31 || n == 32) next = "MAP16";
            else next = String.format("MAP%02d", n + 1);
        } else {
            next = current;
        }
        return names.contains(next) ? next : names.getFirst();
    }

    // ================================================================== déplacement

    /** Déplacement par petits pas (pas de traversée de ligne), avec glissement sur les axes. */
    public void move(double dx, double dy) {
        int steps = (int) Math.ceil(Math.hypot(dx, dy) / 8);
        teleported = false;
        for (int i = 0; i < steps && !teleported; i++) {
            double sx = dx / steps, sy = dy / steps;
            double ox = x, oy = y;
            if (canMoveTo(x + sx, y + sy)) { x += sx; y += sy; }
            else if (canMoveTo(x + sx, y)) x += sx;
            else if (canMoveTo(x, y + sy)) y += sy;
            else break;
            crossLines(ox, oy);
            if (teleported) break;
            locate();
            double floor = world.floorUnder(x, y);
            if (floor > z) {               // marche montée : l'œil rattrape en douceur
                viewHeight -= floor - z;
                z = floor;
                momZ = 0;
            }
        }
    }

    /** P_CrossSpecialLine : déclenche les lignes W1/WR dont on vient de changer de côté. */
    private void crossLines(double ox, double oy) {
        for (int line : walkLines) {
            if (!world.isWalkSpecial(line)) continue;
            Linedef l = map.linedefs().get(line);
            Vertex a = map.v1(l), b = map.v2(l);
            if (World.segmentsCross(ox, oy, x, y, a.x(), a.y(), b.x(), b.y())) {
                world.crossLine(line, world.side(line, ox, oy));
                if (teleported) return;
            }
        }
    }

    public boolean canMoveTo(double nx, double ny) {
        for (Linedef l : map.linedefs()) {
            Vertex a = map.v1(l), b = map.v2(l);
            if (Math.min(a.x(), b.x()) > nx + RADIUS || Math.max(a.x(), b.x()) < nx - RADIUS
                || Math.min(a.y(), b.y()) > ny + RADIUS || Math.max(a.y(), b.y()) < ny - RADIUS) continue;
            if (distanceToSegment(nx, ny, a.x(), a.y(), b.x(), b.y()) >= RADIUS) continue;
            if (blocks(l)) return false;
        }
        return level == null || !level.thingBlocks(nx, ny);
    }

    /** P_LineOpening : ligne pleine, drapeau "bloquant", passage trop bas ou marche trop haute. */
    public boolean blocks(Linedef l) {
        if (!l.twoSided() || l.has(Linedef.BLOCKING)) return true;
        int f = map.sidedefs().get(l.front()).sector(), b = map.sidedefs().get(l.back()).sector();
        double openTop = Math.min(world.ceilH[f], world.ceilH[b]);
        double openBottom = Math.max(world.floorH[f], world.floorH[b]);
        return openTop - openBottom < HEIGHT
            || openBottom - z > MAX_STEP
            || openTop - z < HEIGHT;
    }

    static double distanceToSegment(double px, double py, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay;
        double len2 = dx * dx + dy * dy;
        double t = len2 == 0 ? 0 : Math.clamp(((px - ax) * dx + (py - ay) * dy) / len2, 0, 1);
        return Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
    }
}

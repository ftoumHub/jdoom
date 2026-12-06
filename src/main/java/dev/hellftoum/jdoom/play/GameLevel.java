package dev.hellftoum.jdoom.play;

import dev.hellftoum.jdoom.Game;
import dev.hellftoum.jdoom.map.DoomMap;
import dev.hellftoum.jdoom.world.Body;
import dev.hellftoum.jdoom.world.DoomRandom;
import dev.hellftoum.jdoom.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Les acteurs d'un niveau (p_mobj.c, p_tick.c) : création des objets de la carte, machine à
 * états, réflexion à chaque tic, et le lien avec le joueur piloté par l'extérieur.
 * <p>
 * Le joueur est un {@link Mobj} comme les autres pour les monstres (cible, collisions,
 * dégâts), mais sa position vient du {@link Body} qui le déplace.
 * <p>
 * Sauvegarde : objets, grille des objets (ordre des chaînages compris, pour que la suite de la
 * partie soit identique), joueur et compteurs sont sérialisés ; la carte, le corps du joueur,
 * le son et les aides (lignes indexées, physique, combat, IA, armes, ramassage) sont
 * reconstruits par {@link #restore}.
 */
public final class GameLevel implements World.Occupancy, java.io.Serializable {

    public final World world;
    public transient DoomMap map;
    public final List<Mobj> mobjs = new ArrayList<>();
    private final List<Mobj> spawned = new ArrayList<>();
    public final Mobj player;
    public final PlayerState ps;
    transient Body body;
    /** Le hasard du jeu (P_Random), celui du monde : une seule suite pour tout le niveau. */
    public final DoomRandom rng;
    public final Skill skill;
    transient Game.Sfx sfx = Game.Sfx.NONE;
    public int levelTime;
    public int totalKills, totalItems;
    /** Dernier bruit entendu dans chaque secteur (soundtarget). */
    final Mobj[] soundTarget;
    /** Commandes du tic : tir, changement d'arme. */
    public boolean fireHeld;
    public Weapon wantedWeapon;
    /** Angle vers lequel le poing ou la tronçonneuse tourne le joueur (NaN : aucun). */
    public double turnPlayer = Double.NaN;

    transient LineGrid grid;
    final ThingGrid things;
    transient Physics physics;
    transient Combat combat;
    transient Enemy enemy;
    transient Weapons weapons;
    transient Pickups pickups;

    private final boolean noMonsters;

    public GameLevel(World world, Body body, PlayerState state) {
        this(world, body, state, Skill.MEDIUM, false);
    }

    /** {@code noMonsters} : comme l'option -nomonsters de Doom. */
    public GameLevel(World world, Body body, PlayerState state, Skill skill, boolean noMonsters) {
        this.noMonsters = noMonsters;
        Info.init();
        this.world = world;
        this.map = world.map;
        this.body = body;
        this.ps = state;
        this.skill = skill;
        this.rng = world.rng;
        this.soundTarget = new Mobj[map.sectors().size()];
        things = new ThingGrid(map);
        helpers();

        player = new Mobj(Info.PLAYER, body.x(), body.y(), body.z());
        player.isPlayer = true;
        player.health = ps.health;
        player.angle = body.angle();
        setState(player, Info.PLAYER.spawnState);
        add(player);
        spawnMapThings();
        attachToWorld();
        weapons.setup();
    }

    private void helpers() {
        grid = new LineGrid(map);
        physics = new Physics(this);
        combat = new Combat(this);
        enemy = new Enemy(this);
        weapons = new Weapons(this);
        pickups = new Pickups(this);
    }

    private void attachToWorld() {
        world.setOccupancy(this);
        world.setTeleportListener((fx, fy, tx, ty, a) -> {
            spawn(Info.TFOG, fx, fy, Double.NaN);
            spawn(Info.TFOG, tx + 20 * Math.cos(a), ty + 20 * Math.sin(a), Double.NaN);
        });
    }

    /** Après le chargement d'une sauvegarde : le monde déjà restauré, le corps du joueur. */
    public void restore(Body body) {
        this.map = world.map;
        this.body = body;
        this.sfx = Game.Sfx.NONE;
        helpers();
        attachToWorld();
    }

    public void setSfx(Game.Sfx sfx) {
        this.sfx = sfx;
    }

    /** P_Random : 0..255, table de m_random.c. */
    int random() {
        return rng.pRandom();
    }

    void sound(String lump, Mobj origin) {
        if (lump != null) sfx.play(lump, origin.x, origin.y);
    }

    // ================================================================== création

    private void spawnMapThings() {
        for (DoomMap.Thing t : map.things()) {
            if (!t.inSinglePlayer(skill.thingFlag())) continue;
            MobjType type = Info.BY_DOOMED_NUM.get(t.type());
            if (type == null) continue;
            if (noMonsters && (type.has(MobjType.COUNTKILL) || type == Info.SKULL)) continue;
            Mobj m = spawn(type, t.x(), t.y(), Double.NaN);
            m.spawnPoint = t;
            m.angle = Math.toRadians(45 * (t.angle() / 45));
            if ((t.flags() & DoomMap.Thing.DEAF) != 0) m.flags |= MobjType.AMBUSH;
            if (m.tics > 0) m.tics = 1 + random() % m.tics;      // désynchronise les animations
            if (type.has(MobjType.COUNTKILL)) totalKills++;
            if (type.has(MobjType.COUNTITEM)) totalItems++;
        }
    }

    /** P_SpawnMobj. {@code z} = NaN : posé au sol (ou au plafond pour les objets accrochés). */
    public Mobj spawn(MobjType type, double x, double y, double z) {
        Mobj m = new Mobj(type, x, y, 0);
        m.sector = map.sectorIndexAt(x, y);
        physics.updateHeights(m);
        if (Double.isNaN(z)) {
            m.z = type.has(MobjType.SPAWNCEILING) ? m.ceilingZ - m.height : m.floorZ;
        } else {
            m.z = z;
        }
        if (skill == Skill.NIGHTMARE) m.reactionTime = 0;     // P_SpawnMobj : pas de temps de réaction
        setState(m, type.spawnState);
        add(m);
        return m;
    }

    private boolean ticking;

    /** Pendant un tic, les nouveaux objets attendent la fin de la boucle ; sinon ils entrent tout de suite. */
    private void add(Mobj m) {
        (ticking ? spawned : mobjs).add(m);
        things.link(m);
    }

    /** P_RemoveMobj. */
    void remove(Mobj m) {
        m.removed = true;
        things.unlink(m);
    }

    /** Range l'objet dans la grille après un changement de position (P_SetThingPosition). */
    void moved(Mobj m) {
        things.link(m);
    }

    // ================================================================== états

    /** P_SetMobjState : entre dans l'état, appelle son action, enchaîne les états de durée nulle. */
    boolean setState(Mobj m, int stateIndex) {
        do {
            if (stateIndex == State.NULL) {
                m.state = State.get(m.type.spawnState);
                remove(m);
                return false;
            }
            State st = State.get(stateIndex);
            m.state = st;
            m.tics = st.tics;
            if (st.fastHalf && skill.fast()) m.tics >>= 1;     // G_InitNew : démons deux fois plus vifs
            if (st.action != Action.NONE) action(m, st.action);
            if (m.removed) return false;
            stateIndex = st.next;
        } while (m.tics == 0);
        return true;
    }

    private void action(Mobj m, Action a) {
        switch (a) {
            case LOOK -> enemy.look(m);
            case CHASE -> enemy.chase(m);
            case FACE -> enemy.faceTarget(m);
            case POS_ATTACK -> enemy.posAttack(m);
            case SPOS_ATTACK -> enemy.sposAttack(m);
            case TROOP_ATTACK -> enemy.troopAttack(m);
            case SARG_ATTACK -> enemy.sargAttack(m);
            case HEAD_ATTACK -> enemy.headAttack(m);
            case BRUIS_ATTACK -> enemy.bruisAttack(m);
            case SKULL_ATTACK -> enemy.skullAttack(m);
            case CYBER_ATTACK -> enemy.cyberAttack(m);
            case SPID_REFIRE -> enemy.spidRefire(m);
            case HOOF -> { sound("DSHOOF", m); enemy.chase(m); }
            case METAL -> { sound("DSMETAL", m); enemy.chase(m); }
            case PAIN -> sound(m.type.painSound, m);
            case SCREAM -> enemy.scream(m);
            case XSCREAM -> sound("DSSLOP", m);
            case FALL -> m.flags &= ~MobjType.SOLID;
            case EXPLODE -> combat.radiusAttack(m, m.owner, 128);
            case BOSS_DEATH -> enemy.bossDeath(m);
            case PLAYER_SCREAM -> sound(m.health < -50 ? "DSPDIEHI" : "DSPLDETH", m);
            case BFG_SPRAY -> combat.bfgSpray(m);
            default -> { }   // actions d'armes : gérées par Weapons
        }
    }

    // ================================================================== tic

    /** Un tic de jeu (P_Ticker) : le monde, le joueur, puis chaque objet. */
    public void tick() {
        ticking = true;
        try {
            tickInner();
        } finally {
            ticking = false;
        }
    }

    private void tickInner() {
        for (Mobj m : mobjs) m.savePrevious();
        ps.savePrevious();
        levelTime++;
        syncPlayerFromBody();
        world.tick();
        weapons.tick();
        pickups.touch();
        sectorDamage();
        for (Mobj m : mobjs) {
            if (m.removed || m.isPlayer) continue;
            think(m);
        }
        mobjs.addAll(spawned);
        spawned.clear();
        mobjs.removeIf(m -> m.removed);
        if (ps.damageCount > 0) ps.damageCount--;
        if (ps.bonusCount > 0) ps.bonusCount--;
        if (ps.messageTics > 0) ps.messageTics--;
        tickPowers();
    }

    /** P_MobjThinker. */
    private void think(Mobj m) {
        if (m.momX != 0 || m.momY != 0 || m.has(MobjType.SKULLFLY)) {
            physics.xyMovement(m);
            if (m.removed) return;
        }
        if (m.z != m.floorZ || m.momZ != 0) {
            physics.zMovement(m);
            if (m.removed) return;
        }
        if (m.tics != -1) {
            m.tics--;
            if (m.tics <= 0) setState(m, m.state.next);
            return;
        }
        // cadavre en cauchemar : réapparition possible au bout de 12 s
        if (!m.has(MobjType.COUNTKILL) || !skill.respawn()) return;
        m.moveCount++;
        if (m.moveCount < 12 * 35) return;
        if ((levelTime & 31) != 0) return;
        if (random() > 4) return;
        nightmareRespawn(m);
    }

    /** P_NightmareRespawn : le monstre revient à son point d'apparition, dans un éclair de téléportation. */
    private void nightmareRespawn(Mobj m) {
        DoomMap.Thing sp = m.spawnPoint;
        if (sp == null) return;
        if (!physics.checkPosition(m, sp.x(), sp.y())) return;       // quelque chose occupe la place
        Mobj fog = spawn(Info.TFOG, m.x, m.y, world.floorH[m.sector]);
        sound("DSTELEPT", fog);
        fog = spawn(Info.TFOG, sp.x(), sp.y(), world.floorH[map.sectorIndexAt(sp.x(), sp.y())]);
        sound("DSTELEPT", fog);
        Mobj mo = spawn(m.type, sp.x(), sp.y(), Double.NaN);
        mo.spawnPoint = sp;
        mo.angle = Math.toRadians(45 * (sp.angle() / 45));
        if ((sp.flags() & DoomMap.Thing.DEAF) != 0) mo.flags |= MobjType.AMBUSH;
        mo.reactionTime = 18;
        remove(m);
    }

    private void syncPlayerFromBody() {
        player.x = body.x();
        player.y = body.y();
        player.z = body.z();
        player.angle = body.angle();
        player.sector = map.sectorIndexAt(player.x, player.y);
        physics.updateHeights(player);
        moved(player);
        player.health = ps.health;
    }

    /** Sols qui blessent (P_PlayerInSpecialSector), tous les 32 tics. */
    private void sectorDamage() {
        if (ps.health <= 0 || player.z > player.floorZ) return;
        int special = world.special[player.sector];
        if ((levelTime & 31) != 0) return;
        switch (special) {
            case 5 -> { if (ps.ironFeet == 0) combat.damage(player, null, null, 10); }
            case 7 -> { if (ps.ironFeet == 0) combat.damage(player, null, null, 5); }
            case 16, 4 -> { if (ps.ironFeet == 0 || random() < 5) combat.damage(player, null, null, 20); }
            case 11 -> {
                combat.damage(player, null, null, 20);
                if (ps.health <= 10) world.exitNow(false);
            }
            default -> { }
        }
    }

    private void tickPowers() {
        if (ps.invulnerability > 0) ps.invulnerability--;
        if (ps.invisibility > 0 && --ps.invisibility == 0) player.flags &= ~MobjType.SHADOW;
        if (ps.ironFeet > 0) ps.ironFeet--;
        if (ps.infrared > 0) ps.infrared--;
        if (ps.strength > 0) ps.strength++;
    }

    /** Bruit d'arme (P_NoiseAlert) : réveille les monstres des secteurs reliés par des ouvertures. */
    void noiseAlert(Mobj target) {
        int n = map.sectors().size();
        int[] seen = new int[n];                  // 0 jamais, 1 + nombre de lignes "soundblock" traversées
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        queue.add(new int[]{player.sector, 0});
        seen[player.sector] = 1;
        while (!queue.isEmpty()) {
            int[] cur = queue.poll();
            int s = cur[0], blocks = cur[1];
            soundTarget[s] = target;
            for (int l : world.sectorLines(s)) {
                DoomMap.Linedef ld = map.linedefs().get(l);
                if (!ld.twoSided()) continue;
                int o = world.otherSector(l, s);
                if (o < 0) continue;
                int top = Math.min(world.ceilH[s], world.ceilH[o]), bottom = Math.max(world.floorH[s], world.floorH[o]);
                if (top - bottom <= 0) continue;               // porte fermée
                int nb = blocks + ((ld.flags() & 64) != 0 ? 1 : 0);
                if (nb >= 2) continue;
                if (seen[o] != 0 && seen[o] <= nb + 1) continue;
                seen[o] = nb + 1;
                queue.add(new int[]{o, nb});
            }
        }
    }

    // ================================================================== occupation des secteurs

    @Override
    public boolean fits(int sector, boolean crush) {
        boolean noFit = false;
        for (Mobj m : mobjs) {
            if (m.removed || m.has(MobjType.NOBLOCKMAP) && !m.has(MobjType.MISSILE)) continue;
            if (!physics.touches(m, sector)) continue;
            boolean onFloor = m.z <= m.floorZ;
            physics.updateHeights(m);
            if (!m.isPlayer) {
                if (onFloor && !m.has(MobjType.NOGRAVITY)) m.z = m.floorZ;
                else if (m.z + m.height > m.ceilingZ) m.z = Math.max(m.floorZ, m.ceilingZ - m.height);
            }
            double floor = m.isPlayer ? Math.max(m.floorZ, body.z()) : m.floorZ;
            if (m.ceilingZ - floor >= m.height) continue;
            if (!m.isPlayer && m.health <= 0 && m.has(MobjType.CORPSE)) {      // cadavre écrasé : bouillie
                m.state = State.get(gibsState());
                m.tics = -1;
                m.height = 0;
                m.radius = 0;
                m.flags &= ~MobjType.SOLID;
                continue;
            }
            if (m.has(MobjType.DROPPED)) { remove(m); continue; }
            if (!m.has(MobjType.SHOOTABLE)) continue;
            noFit = true;
            if (crush && (levelTime & 3) == 0) {
                combat.damage(m, null, null, 10);
                Mobj b = spawn(Info.BLOOD, m.x, m.y, m.z + m.height / 2);
                b.momX = (random() - random()) / 16.0;
                b.momY = (random() - random()) / 16.0;
            }
        }
        return !noFit;
    }

    private static int gibs = -1;

    private static int gibsState() {
        if (gibs < 0) gibs = State.seq("POL5 A-1", State.NULL);
        return gibs;
    }

    // ================================================================== accès pour le joueur et le rendu

    /** Un objet solide empêche-t-il le joueur d'aller en (x, y) ? */
    public boolean thingBlocks(double x, double y) {
        return physics.thingAt(player, x, y) != null;
    }

    /** P_CheckSight entre deux objets (REJECT puis hauteurs des ouvertures). */
    public boolean canSee(Mobj from, Mobj to) {
        return combat.checkSight(from, to);
    }

    /** Tous les monstres voient le joueur (A_Look réussi partout) : pour les mesures de charge. */
    public void wakeAll() {
        for (Mobj m : mobjs) {
            if (m.isPlayer || !m.alive() || !m.has(MobjType.COUNTKILL) || m.type.seeState == State.NULL) continue;
            m.target = player;
            setState(m, m.type.seeState);
        }
    }

    public boolean playerDead() {
        return ps.health <= 0;
    }

    public void useLine() {
        if (!playerDead()) world.use();
    }

    /** Le joueur a franchi des lignes en se déplaçant : déclenche les objets ramassés au passage, etc. */
    public Body playerBody() {
        return body;
    }
}

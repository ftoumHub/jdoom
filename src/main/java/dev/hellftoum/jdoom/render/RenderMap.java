package dev.hellftoum.jdoom.render;

import dev.hellftoum.jdoom.map.DoomMap;
import dev.hellftoum.jdoom.map.DoomMap.Linedef;
import dev.hellftoum.jdoom.map.DoomMap.Seg;
import dev.hellftoum.jdoom.map.DoomMap.Vertex;
import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.WallTexture;
import dev.hellftoum.jdoom.world.Body;
import dev.hellftoum.jdoom.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Carte "précompilée" pour le rendu : tableaux plats des segs, textures et flats résolus.
 * Lumières et décalages sont ceux du {@link World} (mêmes tableaux) ; les hauteurs sont recopiées
 * à chaque image par {@link #interpolate}, entre le début et la fin du dernier tic ; les changements de texture (interrupteurs, sols qui changent) arrivent par
 * {@link World.Listener}.
 */
public final class RenderMap implements World.Listener {

    public static final String SKY_FLAT = "F_SKY1";
    static final int LOWER_UNPEGGED = 16;
    static final int UPPER_UNPEGGED = 8;

    public final DoomMap map;
    public final World world;
    private final Assets assets;
    private final byte[] fallbackFlat = new byte[64 * 64];

    // segs (géométrie fixe)
    final int segCount;
    final double[] ax, ay, bx, by, length, segOffset, rowOffset;
    final int[] segSide, frontSector, backSector, lineFlags, lightDelta;
    final WallTexture[] upper, lower, middle;
    private final List<List<Integer>> segsOfSide = new ArrayList<>();

    // secteurs : hauteurs dessinées (interpolées), lumière et décalages du monde
    final double[] floorH, ceilH;
    final int[] light, sideX, prevSideX;
    private double frac = 1;
    final byte[][] floorFlat, ceilFlat;
    final boolean[] skyCeil;

    // BSP
    final DoomMap.Node[] nodes;
    final int[] ssFirst, ssCount;

    // animations : null si statique
    private final byte[][][] floorAnim, ceilAnim;
    private final WallTexture[][] upperAnim, lowerAnim, middleAnim;

    /** Ciel de l'épisode : SKY1 à SKY4 (Doom 1), SKY1 à SKY3 selon le numéro (Doom 2). */
    final WallTexture sky;

    /** Carte figée, vue depuis le départ (tests, captures). */
    public RenderMap(DoomMap map, Assets assets) {
        this(new World(map, Body.fixed(map.playerStart().x(), map.playerStart().y(), 0, 0)), assets);
    }

    public RenderMap(World world, Assets assets) {
        this.world = world;
        this.map = world.map;
        this.assets = assets;
        int ns = map.sectors().size();
        floorH = new double[ns];
        ceilH = new double[ns];
        light = world.light;
        sideX = world.sideXOffset;
        prevSideX = world.prevSideXOffset;
        interpolate(1);
        floorFlat = new byte[ns][];
        ceilFlat = new byte[ns][];
        skyCeil = new boolean[ns];
        floorAnim = new byte[ns][][];
        ceilAnim = new byte[ns][][];
        for (int i = 0; i < ns; i++) sectorChanged(i);

        List<Seg> segs = map.segs();
        segCount = segs.size();
        ax = new double[segCount]; ay = new double[segCount];
        bx = new double[segCount]; by = new double[segCount];
        length = new double[segCount]; segOffset = new double[segCount]; rowOffset = new double[segCount];
        segSide = new int[segCount]; frontSector = new int[segCount]; backSector = new int[segCount];
        lineFlags = new int[segCount]; lightDelta = new int[segCount];
        upper = new WallTexture[segCount]; lower = new WallTexture[segCount]; middle = new WallTexture[segCount];
        upperAnim = new WallTexture[segCount][]; lowerAnim = new WallTexture[segCount][]; middleAnim = new WallTexture[segCount][];
        for (int i = 0; i < map.sidedefs().size(); i++) segsOfSide.add(new ArrayList<>());
        for (int i = 0; i < segCount; i++) {
            Seg s = segs.get(i);
            Vertex a = map.vertices().get(s.v1()), b = map.vertices().get(s.v2());
            Linedef l = map.linedefs().get(s.linedef());
            int sideIdx = s.side() == 0 ? l.front() : l.back();
            int otherIdx = s.side() == 0 ? l.back() : l.front();
            ax[i] = a.x(); ay[i] = a.y(); bx[i] = b.x(); by[i] = b.y();
            length[i] = Math.hypot(b.x() - a.x(), b.y() - a.y());
            segOffset[i] = s.offset();
            segSide[i] = sideIdx;
            rowOffset[i] = map.sidedefs().get(sideIdx).yOffset();
            frontSector[i] = map.sidedefs().get(sideIdx).sector();
            backSector[i] = otherIdx == DoomMap.NO_SIDE ? -1 : map.sidedefs().get(otherIdx).sector();
            lineFlags[i] = l.flags();
            // "fake contrast" : murs est-ouest plus sombres, nord-sud plus clairs
            Vertex lv1 = map.v1(l), lv2 = map.v2(l);
            lightDelta[i] = lv1.y() == lv2.y() ? -1 : lv1.x() == lv2.x() ? 1 : 0;
            segsOfSide.get(sideIdx).add(i);
            resolveSegTextures(i);
        }

        sky = assets.textureOrNull(skyName(map.name()));
        nodes = map.nodes().toArray(DoomMap.Node[]::new);
        int nss = map.subsectors().size();
        ssFirst = new int[nss];
        ssCount = new int[nss];
        for (int i = 0; i < nss; i++) {
            ssFirst[i] = map.subsectors().get(i).firstSeg();
            ssCount[i] = map.subsectors().get(i).segCount();
        }
        world.setListener(this);
    }

    /**
     * Hauteurs des sols et plafonds à la fraction {@code frac} ∈ [0, 1] du dernier tic : 0 au
     * début, 1 à la fin (l'état du monde tel quel). Portes, ascenseurs et murs qui défilent
     * glissent ainsi entre deux tics au lieu d'avancer par sauts de 35 Hz.
     */
    public void interpolate(double frac) {
        this.frac = frac;
        int[] f = world.floorH, c = world.ceilH, pf = world.prevFloorH, pc = world.prevCeilH;
        for (int i = 0; i < floorH.length; i++) {
            floorH[i] = pf[i] + (f[i] - pf[i]) * frac;
            ceilH[i] = pc[i] + (c[i] - pc[i]) * frac;
        }
    }

    /** Sol dessiné du secteur moins sol réel : de combien la vue doit suivre un ascenseur. */
    public double floorLag(int sector) {
        return floorH[sector] - world.floorH[sector];
    }

    /** Coordonnée de texture au début du seg : décalage du seg + décalage (animé, interpolé) du côté. */
    double uStart(int seg) {
        int side = segSide[seg];
        return segOffset[seg] + prevSideX[side] + (sideX[side] - prevSideX[side]) * frac;
    }

    private void resolveSegTextures(int i) {
        int side = segSide[i];
        upper[i] = assets.textureOrNull(world.sideUpper[side]);
        lower[i] = assets.textureOrNull(world.sideLower[side]);
        middle[i] = assets.textureOrNull(world.sideMiddle[side]);
        upperAnim[i] = animatedTex(assets.textureFrames(world.sideUpper[side]));
        lowerAnim[i] = animatedTex(assets.textureFrames(world.sideLower[side]));
        middleAnim[i] = animatedTex(assets.textureFrames(world.sideMiddle[side]));
    }

    @Override
    public void sidedefChanged(int sidedef) {
        for (int seg : segsOfSide.get(sidedef)) resolveSegTextures(seg);
    }

    @Override
    public void sectorChanged(int i) {
        skyCeil[i] = world.ceilPic[i].equals(SKY_FLAT);
        floorFlat[i] = orElse(assets.flatOrNull(world.floorPic[i]), fallbackFlat);
        ceilFlat[i] = orElse(assets.flatOrNull(world.ceilPic[i]), fallbackFlat);
        floorAnim[i] = animated(assets.flatFrames(world.floorPic[i]));
        ceilAnim[i] = animated(assets.flatFrames(world.ceilPic[i]));
    }

    static String skyName(String mapName) {
        if (mapName.matches("E\\dM\\d")) return "SKY" + mapName.charAt(1);
        int n = Integer.parseInt(mapName.substring(3));
        return n < 12 ? "SKY1" : n < 21 ? "SKY2" : "SKY3";
    }

    /** Avance les flats et textures animés (8 tics par image, comme Doom). */
    void animate(double time) {
        int f = (int) (time * 35 / 8);
        for (int i = 0; i < floorAnim.length; i++) {
            if (floorAnim[i] != null) floorFlat[i] = floorAnim[i][f % floorAnim[i].length];
            if (ceilAnim[i] != null) ceilFlat[i] = ceilAnim[i][f % ceilAnim[i].length];
        }
        for (int i = 0; i < segCount; i++) {
            if (upperAnim[i] != null) upper[i] = upperAnim[i][f % upperAnim[i].length];
            if (lowerAnim[i] != null) lower[i] = lowerAnim[i][f % lowerAnim[i].length];
            if (middleAnim[i] != null) middle[i] = middleAnim[i][f % middleAnim[i].length];
        }
    }

    private static byte[][] animated(List<byte[]> frames) {
        return frames.size() > 1 ? frames.toArray(byte[][]::new) : null;
    }

    private static WallTexture[] animatedTex(List<WallTexture> frames) {
        return frames.size() > 1 ? frames.toArray(WallTexture[]::new) : null;
    }

    private static byte[] orElse(byte[] v, byte[] d) {
        return v != null ? v : d;
    }
}

package dev.hellftoum.jdoom.ui;

import dev.hellftoum.jdoom.render.Screen;

/**
 * L'écran de fin de niveau de Doom 1 (wi_stuff.c) : pourcentages de monstres, objets et secrets
 * qui défilent au son du pistolet, temps et temps de référence (par), puis la carte de l'épisode
 * avec les niveaux déjà faits et la flèche « vous êtes ici » sur le suivant. Cartes animées des
 * épisodes 1 à 3 (WIMAP0-2 et leurs animations WIAxxxyy), fond INTERPIC pour l'épisode 4.
 * Tir ou utiliser accélère, comme WI_checkForAccelerate.
 */
public final class Intermission {

    /** wbstartstruct_t pour un joueur : {@code episode}, {@code last}, {@code next} comptent à partir de 0. */
    public record Stats(int episode, int last, int next, boolean didSecret, int kills, int maxKills,
                        int items, int maxItems, int secrets, int maxSecrets, int timeTics, int parTics) { }

    private static final int TICRATE = 35, SP_STATSX = 50, SP_STATSY = 50, SP_TIMEX = 16, SP_TIMEY = 200 - 32,
        WI_TITLEY = 2, SHOWNEXTLOCDELAY = 4;

    /** Emplacement des niveaux sur la carte de chaque épisode (lnodes). */
    private static final int[][][] LNODES = {
        {{185, 164}, {148, 143}, {69, 122}, {209, 102}, {116, 89}, {166, 55}, {71, 56}, {135, 29}, {71, 24}},
        {{254, 25}, {97, 50}, {188, 64}, {128, 78}, {214, 92}, {133, 130}, {208, 136}, {148, 140}, {235, 158}},
        {{156, 168}, {48, 154}, {174, 95}, {265, 75}, {130, 48}, {279, 23}, {198, 48}, {140, 25}, {281, 136}}
    };

    private static final int ANIM_ALWAYS = 0, ANIM_LEVEL = 2;

    /** anim_t : type, période, nombre d'images, position, niveau (pour ANIM_LEVEL). */
    private static final class Anim {
        final int type, period, nanims, x, y, level;
        String[] lumps;
        int ctr, nextTic;

        Anim(int type, int period, int nanims, int x, int y, int level) {
            this.type = type;
            this.period = period;
            this.nanims = nanims;
            this.x = x;
            this.y = y;
            this.level = level;
        }
    }

    private static Anim[] anims(int episode) {
        int third = TICRATE / 3;
        return switch (episode) {
            case 0 -> new Anim[]{
                new Anim(ANIM_ALWAYS, third, 3, 224, 104, 0), new Anim(ANIM_ALWAYS, third, 3, 184, 160, 0),
                new Anim(ANIM_ALWAYS, third, 3, 112, 136, 0), new Anim(ANIM_ALWAYS, third, 3, 72, 112, 0),
                new Anim(ANIM_ALWAYS, third, 3, 88, 96, 0), new Anim(ANIM_ALWAYS, third, 3, 64, 48, 0),
                new Anim(ANIM_ALWAYS, third, 3, 192, 40, 0), new Anim(ANIM_ALWAYS, third, 3, 136, 16, 0),
                new Anim(ANIM_ALWAYS, third, 3, 80, 16, 0), new Anim(ANIM_ALWAYS, third, 3, 64, 24, 0)};
            case 1 -> new Anim[]{
                new Anim(ANIM_LEVEL, third, 1, 128, 136, 1), new Anim(ANIM_LEVEL, third, 1, 128, 136, 2),
                new Anim(ANIM_LEVEL, third, 1, 128, 136, 3), new Anim(ANIM_LEVEL, third, 1, 128, 136, 4),
                new Anim(ANIM_LEVEL, third, 1, 128, 136, 5), new Anim(ANIM_LEVEL, third, 1, 128, 136, 6),
                new Anim(ANIM_LEVEL, third, 1, 128, 136, 7), new Anim(ANIM_LEVEL, third, 3, 192, 144, 8),
                new Anim(ANIM_LEVEL, third, 1, 128, 136, 8)};
            case 2 -> new Anim[]{
                new Anim(ANIM_ALWAYS, third, 3, 104, 168, 0), new Anim(ANIM_ALWAYS, third, 3, 40, 136, 0),
                new Anim(ANIM_ALWAYS, third, 3, 160, 96, 0), new Anim(ANIM_ALWAYS, third, 3, 104, 80, 0),
                new Anim(ANIM_ALWAYS, third, 3, 120, 32, 0), new Anim(ANIM_ALWAYS, TICRATE / 4, 3, 40, 0, 0)};
            default -> new Anim[0];
        };
    }

    private enum State { STAT_COUNT, SHOW_NEXT_LOC, NO_STATE }

    private final Stats wbs;
    private final Sounds sfx;
    private final java.util.function.IntSupplier mRandom;
    private final Anim[] anims;
    private final String background;

    private State state;
    private int bcnt, cnt;
    private boolean accelerate, done;
    private int spState, cntPause;
    private int cntKills, cntItems, cntSecret, cntTime, cntPar;
    private boolean pointerOn;
    private final int maxKills, maxItems, maxSecrets;

    /** Sons de l'écran (S_StartSound sans origine). */
    public interface Sounds {
        void play(String lump);
    }

    /** WI_Start. */
    public Intermission(Stats stats, Sounds sfx, java.util.function.IntSupplier mRandom) {
        this.wbs = stats;
        this.sfx = sfx;
        this.mRandom = mRandom;
        maxKills = Math.max(1, stats.maxKills());
        maxItems = Math.max(1, stats.maxItems());
        maxSecrets = Math.max(1, stats.maxSecrets());
        background = stats.episode() == 3 ? "INTERPIC" : "WIMAP" + stats.episode();
        anims = anims(stats.episode());
        for (int j = 0; j < anims.length; j++) {
            Anim a = anims[j];
            a.lumps = new String[a.nanims];
            for (int i = 0; i < a.nanims; i++) {
                // « MONDO HACK » : la dernière animation de l'épisode 2 reprend les images de la 5e
                a.lumps[i] = stats.episode() == 1 && j == 8
                    ? String.format("WIA1%02d%02d", 4, i) : String.format("WIA%d%02d%02d", stats.episode(), j, i);
            }
        }
        initStats();
    }

    public boolean done() {
        return done;
    }

    /** Le joueur appuie sur tir ou utiliser (front montant). */
    public void accelerate() {
        accelerate = true;
    }

    // ================================================================== tic (WI_Ticker)

    public void ticker() {
        bcnt++;
        switch (state) {
            case STAT_COUNT -> updateStats();
            case SHOW_NEXT_LOC -> updateShowNextLoc();
            case NO_STATE -> updateNoState();
        }
    }

    private int pct(int n, int max) {
        return n * 100 / max;
    }

    private void initStats() {
        state = State.STAT_COUNT;
        accelerate = false;
        spState = 1;
        cntKills = cntItems = cntSecret = -1;
        cntTime = cntPar = -1;
        cntPause = TICRATE;
        initAnimatedBack();
    }

    private void updateStats() {
        updateAnimatedBack();
        int kills = pct(wbs.kills(), maxKills), items = pct(wbs.items(), maxItems), secret = pct(wbs.secrets(), maxSecrets);
        int time = wbs.timeTics() / TICRATE, par = wbs.parTics() / TICRATE;
        if (accelerate && spState != 10) {
            accelerate = false;
            cntKills = kills;
            cntItems = items;
            cntSecret = secret;
            cntTime = time;
            cntPar = par;
            sfx.play("DSBAREXP");
            spState = 10;
        }
        if (spState == 2) {
            cntKills += 2;
            if ((bcnt & 3) == 0) sfx.play("DSPISTOL");
            if (cntKills >= kills) {
                cntKills = kills;
                sfx.play("DSBAREXP");
                spState++;
            }
        } else if (spState == 4) {
            cntItems += 2;
            if ((bcnt & 3) == 0) sfx.play("DSPISTOL");
            if (cntItems >= items) {
                cntItems = items;
                sfx.play("DSBAREXP");
                spState++;
            }
        } else if (spState == 6) {
            cntSecret += 2;
            if ((bcnt & 3) == 0) sfx.play("DSPISTOL");
            if (cntSecret >= secret) {
                cntSecret = secret;
                sfx.play("DSBAREXP");
                spState++;
            }
        } else if (spState == 8) {
            if ((bcnt & 3) == 0) sfx.play("DSPISTOL");
            cntTime = Math.min(cntTime + 3, time);
            cntPar += 3;
            if (cntPar >= par) {
                cntPar = par;
                if (cntTime >= time) {
                    sfx.play("DSBAREXP");
                    spState++;
                }
            }
        } else if (spState == 10) {
            if (accelerate) {
                sfx.play("DSSGCOCK");
                initShowNextLoc();
            }
        } else if ((spState & 1) != 0) {
            if (--cntPause == 0) {
                spState++;
                cntPause = TICRATE;
            }
        }
    }

    private void initShowNextLoc() {
        state = State.SHOW_NEXT_LOC;
        accelerate = false;
        cnt = SHOWNEXTLOCDELAY * TICRATE;
        initAnimatedBack();
    }

    private void updateShowNextLoc() {
        updateAnimatedBack();
        if (--cnt == 0 || accelerate) initNoState();
        else pointerOn = (cnt & 31) < 20;
    }

    private void initNoState() {
        state = State.NO_STATE;
        accelerate = false;
        cnt = 10;
    }

    private void updateNoState() {
        updateAnimatedBack();
        if (--cnt == 0) done = true;              // WI_End, G_WorldDone
    }

    private void initAnimatedBack() {
        for (Anim a : anims) {
            a.ctr = -1;
            if (a.type == ANIM_ALWAYS) a.nextTic = bcnt + 1 + (mRandom.getAsInt() % a.period);
            else a.nextTic = bcnt + 1;
        }
    }

    private void updateAnimatedBack() {
        for (int i = 0; i < anims.length; i++) {
            Anim a = anims[i];
            if (bcnt != a.nextTic) continue;
            if (a.type == ANIM_ALWAYS) {
                if (++a.ctr >= a.nanims) a.ctr = 0;
                a.nextTic = bcnt + a.period;
            } else if (!(state == State.STAT_COUNT && i == 7) && wbs.next() == a.level) {
                // « gawd-awful hack » d'origine pour les animations liées à un niveau
                a.ctr++;
                if (a.ctr == a.nanims) a.ctr--;
                a.nextTic = bcnt + a.period;
            }
        }
    }

    // ================================================================== dessin (WI_Drawer)

    public void draw(Screen s) {
        s.fill(0);
        s.drawPatch(background, 0, 0);
        for (Anim a : anims) if (a.ctr >= 0) s.drawPatch(a.lumps[a.ctr], a.x, a.y);
        if (state == State.STAT_COUNT) drawStats(s);
        else drawShowNextLoc(s, state == State.NO_STATE || pointerOn);
    }

    private String levelName(int map) {
        return "WILV" + wbs.episode() + map;
    }

    /** WI_drawLF : « <niveau> terminé ». */
    private void drawLF(Screen s) {
        String name = levelName(wbs.last());
        int y = WI_TITLEY;
        s.drawPatch(name, (Screen.W - s.width(name)) / 2, y);
        y += 5 * s.height(name) / 4;
        s.drawPatch("WIF", (Screen.W - s.width("WIF")) / 2, y);
    }

    /** WI_drawEL : « entrée dans <niveau> ». */
    private void drawEL(Screen s) {
        String name = levelName(wbs.next());
        int y = WI_TITLEY;
        s.drawPatch("WIENTER", (Screen.W - s.width("WIENTER")) / 2, y);
        y += 5 * s.height(name) / 4;
        s.drawPatch(name, (Screen.W - s.width(name)) / 2, y);
    }

    private void drawStats(Screen s) {
        int lh = 3 * s.height("WINUM0") / 2;
        drawLF(s);
        s.drawPatch("WIOSTK", SP_STATSX, SP_STATSY);
        drawPercent(s, Screen.W - SP_STATSX, SP_STATSY, cntKills);
        s.drawPatch("WIOSTI", SP_STATSX, SP_STATSY + lh);
        drawPercent(s, Screen.W - SP_STATSX, SP_STATSY + lh, cntItems);
        s.drawPatch("WISCRT2", SP_STATSX, SP_STATSY + 2 * lh);
        drawPercent(s, Screen.W - SP_STATSX, SP_STATSY + 2 * lh, cntSecret);
        s.drawPatch("WITIME", SP_TIMEX, SP_TIMEY);
        drawTime(s, Screen.W / 2 - SP_TIMEX, SP_TIMEY, cntTime);
        if (wbs.episode() < 3) {
            s.drawPatch("WIPAR", Screen.W / 2 + SP_TIMEX, SP_TIMEY);
            drawTime(s, Screen.W - SP_TIMEX, SP_TIMEY, cntPar);
        }
    }

    private void drawShowNextLoc(Screen s, boolean pointer) {
        if (wbs.episode() > 2) {
            drawEL(s);
            return;
        }
        int last = wbs.last() == 8 ? wbs.next() - 1 : wbs.last();
        for (int i = 0; i <= last; i++) drawOnLnode(s, i, "WISPLAT", "WISPLAT");
        if (wbs.didSecret()) drawOnLnode(s, 8, "WISPLAT", "WISPLAT");
        if (pointer) drawOnLnode(s, wbs.next(), "WIURH0", "WIURH1");
        drawEL(s);
    }

    /** WI_drawOnLnode : la première des deux images qui tient entièrement à l'écran. */
    private void drawOnLnode(Screen s, int n, String first, String second) {
        int[] p = LNODES[wbs.episode()][n];
        for (String c : new String[]{first, second}) {
            if (!s.has(c)) continue;
            var pic = s.picture(c);
            int left = p[0] - pic.leftOffset(), top = p[1] - pic.topOffset();
            if (left >= 0 && left + pic.width() < Screen.W && top >= 0 && top + pic.height() < Screen.H) {
                s.drawPatch(c, p[0], p[1]);
                return;
            }
        }
    }

    /** WI_drawNum : chiffres alignés à droite de x ; renvoie la nouvelle abscisse gauche. */
    private int drawNum(Screen s, int x, int y, int n, int digits) {
        int fontWidth = s.width("WINUM0");
        if (digits < 0) {
            if (n == 0) digits = 1;
            else {
                digits = 0;
                for (int t = n; t != 0; t /= 10) digits++;
            }
        }
        boolean neg = n < 0;
        if (neg) n = -n;
        if (n == 1994) return 0;
        while (digits-- > 0) {
            x -= fontWidth;
            s.drawPatch("WINUM" + (n % 10), x, y);
            n /= 10;
        }
        if (neg) s.drawPatch("WIMINUS", x -= 8, y);
        return x;
    }

    private void drawPercent(Screen s, int x, int y, int p) {
        if (p < 0) return;
        s.drawPatch("WIPCNT", x, y);
        drawNum(s, x, y, p, -1);
    }

    /** WI_drawTime : mm:ss, ou « SUCKS » au-delà de 61 minutes. */
    private void drawTime(Screen s, int x, int y, int t) {
        if (t < 0) return;
        if (t <= 61 * 59) {
            int div = 1;
            do {
                int n = (t / div) % 60;
                x = drawNum(s, x, y, n, 2) - s.width("WICOLON");
                div *= 60;
                if (div == 60 || t / div != 0) s.drawPatch("WICOLON", x, y);
            } while (t / div != 0);
        } else {
            s.drawPatch("WISUCKS", x - s.width("WISUCKS"), y);
        }
    }
}

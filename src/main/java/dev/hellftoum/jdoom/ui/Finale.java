package dev.hellftoum.jdoom.ui;

import dev.hellftoum.jdoom.render.Screen;

/**
 * La fin d'un épisode de Doom 1 (f_finale.c) : le texte s'écrit lettre par lettre (une tous les
 * 3 tics) sur un flat répété, puis, 250 tics après la dernière lettre, l'image de fin :
 * CREDIT (épisode 1, version « retail »), VICTORY2 (2), le défilement du lapin PFUB2/PFUB1 et
 * « THE END » (3), ENDPIC (4). L'image reste jusqu'à ce que le joueur ouvre le menu.
 * <p>
 * Ajout assumé : tir ou utiliser affiche d'un coup la fin du texte (Doom 1 ne permet pas de
 * l'accélérer).
 */
public final class Finale {

    static final int TEXTSPEED = 3, TEXTWAIT = 250;
    /** Fonds des textes : ceux du DEHACKED de Freedoom (BGFLATE1-4), sinon ceux de Doom. */
    private static final String[][] FLATS = {
        {"AQF051", "FLOOR4_8"}, {"AQF054", "SFLR6_1"}, {"FLAT5_2", "MFLR8_4"}, {"AQF075", "MFLR8_3"}};

    private final int episode;
    private final String text;
    private final Intermission.Sounds sfx;
    private int stage;          // 0 texte, 1 image
    private int count;
    private int lastStage;
    private boolean stageChanged;

    public Finale(int episode, Intermission.Sounds sfx) {
        this.episode = Math.clamp(episode, 1, 4);
        this.text = Texts.episodeEnd(this.episode);
        this.sfx = sfx;
    }

    public int episode() {
        return episode;
    }

    /** Le texte est fini et l'image de fin est affichée (pour forcer un fondu, comme wipegamestate = -1). */
    public boolean consumeStageChange() {
        boolean c = stageChanged;
        stageChanged = false;
        return c;
    }

    public boolean showingPicture() {
        return stage == 1;
    }

    /** Tir ou utiliser pendant le texte : on l'affiche en entier. */
    public void accelerate() {
        if (stage == 0) count = Math.max(count, text.length() * TEXTSPEED + 10);
    }

    /** F_Ticker. */
    public void ticker() {
        count++;
        if (stage == 0 && count > text.length() * TEXTSPEED + TEXTWAIT) {
            count = 0;
            stage = 1;
            stageChanged = true;
        }
    }

    /** F_Drawer. */
    public void draw(Screen s) {
        if (stage == 0) {
            drawText(s);
            return;
        }
        switch (episode) {
            case 1 -> s.drawPatch("CREDIT", 0, 0);
            case 2 -> s.drawPatch("VICTORY2", 0, 0);
            case 3 -> bunnyScroll(s);
            default -> s.drawPatch("ENDPIC", 0, 0);
        }
    }

    private String flat(Screen s) {
        String[] choice = FLATS[episode - 1];
        return s.flatExists(choice[0]) ? choice[0] : choice[1];
    }

    /** F_TextWrite. */
    private void drawText(Screen s) {
        s.tileFlat(flat(s));
        int n = Math.max(0, (count - 10) / TEXTSPEED);
        s.drawText(text.substring(0, Math.min(n, text.length())), 10, 10, 11);
    }

    /** F_BunnyScroll. */
    private void bunnyScroll(Screen s) {
        int scrolled = Math.clamp(320 - (count - 230) / 2, 0, 320);
        for (int x = 0; x < Screen.W; x++) {
            if (x + scrolled < 320) s.drawPatchColumn("PFUB2", x, x + scrolled);
            else s.drawPatchColumn("PFUB1", x, x + scrolled - 320);
        }
        if (count < 1130) return;
        int x = (Screen.W - 13 * 8) / 2, y = (Screen.H - 8 * 8) / 2;
        if (count < 1180) {
            s.drawPatch("END0", x, y);
            lastStage = 0;
            return;
        }
        int st = Math.min(6, (count - 1180) / 5);
        if (st > lastStage) {
            sfx.play("DSPISTOL");
            lastStage = st;
        }
        s.drawPatch("END" + st, x, y);
    }
}

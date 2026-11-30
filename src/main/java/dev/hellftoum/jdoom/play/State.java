package dev.hellftoum.jdoom.play;

import java.util.ArrayList;
import java.util.List;

/**
 * Un état d'animation/comportement (state_t) : sprite, frame, durée en tics (-1 = infini),
 * action à l'entrée et état suivant.
 * <p>
 * Les séquences s'écrivent dans une petite notation proche de info.c :
 * {@code "TROO E8 face, F8 face, G6 troopattack"} — le nom de sprite (4 lettres) reste valable
 * jusqu'au suivant, {@code *} marque une frame en plein éclairage ({@code A*6}),
 * {@code -1} une durée infinie.
 */
public final class State implements java.io.Serializable {

    public static final List<State> ALL = new ArrayList<>();
    /** Valeur de {@link #next} : l'objet disparaît. */
    public static final int NULL = -1;

    public final int index;
    public final String sprite;
    public final char frame;
    public final boolean bright;
    public final int tics;
    public final Action action;
    public int next;
    /** Durée divisée par deux en cauchemar (S_SARG_RUN1 à S_SARG_PAIN2, G_InitNew). */
    public boolean fastHalf;

    private State(String sprite, char frame, boolean bright, int tics, Action action) {
        this.index = ALL.size();
        this.sprite = sprite;
        this.frame = frame;
        this.bright = bright;
        this.tics = tics;
        this.action = action;
        ALL.add(this);
    }

    public static State get(int index) {
        return ALL.get(index);
    }

    /** Une sauvegarde désigne l'état par son numéro ; on garde l'unique instance de la table. */
    @java.io.Serial
    private Object readResolve() {
        Info.init();
        return ALL.get(index);
    }

    public static final int LOOP = -2;

    /**
     * Crée une séquence et renvoie l'indice de son premier état.
     * @param next indice de l'état suivant la dernière frame, {@link #LOOP} ou {@link #NULL}
     */
    public static int seq(String spec, int next) {
        String sprite = null;
        int first = ALL.size();
        String[] entries = spec.split(",");
        for (String raw : entries) {
            String[] tok = raw.trim().split("\\s+");
            int i = 0;
            if (tok[0].length() == 4 && tok.length > 1 && Character.isLetterOrDigit(tok[1].charAt(0))
                && !tok[0].matches("[A-Z]\\*?-?\\d+")) {
                sprite = tok[0];
                i = 1;
            }
            String f = tok[i];
            char frame = f.charAt(0);
            boolean bright = f.length() > 1 && f.charAt(1) == '*';
            int tics = Integer.parseInt(f.substring(bright ? 2 : 1));
            Action action = i + 1 < tok.length ? Action.parse(tok[i + 1]) : Action.NONE;
            if (sprite == null) throw new IllegalArgumentException("Sprite manquant : " + spec);
            new State(sprite, frame, bright, tics, action);
        }
        int last = ALL.size() - 1;
        for (int k = first; k < last; k++) ALL.get(k).next = k + 1;
        ALL.get(last).next = next == LOOP ? first : next;
        return first;
    }

    @Override
    public String toString() {
        return sprite + frame + (bright ? "*" : "") + tics + (action != Action.NONE ? " " + action : "");
    }
}

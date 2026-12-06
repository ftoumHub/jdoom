package dev.hellftoum.jdoom;

import java.util.function.Predicate;

/**
 * La musique vue du jeu (s_sound.c : S_ChangeMusic, S_PauseSound, S_SetMusicVolume).
 * {@link MusicPlayer} la joue ; les tests en enregistrent les demandes.
 */
public interface Music {

    /**
     * S_ChangeMusic : joue le lump {@code D_*} en boucle ou une fois. Sans effet si ce morceau
     * est déjà le morceau en cours, même s'il est fini (comme {@code mus_playing} dans Doom).
     */
    void change(String lump, boolean loop);

    /** S_PauseSound / S_ResumeSound. */
    void pause(boolean paused);

    /** snd_MusicVolume : 0 (muet) à 15. */
    void setVolume(int volume);

    Music NONE = new Music() {
        @Override public void change(String lump, boolean loop) { }
        @Override public void pause(boolean paused) { }
        @Override public void setVolume(int volume) { }
    };

    /** Correspondance E4My → morceau des autres épisodes (spmus de s_sound.c, Ultimate Doom). */
    String[] SPMUS = {"D_E3M4", "D_E3M2", "D_E3M3", "D_E1M5", "D_E2M7", "D_E2M4", "D_E2M6", "D_E2M5", "D_E1M9"};

    /**
     * Le morceau d'une carte ExMy (S_Start) : {@code D_ExMy}. Écart assumé : Doom joue en
     * épisode 4 les morceaux des épisodes 1 à 3 ({@link #SPMUS}) ; Freedoom a ses propres
     * {@code D_E4My}, qu'on préfère quand ils existent. {@code null} pour une carte inconnue.
     */
    static String levelLump(String map, Predicate<String> exists) {
        if (map == null || !map.matches("E\\dM\\d")) return null;
        String own = "D_" + map;
        int episode = map.charAt(1) - '0', m = map.charAt(3) - '0';
        if (episode == 4 && !exists.test(own) && m >= 1) return SPMUS[m - 1];
        return own;
    }
}

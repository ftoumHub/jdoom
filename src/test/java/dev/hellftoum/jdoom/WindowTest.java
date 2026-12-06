package dev.hellftoum.jdoom;

import org.junit.jupiter.api.Test;

import java.awt.Rectangle;

import static org.junit.jupiter.api.Assertions.*;

/** Cadrage de l'image en 4:3, en fenêtre comme en plein écran. */
class WindowTest {

    @Test
    void une_fenetre_4_3_est_remplie() {
        assertEquals(new Rectangle(0, 0, 960, 720), Window.letterbox(960, 720));
    }

    @Test
    void un_ecran_16_9_a_des_bandes_noires_sur_les_cotes() {
        assertEquals(new Rectangle(240, 0, 1440, 1080), Window.letterbox(1920, 1080));
    }

    @Test
    void une_fenetre_haute_a_des_bandes_en_haut_et_en_bas() {
        assertEquals(new Rectangle(0, 150, 800, 600), Window.letterbox(800, 900));
    }

    @Test
    void la_cadence_suit_l_ecran_sauf_reglage() {
        assertEquals(60, Window.frameRate(0, 60));
        assertEquals(144, Window.frameRate(0, 144));
        assertEquals(70, Window.frameRate(0, 0), "fréquence inconnue : 70 Hz comme le mode VGA de Doom");
        assertEquals(120, Window.frameRate(120, 60));
    }
}

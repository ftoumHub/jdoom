package dev.hellftoum.jdoom;

import dev.hellftoum.jdoom.wad.Assets;
import dev.hellftoum.jdoom.wad.Picture;
import dev.hellftoum.jdoom.wad.Wad;
import dev.hellftoum.jdoom.wad.WadLocator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Tests nécessitant freedoom1.wad (téléchargé par le build Maven) ; ignorés sinon. */
class WadRenderTest {

    private static Assets assets;

    @BeforeAll
    static void load() throws Exception {
        Optional<Path> wad = WadLocator.find(null);
        assumeTrue(wad.isPresent(), "freedoom1.wad absent");
        assets = new Assets(Wad.open(wad.get()));
    }

    @Test
    void toutes_les_ressources_du_jeu_existent() {
        Level.WALLS.values().forEach(assets::texture);
        assets.flat("FLOOR4_8");
        assets.flat("CEIL3_5");
        for (char f = 'A'; f <= 'M'; f++) assertTrue(assets.sprites.has("TROO", f), "TROO" + f);
        for (String p : new String[]{"STBAR", "STARMS", "PISGA0", "PISFA0", "STFST00", "STCFN065"}) {
            assertTrue(assets.hasPicture(p), p);
        }
        assertNotNull(assets.sound("DSPISTOL"));
    }

    @Test
    void decodage_d_un_patch() {
        Picture bar = assets.picture("STBAR");
        assertEquals(320, bar.width());
        assertEquals(32, bar.height());
    }

    @Test
    void le_rendu_produit_une_image_riche() {
        Game game = new Game(Level.E1M1, 1);
        Renderer r = new Renderer(assets);
        r.render(game);
        long colors = Arrays.stream(r.image.getRGB(0, 0, Renderer.WIDTH, Renderer.HEIGHT, null, 0, Renderer.WIDTH))
            .distinct().count();
        assertTrue(colors > 60, "couleurs distinctes : " + colors);
    }
}

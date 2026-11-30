package dev.hellftoum.jdoom;

import dev.hellftoum.jdoom.play.Mobj;
import dev.hellftoum.jdoom.play.Skill;
import dev.hellftoum.jdoom.play.Weapon;
import dev.hellftoum.jdoom.wad.Wad;
import dev.hellftoum.jdoom.wad.WadLocator;
import dev.hellftoum.jdoom.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Jalon 0.9 : sauvegarder en plein combat puis recharger donne exactement la même situation. */
class SaveGameTest {

    private static Wad wad;

    @TempDir
    Path dir;

    @BeforeAll
    static void open() throws Exception {
        Optional<Path> p = WadLocator.find(null);
        assumeTrue(p.isPresent(), "freedoom1.wad absent");
        wad = Wad.open(p.get());
    }

    /** Le joueur tourne lentement en tirant sans arrêt : monstres réveillés, projectiles, morts. */
    private static void fight(MapExplorer ex, int tics) {
        for (int i = 0; i < tics; i++) {
            ex.level.fireHeld = true;
            ex.angle += 0.01;
            ex.step(World.TIC);
        }
    }

    /** Tout ce qui décrit la situation, pour comparer deux parties. */
    private static String situation(MapExplorer ex) {
        StringBuilder sb = new StringBuilder();
        sb.append(ex.map.name()).append(' ').append(ex.level.levelTime).append(" rng=").append(ex.rng.prndIndex)
            .append(" pos=").append(ex.x).append(',').append(ex.y).append(',').append(ex.z).append(',').append(ex.angle)
            .append(" vie=").append(ex.ps.health).append(" armure=").append(ex.ps.armor)
            .append(" munitions=").append(java.util.Arrays.toString(ex.ps.ammo))
            .append(" arme=").append(ex.ps.readyWeapon).append('/').append(ex.ps.weaponState)
            .append(" tués=").append(ex.ps.kills).append('\n');
        for (Mobj m : ex.level.mobjs) {
            sb.append(m.type).append(' ').append(m.x).append(',').append(m.y).append(',').append(m.z)
                .append(" pv=").append(m.health).append(' ').append(m.state).append(" t=").append(m.tics)
                .append(" cible=").append(m.target == null ? "-" : ex.level.mobjs.indexOf(m.target)).append('\n');
        }
        sb.append(java.util.Arrays.toString(ex.world.floorH)).append(java.util.Arrays.toString(ex.world.ceilH))
            .append(java.util.Arrays.toString(ex.world.light));
        return sb.toString();
    }

    @Test
    void recharger_en_plein_combat_redonne_exactement_la_meme_suite() throws IOException {
        MapExplorer a = new MapExplorer(wad, "E1M1", false, Skill.HARD);
        a.ps.owned[Weapon.SHOTGUN.ordinal()] = true;
        a.ps.ammo[Weapon.Ammo.SHELL.ordinal()] = 50;
        a.level.wantedWeapon = Weapon.SHOTGUN;
        fight(a, 35 * 12);
        assertTrue(a.level.mobjs.stream().anyMatch(m -> m.target != null && m.health > 0), "combat en cours");

        Path file = SaveGame.slotFile(dir, 0);
        a.snapshot("EN PLEIN COMBAT", false).write(file);
        String atSave = situation(a);
        MapExplorer b = MapExplorer.restore(wad, SaveGame.read(file), false);
        assertEquals(atSave, situation(b), "même situation au chargement");

        fight(a, 35 * 15);
        fight(b, 35 * 15);
        assertEquals(situation(a), situation(b), "même suite 15 s plus tard");
        assertNotEquals(atSave, situation(a), "la partie a bien continué");
    }

    @Test
    void la_sauvegarde_garde_les_mecanismes_en_cours_et_les_cles() throws IOException {
        MapExplorer a = new MapExplorer(wad, "E1M1", true);
        a.world.keys.add(World.Key.RED);
        a.world.bossOpenDoor666();                 // aucune porte 666 : sans effet, mais ne doit rien casser
        fight(a, 35 * 3);
        Path file = SaveGame.slotFile(dir, 1);
        a.snapshot("CLES", true).write(file);
        SaveGame s = SaveGame.read(file);
        assertTrue(s.didSecret);
        MapExplorer b = MapExplorer.restore(wad, s, true);
        assertTrue(b.world.keys.contains(World.Key.RED));
        fight(a, 35 * 10);
        fight(b, 35 * 10);
        assertEquals(situation(a), situation(b));
    }

    @Test
    void l_en_tete_donne_la_description_sans_tout_charger() throws IOException {
        MapExplorer a = new MapExplorer(wad, "E1M2", true);
        Path file = SaveGame.slotFile(dir, 2);
        a.snapshot("AVANT LA PORTE ROUGE", false).write(file);
        assertEquals("AVANT LA PORTE ROUGE", SaveGame.describe(file));
        assertNull(SaveGame.describe(SaveGame.slotFile(dir, 5)), "emplacement vide");
        assertEquals("E1M2", SaveGame.read(file).mapName());
    }

    @Test
    void une_sauvegarde_d_une_autre_version_est_refusee_proprement() throws IOException {
        Path file = SaveGame.slotFile(dir, 3);
        Files.createDirectories(dir);
        try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(file))) {
            out.writeUTF(SaveGame.MAGIC);
            out.writeUTF("0.1.0");
            out.writeUTF("VIEILLE PARTIE");
            out.writeUTF("E1M1");
        }
        IOException e = assertThrows(IOException.class, () -> SaveGame.read(file));
        assertTrue(e.getMessage().contains("0.1.0"), e.getMessage());
        assertEquals("VIEILLE PARTIE (0.1.0)", SaveGame.describe(file));
    }
}

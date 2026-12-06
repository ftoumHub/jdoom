package dev.hellftoum.jdoom;

import dev.hellftoum.jdoom.play.GameLevel;
import dev.hellftoum.jdoom.play.Info;
import dev.hellftoum.jdoom.play.Skill;
import dev.hellftoum.jdoom.world.World;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InvalidClassException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.io.Serial;
import java.io.Serializable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Une partie sauvegardée (g_game.c : G_DoSaveGame, G_DoLoadGame ; p_saveg.c) : le monde avec
 * ses thinkers, les objets, le joueur, le hasard (P_Random), la difficulté et la position.
 * <p>
 * Fichier {@code doomsavN.dsg} : un en-tête lisible sans tout charger (signature, format,
 * description, carte) puis l'état sérialisé et compressé. Écart assumé avec p_saveg.c, qui
 * écrit champ par champ : la sérialisation Java garde d'elle-même toutes les références entre
 * objets (cibles, tireurs, thinkers) et l'ordre des listes, d'où une reprise exacte. Comme
 * dans Doom, une sauvegarde ne se relit qu'avec la version qui l'a écrite.
 */
public final class SaveGame implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    static final String MAGIC = "JDOOMSAV";
    /** Change à chaque version : une sauvegarde d'une autre version est refusée proprement. */
    static final String FORMAT = "0.11.0";
    /** Six emplacements, comme le menu de Doom (load_end). */
    public static final int SLOTS = 6;
    /** SAVESTRINGSIZE de Doom, fin de chaîne comprise. */
    public static final int DESCRIPTION_SIZE = 24;

    public final String description;
    final String mapName;
    final Skill skill;
    final boolean didSecret;
    final World world;
    final GameLevel level;
    /** x, y, z, angle, momZ, hauteur de l'œil, balancement (phase, amplitude), reste de tic. */
    final double[] player;

    SaveGame(String description, String mapName, Skill skill, boolean didSecret, World world, GameLevel level,
             double[] player) {
        this.description = description;
        this.mapName = mapName;
        this.skill = skill;
        this.didSecret = didSecret;
        this.world = world;
        this.level = level;
        this.player = player;
    }

    public String mapName() {
        return mapName;
    }

    // ================================================================== fichiers

    public static Path defaultDirectory() {
        return Path.of(System.getProperty("user.home"), ".jdoom", "saves");
    }

    /** {@code doomsav0.dsg} à {@code doomsav5.dsg}, comme Doom. */
    public static Path slotFile(Path dir, int slot) {
        return dir.resolve("doomsav" + slot + ".dsg");
    }

    /** Écrit dans un fichier temporaire puis le renomme : une sauvegarde ratée n'écrase rien. */
    public void write(Path file) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (OutputStream raw = new BufferedOutputStream(Files.newOutputStream(tmp))) {
            DataOutputStream header = new DataOutputStream(raw);
            header.writeUTF(MAGIC);
            header.writeUTF(FORMAT);
            header.writeUTF(description);
            header.writeUTF(mapName);
            header.flush();
            GZIPOutputStream zip = new GZIPOutputStream(raw);
            ObjectOutputStream out = new ObjectOutputStream(zip);
            out.writeObject(this);
            out.flush();
            zip.finish();
        }
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** En-tête d'un emplacement : sa description, ou null s'il est vide ou illisible. */
    public static String describe(Path file) {
        if (!Files.isRegularFile(file)) return null;
        try (InputStream raw = new BufferedInputStream(Files.newInputStream(file))) {
            DataInputStream in = new DataInputStream(raw);
            if (!MAGIC.equals(in.readUTF())) return null;
            String format = in.readUTF();
            String description = in.readUTF();
            return FORMAT.equals(format) ? description : description + " (" + format + ")";
        } catch (IOException e) {
            return null;
        }
    }

    /** Relit une sauvegarde ; IOException avec un message en français si elle est d'une autre version. */
    public static SaveGame read(Path file) throws IOException {
        Info.init();
        try (InputStream raw = new BufferedInputStream(Files.newInputStream(file))) {
            DataInputStream in = new DataInputStream(raw);
            if (!MAGIC.equals(in.readUTF())) throw new IOException("ce n'est pas une sauvegarde JDoom");
            String format = in.readUTF();
            if (!FORMAT.equals(format)) throw new IOException("sauvegarde de la version " + format);
            in.readUTF();
            in.readUTF();
            ObjectInputStream objects = new ObjectInputStream(new GZIPInputStream(raw));
            return (SaveGame) objects.readObject();
        } catch (InvalidClassException e) {
            throw new IOException("sauvegarde d'une autre version", e);
        } catch (ClassNotFoundException | ClassCastException e) {
            throw new IOException("sauvegarde illisible", e);
        }
    }
}

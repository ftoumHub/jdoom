package dev.hellftoum.jdoom.wad;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Cherche freedoom1.wad aux emplacements habituels. */
public final class WadLocator {

    public static final String DOWNLOAD_URL = "https://freedoom.github.io/download.html";

    private WadLocator() { }

    public static List<Path> candidates(String explicit) {
        List<Path> c = new ArrayList<>();
        if (explicit != null) c.add(Path.of(explicit));
        String prop = System.getProperty("jdoom.wad");
        if (prop != null) c.add(Path.of(prop));
        String env = System.getenv("JDOOM_WAD");
        if (env != null) c.add(Path.of(env));
        c.add(Path.of("freedoom1.wad"));
        c.add(Path.of("wad", "freedoom1.wad"));
        c.add(Path.of("target", "freedoom", "freedoom-0.13.0", "freedoom1.wad"));   // téléchargé par Maven
        c.add(Path.of(System.getProperty("user.home"), ".jdoom", "freedoom1.wad"));
        return c;
    }

    public static Optional<Path> find(String explicit) {
        return candidates(explicit).stream().filter(Files::isRegularFile).findFirst();
    }
}

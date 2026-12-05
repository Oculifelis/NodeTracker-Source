package com.nodetracker;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Files kept under the mod's old id, "nodetracker", before it became "nodeatlas". */
public final class LegacyFiles {
    public static final String OLD = "nodetracker";

    private LegacyFiles() {
    }

    /** Save-folder names are already valid as one filesystem component on this computer. */
    static Path worldLog(Path game, String name) throws IOException {
        Path path = game.resolve("nodeatlas/worlds").resolve(name).resolve("nodes.json");
        return adoptLog(game, name, path);
    }

    static Path serverLog(Path game, String endpoint, String legacy) throws IOException {
        var bytes = endpoint.toLowerCase(java.util.Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        String key = java.util.UUID.nameUUIDFromBytes(bytes).toString();
        return adoptLog(game, legacy, game.resolve("nodeatlas/servers").resolve(key).resolve("nodes.json"));
    }

    private static Path adoptLog(Path game, String name, Path target) throws IOException {
        // A lossy legacy name cannot identify the owner of a shared log. Keep it for manual recovery.
        if (name.matches("[A-Za-z0-9._ -]+") && !Files.exists(target)) {
            Path relative = Path.of(name, "nodes.json");
            if (!adopt(game.resolve("nodeatlas").resolve(relative), target)) {
                adopt(game.resolve(OLD).resolve(relative), target);
            }
        }
        return target;
    }

    /** Copies {@code old} to {@code now} when only the old one exists. True when it copied; the old file stays. */
    public static boolean adopt(Path old, Path now) throws IOException {
        if (Files.exists(now) || !Files.isRegularFile(old)) {
            return false;
        }
        if (now.getParent() != null) {
            Files.createDirectories(now.getParent());
        }
        Files.copy(old, now);
        return true;
    }

    /** {@link #adopt} that logs instead of throwing, for use at load and login. */
    static void adoptQuietly(Path old, Path now) {
        try {
            if (adopt(old, now)) {
                NodeTracker.LOG.info("Copied {} to {}", old, now);
            }
        } catch (IOException e) {
            NodeTracker.LOG.warn("Could not copy {} to {}", old, now, e);
        }
    }
}

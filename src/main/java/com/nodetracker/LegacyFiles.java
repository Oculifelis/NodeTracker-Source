package com.nodetracker;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;

/** Files kept under the mod's old id, "nodetracker", before it became "nodeatlas". */
public final class LegacyFiles {
    public static final String OLD = "nodetracker";
    private static final String DEFAULT_PORT = ":25565";

    private LegacyFiles() {
    }

    /** Save-folder names are already valid as one filesystem component on this computer. */
    static Path worldLog(Path game, String name, long seed) throws IOException {
        Path folder = game.resolve("nodeatlas/worlds").resolve(name);
        Path log = folder.resolve("nodes.json");
        Path seedFile = folder.resolve("seed.txt");
        String now = Long.toString(seed);
        String before = Files.exists(seedFile) ? Files.readString(seedFile).strip() : "";
        if (before.equals(now)) {
            return log;
        }
        if (before.isEmpty()) {
            if (!sharedWorldName(game, name)) {
                adoptLog(game, name, log);
            }
        } else if (before.matches("-?\\d+")) {
            // A new world took the name of an old one. The old log stays beside the new one and returns with its seed.
            if (Files.exists(log)) {
                Files.move(log, folder.resolve("nodes-" + before + ".json"), StandardCopyOption.REPLACE_EXISTING);
            }
            Path own = folder.resolve("nodes-" + now + ".json");
            if (Files.exists(own)) {
                Files.move(own, log);
            }
        }
        Files.createDirectories(folder);
        Files.writeString(seedFile, now);
        return log;
    }

    /** True when the old folder for this name could also hold the log of a server or of another save. */
    private static boolean sharedWorldName(Path game, String name) throws IOException {
        if (name.matches("(.*\\..*|localhost)_\\d{1,5}")) {
            return true;
        }
        Path saves = game.resolve("saves");
        if (!Files.isDirectory(saves)) {
            return false;
        }
        try (var all = Files.list(saves)) {
            return all.map(p -> p.getFileName().toString())
                    .anyMatch(n -> !n.equals(name) && n.replaceAll("[^A-Za-z0-9._ -]", "_").equals(name));
        }
    }

    static Path serverLog(Path game, String endpoint, String legacy) throws IOException {
        String address = endpoint.toLowerCase(java.util.Locale.ROOT);
        if (address.endsWith(DEFAULT_PORT)) {
            String host = address.substring(0, address.length() - DEFAULT_PORT.length());
            // A bare IPv6 address can end in the same characters.
            if (host.indexOf(':') < 0 || host.endsWith("]")) {
                address = host;
            }
        }
        Path log = serverFile(game, address);
        joinLogs(serverFile(game, address + DEFAULT_PORT), log);
        return Files.exists(game.resolve("saves").resolve(legacy)) ? log : adoptLog(game, legacy, log);
    }

    private static Path serverFile(Path game, String address) {
        var bytes = address.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        String key = java.util.UUID.nameUUIDFromBytes(bytes).toString();
        return game.resolve("nodeatlas/servers").resolve(key).resolve("nodes.json");
    }

    /** 0.3.1 kept a second log for an address written with the default port. The newer scan of each node wins. */
    private static void joinLogs(Path extra, Path log) throws IOException {
        if (!Files.isRegularFile(extra)) {
            return;
        }
        if (!Files.exists(log)) {
            adopt(extra, log);
        } else {
            try {
                var nodes = new ArrayList<>(NodeLog.read(log));
                for (TrackedNode node : NodeLog.read(extra)) {
                    var same = nodes.stream().filter(n -> n.sameSpot(node.dimension(), node.pos())).findFirst();
                    if (same.isEmpty() || same.get().seen() < node.seen()) {
                        same.ifPresent(nodes::remove);
                        nodes.add(node);
                    }
                }
                NodeLog.write(log, nodes);
            } catch (IOException | RuntimeException e) {
                NodeTracker.LOG.warn("Could not join {} into {}", extra, log, e);
                return;
            }
        }
        Files.move(extra, extra.resolveSibling("nodes-joined.json"), StandardCopyOption.REPLACE_EXISTING);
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

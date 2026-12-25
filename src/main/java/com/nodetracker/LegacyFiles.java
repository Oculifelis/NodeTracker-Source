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
    /** Characters 0.3.0 and older kept in a log folder name; every other character became "_". */
    private static final String KEPT = "[^A-Za-z0-9._ -]";

    private LegacyFiles() {
    }

    /** Save-folder names are already valid as one filesystem component on this computer. */
    static Path worldLog(Path game, String name, long seed) throws IOException {
        Path folder = game.resolve("nodeatlas/worlds").resolve(name);
        Path log = folder.resolve("nodes.json");
        Path seedFile = folder.resolve("seed.txt");
        String now = Long.toString(seed);
        String before = Files.exists(seedFile) ? Files.readString(seedFile).strip() : "";
        String legacy = legacyName(name);
        if (!legacy.equals(name) && (before.isEmpty() || before.equals(now))) {
            // 0.3.1 and 0.3.1.1 never looked for the old log of a save whose name had other characters. A world first
            // opened on one of them may already have a new log, so the old nodes are added once without replacing any.
            Path checked = folder.resolve("legacy-checked");
            if (!Files.exists(checked) && (sharedName(game, legacy, name) || mergeLegacy(game, legacy, log))) {
                Files.createDirectories(folder);
                Files.writeString(checked, legacy);
            }
        }
        if (before.equals(now)) {
            return log;
        }
        if (before.isEmpty()) {
            if (legacy.equals(name) && !sharedName(game, legacy, name)) {
                adoptLog(game, legacy, log);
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

    /**
     * The original's SaveDeletionEvent: deleting a save also deletes its node log, so a new world of the same name starts
     * empty. The 0.3.0 log of that save goes too, unless its old folder name could belong to another save or a server.
     */
    public static void forgetWorld(Path game, String name) {
        try {
            Path worlds = game.resolve("nodeatlas/worlds").toAbsolutePath().normalize();
            Path folder = worlds.resolve(name).normalize();
            if (!name.isEmpty() && worlds.equals(folder.getParent()) && Files.isDirectory(folder)) {
                try (var all = Files.walk(folder)) {
                    for (Path p : all.sorted(java.util.Comparator.reverseOrder()).toList()) {
                        Files.deleteIfExists(p);
                    }
                }
            }
            String legacy = legacyName(name);
            if (!sharedName(game, legacy, name)) {
                for (Path old : legacyLogs(game, legacy)) {
                    Files.deleteIfExists(old);
                    try (var rest = Files.list(old.getParent())) {
                        if (rest.findAny().isEmpty()) {
                            Files.delete(old.getParent());
                        }
                    } catch (java.nio.file.NoSuchFileException gone) {
                        // There was no old folder.
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            NodeTracker.LOG.warn("Could not delete the node log of deleted world {}", name, e);
        }
    }

    /** The log folder name 0.3.0 and older used for a save folder or a host_port pair. */
    static String legacyName(String name) {
        return name.replaceAll(KEPT, "_");
    }

    /** True when 0.3.0 replaced more than half of a save name, so its old folder says little about which save it was. */
    private static boolean mostlyLost(String name) {
        long kept = name.codePoints().filter(c -> !new String(Character.toChars(c)).matches(KEPT)).count();
        return kept * 2 < name.codePointCount(0, name.length()) || !name.codePoints().anyMatch(Character::isLetterOrDigit)
                || legacyName(name).chars().noneMatch(c -> c != '_' && c != ' ' && c != '.' && c != '-');
    }

    /**
     * True when the old folder {@code legacy} could also hold the log of a server or of a save other than {@code own}
     * (null for a server).
     */
    private static boolean sharedName(Path game, String legacy, String own) throws IOException {
        // host.name_port, localhost_port, or an IPv6 address with ":" turned to "_" (full, or shortened with "::").
        if (own != null && mostlyLost(own)) {
            return true;
        }
        if (own != null && legacy.matches("(.*\\..*|localhost|([0-9A-Fa-f]{1,4}_){7}[0-9A-Fa-f]{1,4}|[0-9A-Fa-f_]*__[0-9A-Fa-f_]*)_\\d{1,5}")) {
            return true;
        }
        Path saves = game.resolve("saves");
        if (!Files.isDirectory(saves)) {
            return false;
        }
        try (var all = Files.list(saves)) {
            return all.map(p -> p.getFileName().toString()).anyMatch(n -> !n.equals(own) && legacyName(n).equals(legacy));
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
        // An IPv6 host keeps its ":" in the raw name, which is not a valid file name on Windows.
        String old = legacyName(legacy);
        return sharedName(game, old, null) ? log : adoptLog(game, old, log);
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

    private static Path adoptLog(Path game, String legacy, Path target) throws IOException {
        if (!Files.exists(target)) {
            for (Path old : legacyLogs(game, legacy)) {
                if (adopt(old, target)) {
                    break;
                }
            }
        }
        return target;
    }

    /**
     * Adds the nodes of the old log for {@code legacy} to {@code log}, where {@code log} has no newer scan of the same
     * spot. The old file stays. True when done, or when there was nothing to add; false when a file could not be read.
     */
    private static boolean mergeLegacy(Path game, String legacy, Path log) throws IOException {
        for (Path old : legacyLogs(game, legacy)) {
            if (!Files.isRegularFile(old)) {
                continue;
            }
            if (adopt(old, log)) {
                return true;
            }
            try {
                var nodes = new ArrayList<>(NodeLog.read(log));
                boolean changed = false;
                for (TrackedNode node : NodeLog.read(old)) {
                    var same = nodes.stream().filter(n -> n.sameSpot(node.dimension(), node.pos())).findFirst();
                    if (same.isEmpty() || same.get().seen() < node.seen()) {
                        same.ifPresent(nodes::remove);
                        nodes.add(node);
                        changed = true;
                    }
                }
                if (changed) {
                    NodeLog.write(log, nodes);
                }
                return true;
            } catch (IOException | RuntimeException e) {
                NodeTracker.LOG.warn("Could not add {} to {}", old, log, e);
                return false;
            }
        }
        return true;
    }

    /**
     * Where 0.3.0 (nodeatlas) and older builds (nodetracker) kept the log for {@code legacy}, first one first. Empty
     * unless the name is one plain folder directly inside those folders and not one of the current log folders.
     */
    static java.util.List<Path> legacyLogs(Path game, String legacy) {
        if (!legacy.matches("[A-Za-z0-9._ -]+") || legacy.matches("[. ]*") || legacy.equalsIgnoreCase("worlds")
                || legacy.equalsIgnoreCase("servers")) {
            return java.util.List.of();
        }
        var out = new ArrayList<Path>();
        for (String root : new String[] {"nodeatlas", OLD}) {
            try {
                Path base = game.resolve(root).toAbsolutePath().normalize();
                Path old = base.resolve(legacy).resolve("nodes.json").normalize();
                if (old.getParent() != null && base.equals(old.getParent().getParent())) {
                    out.add(old);
                }
            } catch (java.nio.file.InvalidPathException e) {
                // A name this computer cannot use as a folder (a trailing space on Windows) had no old log here.
            }
        }
        return out;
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

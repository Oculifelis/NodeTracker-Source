package com.nodetracker;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.NoSuchFileException;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/**
 * The scanned nodes of the world or server the player is in, kept in {@code nodeatlas/<world>/nodes.json} under the
 * game directory (the original's per-world folder), and the node the arrow points to.
 */
public final class NodeLog {
    private static final Logger LOG = LogUtils.getLogger();
    private static final List<TrackedNode> NODES = new ArrayList<>();
    private static Path file;
    private static TrackedNode marked;
    private static int version;

    private NodeLog() {
    }

    public static List<TrackedNode> nodes() {
        return NODES;
    }

    public static TrackedNode marked() {
        return marked;
    }

    /** Goes up on every change to the log or the mark, so map markers know when to redraw. */
    public static int version() {
        return version;
    }

    public static void mark(TrackedNode node) {
        marked = node;
        version++;
    }

    static void open(Path path) {
        close();
        try {
            NODES.addAll(read(path));
        } catch (NoSuchFileException missing) {
            // A new world gets its first file on a successful scan.
        } catch (IOException | RuntimeException e) {
            LOG.error("Cannot read {}. Repair it and rejoin to resume saving nodes.", path, e);
            return;
        }
        file = path;
    }

    static List<TrackedNode> read(Path path) throws IOException {
        var json = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
        return TrackedNode.CODEC.listOf().parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    static void close() {
        NODES.clear();
        marked = null;
        file = null;
        version++;
    }

    /** Adds a node, or updates the one already logged at that spot. */
    static boolean record(TrackedNode node) {
        return update(node, true);
    }

    public static void remove(TrackedNode node) {
        tryRemove(node);
    }

    static boolean tryRemove(TrackedNode node) {
        return update(node, false);
    }

    private static boolean update(TrackedNode node, boolean keep) {
        if (file == null) {
            return false;
        }
        List<TrackedNode> next;
        // Another client can share this file, so each change starts from what is on disk now.
        try {
            Files.createDirectories(file.getParent());
            try (var channel = FileChannel.open(file.resolveSibling("nodes.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    var lock = channel.lock()) {
                next = new ArrayList<>(Files.exists(file) ? read(file) : NODES);
                next.removeIf(n -> n.sameSpot(node.dimension(), node.pos()));
                if (keep) {
                    next.add(node);
                }
                write(file, next);
            }
        } catch (IOException | RuntimeException e) {
            LOG.error("Could not save {}", file, e);
            return false;
        }
        NODES.clear();
        NODES.addAll(next);
        if (marked != null && marked.sameSpot(node.dimension(), node.pos())) {
            marked = keep ? node : null;
        }
        version++;
        return true;
    }

    public static boolean has(ResourceLocation dim, BlockPos pos) {
        return NODES.stream().anyMatch(n -> n.sameSpot(dim, pos));
    }

    static void write(Path file, List<TrackedNode> nodes) throws IOException {
        var json = TrackedNode.CODEC.listOf().encodeStart(JsonOps.INSTANCE, nodes).getOrThrow();
        Path parent = Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(parent, ".nodes-", ".tmp");
        try {
            Files.writeString(temp, new GsonBuilder().setPrettyPrinting().create().toJson(json), StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}

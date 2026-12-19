package com.nodetracker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public final class AtlasRulesTest {
    @TempDir
    Path game;

    private static TrackedNode node(int x, int amount, long time) {
        return new TrackedNode(ResourceLocation.fromNamespaceAndPath("minecraft", "overworld"), new BlockPos(x, 64, 0), "normal",
                Optional.empty(), amount == 0 ? Map.of() : Map.of("thaumaturge:aer", amount), time, List.of(), false);
    }

    private void put(String path, TrackedNode... nodes) throws Exception {
        NodeLog.write(game.resolve(path), List.of(nodes));
    }

    @Test
    void newWorldWithAnOldNameStartsEmpty() throws Exception {
        NodeLog.open(LegacyFiles.worldLog(game, "Home", 11));
        assertTrue(NodeLog.record(node(1, 5, 1)));
        NodeLog.open(LegacyFiles.worldLog(game, "Home", 22));
        assertTrue(NodeLog.nodes().isEmpty());
        assertTrue(NodeLog.record(node(2, 5, 1)));
        NodeLog.open(LegacyFiles.worldLog(game, "Home", 11));
        assertEquals(List.of(node(1, 5, 1)), NodeLog.nodes());
        NodeLog.open(LegacyFiles.worldLog(game, "Home", 22));
        assertEquals(List.of(node(2, 5, 1)), NodeLog.nodes());
    }

    @Test
    void sharedOldNamesAreNotImported() throws Exception {
        put("nodeatlas/A_B/nodes.json", node(1, 5, 1));
        Files.createDirectories(game.resolve("saves/A+B"));
        Files.createDirectories(game.resolve("saves/A_B"));
        assertFalse(Files.exists(LegacyFiles.worldLog(game, "A_B", 1)));
        put("nodeatlas/My_World/nodes.json", node(1, 5, 1));
        assertTrue(Files.exists(LegacyFiles.worldLog(game, "My_World", 1)));
        put("nodeatlas/example.test_25565/nodes.json", node(1, 5, 1));
        assertFalse(Files.exists(LegacyFiles.worldLog(game, "example.test_25565", 1)));
        assertTrue(Files.exists(LegacyFiles.serverLog(game, "example.test", "example.test_25565")));
    }

    @Test
    void defaultPortOpensTheSameLog() throws Exception {
        Path plain = LegacyFiles.serverLog(game, "Example.test", "a_25565");
        assertEquals(plain, LegacyFiles.serverLog(game, "example.test:25565", "a_25565"));
        assertFalse(plain.equals(LegacyFiles.serverLog(game, "example.test:25566", "a_25566")));
        assertEquals(LegacyFiles.serverLog(game, "[::1]", "b_25565"), LegacyFiles.serverLog(game, "[::1]:25565", "b_25565"));
        assertFalse(LegacyFiles.serverLog(game, "fe80::1:25565", "c_1").equals(LegacyFiles.serverLog(game, "fe80::1", "c_1")));
    }

    @Test
    void splitServerLogsAreJoined() throws Exception {
        String key = java.util.UUID.nameUUIDFromBytes("example.test:25565".getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        String extra = "nodeatlas/servers/" + key + "/nodes.json";
        put(extra, node(1, 5, 1));
        Path log = LegacyFiles.serverLog(game, "example.test", "x_25565");
        assertEquals(List.of(node(1, 5, 1)), NodeLog.read(log));
        assertFalse(Files.exists(game.resolve(extra)));
        put(extra, node(1, 9, 2), node(2, 3, 1));
        LegacyFiles.serverLog(game, "example.test", "x_25565");
        assertEquals(Set.of(node(1, 9, 2), node(2, 3, 1)), Set.copyOf(NodeLog.read(log)));
    }

    @Test
    void keepsScansFromASecondClient() throws Exception {
        Path log = LegacyFiles.serverLog(game, "example.test", "x_25565");
        NodeLog.open(log);
        assertTrue(NodeLog.record(node(1, 5, 1)));
        var other = new ArrayList<>(NodeLog.read(log));
        other.add(node(2, 5, 1));
        NodeLog.write(log, other);
        assertTrue(NodeLog.record(node(3, 5, 1)));
        assertEquals(List.of(node(1, 5, 1), node(2, 5, 1), node(3, 5, 1)), NodeLog.read(log));
        assertEquals(3, NodeLog.nodes().size());
    }

    @Test
    void savesADrainedNode() throws Exception {
        Path log = LegacyFiles.worldLog(game, "Drained", 1);
        NodeLog.open(log);
        assertTrue(NodeLog.record(node(1, 5, 1)) && NodeLog.record(node(1, 0, 2)));
        assertEquals(List.of(node(1, 0, 2)), NodeLog.read(log));
    }

    @Test
    void lookRayStopsAtACrossedCorner() {
        Vec3 eye = new Vec3(0.10, 64.5, 0.09);
        Vec3 end = eye.add(new Vec3(1, 0, 1).normalize().scale(16));
        BlockPos stone = new BlockPos(1, 64, 0);
        BlockPos node = new BlockPos(2, 64, 2);
        assertEquals(Optional.empty(), LookRay.find(eye, end, node::equals, stone::equals));
        assertEquals(Optional.of(node), LookRay.find(eye, end, node::equals, p -> false));
        assertEquals(Optional.of(stone), LookRay.find(eye, end, stone::equals, p -> false));
    }

    @Test
    void shippedListsCoverTheDefaultTags() {
        assertEquals(Set.of("technomancy:node_dynamo", "praxismechanica:node_dynamo"), AtlasTags.shippedBlocks("node_drainers"));
        assertTrue(AtlasTags.shippedBlocks("node_tools").containsAll(AtlasTags.shippedBlocks("node_drainers")));
        assertTrue(AtlasTags.shippedBlocks("node_tools").contains("thaumaturgicbases:node_linker"));
    }

    @Test
    void savesWithOtherCharactersKeepTheirOldLog() throws Exception {
        for (String name : List.of("New World (1)", "Bob's Base", "W\u00f6rld", "Skyblock [v2]")) {
            String legacy = LegacyFiles.legacyName(name);
            put("nodeatlas/" + legacy + "/nodes.json", node(7, 3, 5));
            Path log = LegacyFiles.worldLog(game, name, 9);
            assertEquals(List.of(node(7, 3, 5)), NodeLog.read(log), name);
            assertTrue(Files.exists(game.resolve("nodeatlas/" + legacy + "/nodes.json")), name);
        }
        assertEquals("New World _1_", LegacyFiles.legacyName("New World (1)"));
        assertEquals("W_rld", LegacyFiles.legacyName("W\u00f6rld"));
    }

    @Test
    void worldOpenedOnTheBrokenBuildGetsItsOldNodesOnce() throws Exception {
        // 0.3.1.1 opened "Bob's Base" without its old log: a new log with one newer scan of an old spot and one new spot.
        put("nodeatlas/Bob_s Base/nodes.json", node(1, 2, 5), node(2, 4, 5));
        put("nodeatlas/worlds/Bob's Base/nodes.json", node(1, 9, 50), node(3, 1, 50));
        Files.writeString(game.resolve("nodeatlas/worlds/Bob's Base/seed.txt"), "9");
        Path log = LegacyFiles.worldLog(game, "Bob's Base", 9);
        List<TrackedNode> merged = NodeLog.read(log);
        assertEquals(3, merged.size());
        assertTrue(merged.contains(node(1, 9, 50)), "newer scan kept");
        assertTrue(merged.contains(node(2, 4, 5)), "old spot added");
        assertTrue(merged.contains(node(3, 1, 50)), "new spot kept");
        // Deleting a node afterwards stays deleted.
        NodeLog.write(log, List.of(node(3, 1, 50)));
        assertEquals(List.of(node(3, 1, 50)), NodeLog.read(LegacyFiles.worldLog(game, "Bob's Base", 9)));
    }

    @Test
    void sharedOrUnsafeOldNamesAreNotRead() throws Exception {
        put("nodeatlas/Bob_s Base/nodes.json", node(1, 2, 5));
        Files.createDirectories(game.resolve("saves/Bob's Base"));
        Files.createDirectories(game.resolve("saves/Bob_s Base"));
        assertFalse(Files.exists(LegacyFiles.worldLog(game, "Bob's Base", 1)));
        put("nodeatlas/0_0_0_0_0_0_0_1_25565/nodes.json", node(1, 2, 5));
        assertFalse(Files.exists(LegacyFiles.worldLog(game, "0_0_0_0_0_0_0_1_25565", 1)));
        put("nodeatlas/__1_25565/nodes.json", node(1, 2, 5));
        assertFalse(Files.exists(LegacyFiles.worldLog(game, "__1_25565", 1)));
        put("nodeatlas/__ ___/nodes.json", node(1, 2, 5));
        assertFalse(Files.exists(LegacyFiles.worldLog(game, "\u68ee\u6797 \u5c71\u8c37\u6751", 1)));
        for (String bad : List.of("..", ".", " ", "worlds", "Servers", "a/b", "a\\b", "")) {
            assertTrue(LegacyFiles.legacyLogs(game, bad).isEmpty(), bad);
        }
        for (Path p : LegacyFiles.legacyLogs(game, "...x")) {
            assertTrue(p.normalize().startsWith(game.toAbsolutePath().normalize()), p.toString());
        }
    }

    @Test
    void ipv6ServerOpensAndKeepsItsOldLog() throws Exception {
        put("nodeatlas/0_0_0_0_0_0_0_1_25565/nodes.json", node(4, 2, 5));
        Path log = LegacyFiles.serverLog(game, "[::1]:25565", "0:0:0:0:0:0:0:1_25565");
        assertEquals(List.of(node(4, 2, 5)), NodeLog.read(log));
        assertEquals(log, LegacyFiles.serverLog(game, "[::1]", "0:0:0:0:0:0:0:1_25565"));
        Path scoped = LegacyFiles.serverLog(game, "[fe80::1%eth0]:25566", "fe80:0:0:0:0:0:0:1%eth0_25566");
        assertFalse(Files.exists(scoped));
    }
}

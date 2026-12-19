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
}

package com.nodetracker;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

public final class AtlasStorageTest {
    @org.junit.jupiter.api.io.TempDir
    Path game;

    @org.junit.jupiter.api.Test
    void preservesWorldIsolationAndRecoversAfterRepair() throws Exception {
        var dim = ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");
        var node = new TrackedNode(dim, new BlockPos(1, 64, 2), "normal", Optional.empty(),
                Map.of("thaumaturge:aer", 12), 42, List.of(), false);
        Path first = LegacyFiles.worldLog(game, "世界", 1);
        Path second = LegacyFiles.worldLog(game, "基地", 1);
        NodeLog.open(first);
        check(NodeLog.record(node), "save a scan");
        NodeLog.open(second);
        check(NodeLog.nodes().isEmpty(), "worlds have separate ledgers");
        NodeLog.open(first);
        check(NodeLog.nodes().equals(List.of(node)), "reload the scan");
        NodeLog.mark(node);
        check(NodeLog.tryRemove(node) && NodeLog.marked() == null, "delete the marked node");
        NodeLog.open(first);
        check(NodeLog.nodes().isEmpty(), "persist the deletion");
        for (String invalid : List.of("[", "[{}, {}]")) {
            Files.writeString(first, invalid);
            NodeLog.open(first);
            check(!NodeLog.record(node) && !NodeLog.tryRemove(node), "reject edits after a read failure");
            check(Files.readString(first).equals(invalid), "preserve the original file");
        }
        Files.writeString(first, "[]");
        NodeLog.open(first);
        check(NodeLog.record(node), "resume after repair");
        Path old = game.resolve("nodeatlas/My World/nodes.json");
        Files.createDirectories(old.getParent());
        Files.copy(first, old);
        Path migrated = LegacyFiles.worldLog(game, "My World", 1);
        check(Files.mismatch(old, migrated) == -1, "migrate a pre-0.3.1 log");
        Files.writeString(old, "[]");
        check(Files.mismatch(old, LegacyFiles.worldLog(game, "My World", 1)) != -1, "migrate only once");
        Path ambiguous = game.resolve("nodeatlas/__/nodes.json");
        Files.createDirectories(ambiguous.getParent());
        Files.copy(first, ambiguous);
        check(!Files.exists(LegacyFiles.worldLog(game, "森林", 1)), "leave ambiguous history unassigned");
        check(!LegacyFiles.serverLog(game, "example.com", "example.com_25565")
                .equals(LegacyFiles.worldLog(game, "example.com_25565", 1)), "separate servers and local saves");
    }

    private static void check(boolean passed, String name) {
        if (!passed) throw new AssertionError(name);
    }
}

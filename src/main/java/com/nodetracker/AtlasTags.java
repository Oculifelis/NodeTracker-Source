package com.nodetracker;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * This mod's tags as the current server supplies them. A server can run Thaumaturge without Node Atlas, and then the
 * lists shipped in this jar stand in for the missing tags. An empty tag from the server stays empty.
 */
public final class AtlasTags {
    private static final Map<String, Set<String>> SHIPPED = new ConcurrentHashMap<>();
    /** Names of this mod's tags in the last tag packet, per registry. */
    private static final Map<ResourceKey<?>, Set<ResourceLocation>> RECEIVED = new ConcurrentHashMap<>();

    private AtlasTags() {
    }

    /**
     * Called for every registry in a tag packet. The item and block registries keep an empty copy of every tag an
     * earlier world defined, so they cannot tell a missing tag from an empty one.
     */
    public static void received(ResourceKey<?> registry, Set<ResourceLocation> names) {
        Set<ResourceLocation> ours = new HashSet<>();
        for (ResourceLocation name : names) {
            if (name.getNamespace().equals(NodeTracker.MODID)) {
                ours.add(name);
            }
        }
        RECEIVED.put(registry, ours);
    }

    static boolean missing(TagKey<?> tag, HolderLookup.Provider registries) {
        Set<ResourceLocation> names = RECEIVED.get(tag.registry());
        return names != null && !names.contains(tag.location()) || !known(tag, registries);
    }

    private static <T> boolean known(TagKey<T> tag, HolderLookup.Provider registries) {
        return registries.lookup(tag.registry()).flatMap(r -> r.get(tag)).isPresent();
    }

    static Predicate<BlockState> blocks(TagKey<Block> tag, HolderLookup.Provider registries) {
        if (!missing(tag, registries)) {
            return state -> state.is(tag);
        }
        Set<String> ids = shippedBlocks(tag.location().getPath());
        return state -> ids.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    /** Block ids in one of this jar's own tag files, nested tags included. */
    static Set<String> shippedBlocks(String name) {
        Set<String> known = SHIPPED.get(name);
        if (known == null) {
            known = new HashSet<>();
            try (var in = AtlasTags.class.getResourceAsStream("/data/nodeatlas/tags/block/" + name + ".json")) {
                if (in == null) {
                    throw new IOException("Missing tag file");
                }
                Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
                for (var value : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("values")) {
                    String id = value instanceof JsonObject o ? o.get("id").getAsString() : value.getAsString();
                    if (id.startsWith("#nodeatlas:")) {
                        known.addAll(shippedBlocks(id.substring("#nodeatlas:".length())));
                    } else {
                        known.add(id);
                    }
                }
            } catch (IOException | RuntimeException e) {
                NodeTracker.LOG.error("Could not read the shipped block list {}", name, e);
            }
            SHIPPED.put(name, known);
        }
        return known;
    }
}

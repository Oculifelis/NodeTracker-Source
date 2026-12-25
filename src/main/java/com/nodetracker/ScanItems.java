package com.nodetracker;

import com.leclowndu93150.thaumaturge.registry.TTItems;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class ScanItems {
    private static final TagKey<Item> SCANNERS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath("nodeatlas", "scanning_items"));

    private ScanItems() {}

    static boolean accepts(ItemStack held, HolderLookup.Provider registries) {
        // A remote server can run Thaumaturge without Node Atlas or its tag.
        if (AtlasTags.missing(SCANNERS, registries)) {
            return held.is(TTItems.THAUMOMETER.get());
        }
        return held.is(SCANNERS);
    }

    /** The first item that can scan here, for the empty list message; empty when held items cannot scan. */
    static Optional<Item> firstScanner(HolderLookup.Provider registries) {
        if (AtlasTags.missing(SCANNERS, registries)) {
            return Optional.of(TTItems.THAUMOMETER.get());
        }
        return registries.lookup(Registries.ITEM).flatMap(r -> r.get(SCANNERS))
                .flatMap(set -> set.stream().findFirst()).map(Holder::value);
    }
}

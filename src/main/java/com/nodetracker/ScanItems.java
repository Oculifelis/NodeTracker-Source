package com.nodetracker;

import com.leclowndu93150.thaumaturge.registry.TTItems;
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
        if (registries.lookupOrThrow(Registries.ITEM).get(SCANNERS).isEmpty()) {
            return held.is(TTItems.THAUMOMETER.get());
        }
        return held.is(SCANNERS);
    }
}

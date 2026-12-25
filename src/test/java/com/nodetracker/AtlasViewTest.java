package com.nodetracker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

public final class AtlasViewTest {
    private static final ResourceLocation OVERWORLD = ResourceLocation.fromNamespaceAndPath("minecraft", "overworld");
    private static final ResourceLocation NETHER = ResourceLocation.fromNamespaceAndPath("minecraft", "the_nether");

    private static TrackedNode node(ResourceLocation dim, int x, int z, Map<String, Integer> aspects) {
        return new TrackedNode(dim, new BlockPos(x, 64, z), "normal", Optional.empty(), aspects, 1, List.of(), false);
    }

    @Test
    void anotherDimensionHasNoDistance() {
        assertTrue(Double.isNaN(AtlasView.flatDistance(NETHER, new BlockPos(0, 64, 0), OVERWORLD, 0.5, 0.5)));
        assertTrue(Double.isNaN(AtlasView.flatDistance(NETHER, new BlockPos(0, 64, 0), null, 0.5, 0.5)));
        assertEquals(5.0, AtlasView.flatDistance(OVERWORLD, new BlockPos(3, 64, 4), OVERWORLD, 0.5, 0.5), 1e-9);
        assertEquals("-", AtlasView.distanceText(Double.NaN));
    }

    @Test
    void otherDimensionSortsByPosition() {
        List<TrackedNode> list = new ArrayList<>(List.of(node(NETHER, 5, 0, Map.of()), node(NETHER, -3, 9, Map.of()),
                node(NETHER, -3, 2, Map.of())));
        list.sort(AtlasView.order("distance", n -> Double.NaN));
        assertEquals(List.of(-3, -3, 5), list.stream().map(n -> n.pos().getX()).toList());
        assertEquals(2, list.get(0).pos().getZ());
    }

    @Test
    void distanceFitsItsColumn() {
        assertEquals("0", AtlasView.distanceText(0.2));
        assertEquals("9999", AtlasView.distanceText(9999.4));
        assertEquals("12k", AtlasView.distanceText(12_345));
        assertEquals("999k", AtlasView.distanceText(999_999));
        assertEquals("29M", AtlasView.distanceText(29_999_984));
        for (double d : new double[] {9999, 10_000, 999_999, 1_000_000, 42_000_000}) {
            assertTrue(AtlasView.distanceText(d).length() <= 4, String.valueOf(d));
        }
    }

    @Test
    void addedPrimalsGetColumnsAfterTheBaseSix() {
        List<String> cols = AtlasView.primals(List.of("thaumaturge:ignis", "otherpack:lux", "addon:void", "thaumaturge:aer"));
        assertEquals(AtlasView.BASE_PRIMALS, cols.subList(0, 6));
        assertEquals(List.of("addon:void", "otherpack:lux"), cols.subList(6, 8));
        assertEquals(AtlasView.BASE_PRIMALS, AtlasView.primals(List.of()));
        assertEquals(23, AtlasView.columnStep(6, 138));
        assertTrue(AtlasView.columnStep(8, 138) * 8 <= 138);
    }

    @Test
    void addedPrimalSortsAndFilters() {
        List<TrackedNode> list = new ArrayList<>(List.of(node(OVERWORLD, 1, 0, Map.of("addon:void", 2)),
                node(OVERWORLD, 2, 0, Map.of("addon:void", 9))));
        list.sort(AtlasView.order("addon:void", n -> n.pos().getX()));
        assertEquals(9, list.get(0).amount("addon:void"));
    }

    @Test
    void emptyMessageMatchesWhyTheListIsEmpty() {
        assertEquals("nodeatlas.screen.empty_filter", AtlasView.emptyKey(true, true, true));
        assertEquals("nodeatlas.screen.empty", AtlasView.emptyKey(false, true, false));
        assertEquals("nodeatlas.screen.empty_goggles", AtlasView.emptyKey(false, false, true));
        assertEquals("nodeatlas.screen.empty_none", AtlasView.emptyKey(false, false, false));
    }

    @Test
    void typeTooltipListsEveryCompound() {
        var aspects = new java.util.LinkedHashMap<String, Integer>();
        aspects.put("thaumaturge:aer", 20);
        aspects.put("thaumaturge:victus", 3);
        aspects.put("thaumaturge:lux", 9);
        aspects.put("thaumaturge:herba", 3);
        aspects.put("thaumaturge:motus", 1);
        aspects.put("thaumaturge:gelum", 7);
        var compounds = AtlasView.compounds(aspects, AtlasView.BASE_PRIMALS);
        assertEquals(List.of("thaumaturge:lux", "thaumaturge:gelum", "thaumaturge:herba", "thaumaturge:victus", "thaumaturge:motus"),
                List.copyOf(compounds.keySet()));
        assertEquals(9, compounds.get("thaumaturge:lux"));
        assertTrue(AtlasView.compounds(Map.of("thaumaturge:aer", 4), AtlasView.BASE_PRIMALS).isEmpty());
        assertEquals("aspect.thaumaturge.lux", AtlasView.aspectKey("thaumaturge:lux"));
        assertEquals("aspect.otherpack.ventus", AtlasView.aspectKey("otherpack:ventus"));
    }

    @Test
    void lastScannedShowsLocalTime() {
        String text = AtlasView.scannedAt(0L, java.time.ZoneOffset.UTC, java.util.Locale.US);
        assertTrue(text.contains("1970") && text.contains("Jan"), text);
    }
}

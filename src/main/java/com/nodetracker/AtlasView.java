package com.nodetracker;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/** Screen-free rules of the node list: which primal columns it shows, distances, sorting and the empty message. */
final class AtlasView {
    /** Thaumaturge's own primals, in the original's column order. */
    static final List<String> BASE_PRIMALS = List.of("thaumaturge:aer", "thaumaturge:aqua", "thaumaturge:ignis",
            "thaumaturge:ordo", "thaumaturge:perditio", "thaumaturge:terra");

    private AtlasView() {}

    /**
     * The primal columns: the six base primals first, then any other registered primal by id. With no registry to read
     * (no world loaded) the six base primals.
     */
    static List<String> primals(Collection<String> registeredPrimals) {
        List<String> out = new ArrayList<>(BASE_PRIMALS);
        TreeSet<String> extra = new TreeSet<>(registeredPrimals);
        extra.removeAll(BASE_PRIMALS);
        out.addAll(extra);
        return out;
    }

    /** Width of one primal column so that {@code count} columns fit in {@code span} pixels, at most the original 23. */
    static int columnStep(int count, int span) {
        return Math.max(10, Math.min(23, span / Math.max(1, count)));
    }

    /** Flat distance from the player to a node, or NaN when the node is in another dimension than the player. */
    static double flatDistance(ResourceLocation nodeDimension, BlockPos pos, ResourceLocation playerDimension, double px, double pz) {
        if (playerDimension == null || !playerDimension.equals(nodeDimension)) {
            return Double.NaN;
        }
        double dx = pos.getX() + 0.5 - px;
        double dz = pos.getZ() + 0.5 - pz;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** A distance that fits the four-character distance column: 9999, 12k, 999k, 12M; "-" for another dimension. */
    static String distanceText(double distance) {
        if (Double.isNaN(distance)) {
            return "-";
        }
        long d = Math.round(distance);
        if (d < 10_000) {
            return Long.toString(d);
        }
        if (d < 1_000_000) {
            return d / 1000 + "k";
        }
        return d / 1_000_000 + "M";
    }

    /**
     * List order. By distance, nearest first; nodes with no distance (another dimension) by X then Z. By an aspect, most
     * first, then the distance order.
     */
    static Comparator<TrackedNode> order(String sort, ToDoubleFunction<TrackedNode> distance) {
        Comparator<TrackedNode> byDistance = (a, b) -> {
            double da = distance.applyAsDouble(a);
            double db = distance.applyAsDouble(b);
            boolean na = Double.isNaN(da);
            boolean nb = Double.isNaN(db);
            if (na || nb) {
                if (na != nb) {
                    return na ? 1 : -1;
                }
                int c = Integer.compare(a.pos().getX(), b.pos().getX());
                return c != 0 ? c : Integer.compare(a.pos().getZ(), b.pos().getZ());
            }
            return Double.compare(da, db);
        };
        if (sort.equals("distance")) {
            return byDistance;
        }
        return Comparator.<TrackedNode>comparingInt(n -> -n.amount(sort)).thenComparing(byDistance);
    }

    /**
     * Language key of the message for an empty list. {@code dimensionHasNodes}: nodes are logged in this dimension but the
     * filter hides them all. {@code handheld}: some held item can scan. {@code goggles}: goggle scans are switched on.
     */
    static String emptyKey(boolean dimensionHasNodes, boolean handheld, boolean goggles) {
        if (dimensionHasNodes) {
            return "nodeatlas.screen.empty_filter";
        }
        if (handheld) {
            return "nodeatlas.screen.empty";
        }
        return goggles ? "nodeatlas.screen.empty_goggles" : "nodeatlas.screen.empty_none";
    }

    /**
     * The original's type tooltip: the aspects of a node that are not primal columns, most first, then by id. Every
     * amount is kept, so no compound is hidden when the list's "Other" column runs out of room.
     */
    static Map<String, Integer> compounds(Map<String, Integer> aspects, List<String> primals) {
        Map<String, Integer> out = new LinkedHashMap<>();
        aspects.entrySet().stream().filter(e -> !primals.contains(e.getKey()))
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .forEach(e -> out.put(e.getKey(), e.getValue()));
        return out;
    }

    /** Language key of an aspect's name, as Thaumaturge names it ({@code aspect.<namespace>.<path>}). */
    static String aspectKey(String aspect) {
        int colon = aspect.indexOf(':');
        return colon < 0 ? "aspect.thaumaturge." + aspect : "aspect." + aspect.substring(0, colon) + "." + aspect.substring(colon + 1);
    }

    /** The original's "Last Scanned" time: the local date and time, medium length, in the player's language. */
    static String scannedAt(long millis, ZoneId zone, Locale locale) {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale).withZone(zone)
                .format(Instant.ofEpochMilli(millis));
    }
}

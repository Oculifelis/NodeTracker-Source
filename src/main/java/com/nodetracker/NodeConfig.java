package com.nodetracker;

import net.neoforged.neoforge.common.ModConfigSpec;

/** The original's config (arrow offset from top centre, size, plain red arrow), the arrow style, switches for the arrow and goggle scans, and which map mods show logged nodes. */
public final class NodeConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue ARROW_X;
    public static final ModConfigSpec.IntValue ARROW_Y;
    public static final ModConfigSpec.DoubleValue ARROW_SIZE;
    public static final ModConfigSpec.BooleanValue ALT_ARROW;
    public static final ModConfigSpec.EnumValue<ArrowStyle> ARROW_STYLE;
    public static final ModConfigSpec.BooleanValue SHOW_ARROW;
    public static final ModConfigSpec.BooleanValue GOGGLE_SCAN;
    public static final ModConfigSpec.BooleanValue JOURNEYMAP;
    public static final ModConfigSpec.BooleanValue XAERO;
    public static final ModConfigSpec.BooleanValue FTB_CHUNKS;
    public static final ModConfigSpec.BooleanValue MAP_LABELS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        SHOW_ARROW = b.comment("Show the arrow to the marked node while wearing revealing goggles. Map markers stay either way.")
                .define("showArrow", true);
        ARROW_STYLE = b.comment("How the arrow looks: COMPASS (brass compass), DIAL (thaumometer dial), ARCANE (arcane arrow) or",
                        "STAR_CHART (star chart). Resource packs can redraw each one (textures/gui/pointer).")
                .defineEnum("arrowStyle", ArrowStyle.COMPASS);
        GOGGLE_SCAN = b.comment("Log nodes by using an empty hand or any item while wearing revealing goggles.",
                        "Scanner items such as the Thaumometer still log nodes when this is off.")
                .define("goggleScan", true);
        ARROW_X = b.comment("Arrow offset from the top centre of the screen, in GUI pixels").defineInRange("arrowX", 0, -2000, 2000);
        ARROW_Y = b.defineInRange("arrowY", 0, -2000, 2000);
        ARROW_SIZE = b.comment("Arrow size. The drawn styles keep whole pixels: under 1.5 they are 32 GUI pixels, 1.5 and up 64.",
                        "The plain red arrow scales freely, 1 = 64 GUI pixels.").defineInRange("arrowSize", 1.0, 0.1, 2.0);
        ALT_ARROW = b.comment("Use the plain red arrow instead of the arrow style").define("altArrow", false);
        JOURNEYMAP = b.comment("Show logged nodes on JourneyMap").define("journeymap", true);
        XAERO = b.comment("Show logged nodes as temporary waypoints on Xaero's Minimap and World Map").define("xaero", true);
        FTB_CHUNKS = b.comment("Show logged nodes on the FTB Chunks map and minimap").define("ftbChunks", true);
        MAP_LABELS = b.comment("Write the node type under each JourneyMap marker").define("mapLabels", false);
        SPEC = b.build();
    }

    private NodeConfig() {
    }
}

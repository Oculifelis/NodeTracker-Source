package com.nodetracker;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.TranslatableEnum;

/** The goggle pointer's look, picked in the client config. Each style's textures sit in textures/gui/pointer/<folder>. */
public enum ArrowStyle implements TranslatableEnum {
    COMPASS("compass"),
    DIAL("dial"),
    ARCANE("arcane"),
    STAR_CHART("star_chart");

    final String folder;

    ArrowStyle(String folder) {
        this.folder = folder;
    }

    @Override
    public Component getTranslatedName() {
        return Component.translatable("nodeatlas.arrow_style." + name().toLowerCase(Locale.ROOT));
    }
}

package com.nodetracker;

import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.leclowndu93150.thaumaturge.api.items.GogglesAccess;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * The original's GuiPointer: while revealing goggles are worn, a pointer at the top of the screen turns toward the
 * marked node, with its flat distance and whether it lies above, below or level. Four drawn styles (brass compass,
 * thaumometer dial, arcane arrow, star chart) built from textures in textures/gui/pointer, tinted by the node's main
 * aspect; or the plain red arrow drawn in code. The original's texture is not shipped.
 */
final class NodePointer implements LayeredDraw.Layer {
    private static final int SIZE = 64;
    private static final int SHADOW = 0x0C0814;
    private static final int DEFAULT_ASPECT = 0x9A6CFF;

    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        TrackedNode node = NodeLog.marked();
        if (!NodeConfig.SHOW_ARROW.get() || player == null || mc.level == null || node == null || mc.options.hideGui
                || !node.dimension().equals(mc.level.dimension().location()) || !GogglesAccess.wearsRevealingGear(player)) {
            return;
        }
        double dx = node.pos().getX() + 0.5 - player.getX();
        double dz = node.pos().getZ() + 0.5 - player.getZ();
        double direction = Math.toDegrees(Math.atan2(dx, dz)) + player.getYRot();
        int distance = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        String where = PointerMath.where(Mth.floor(player.getY()), node.pos().getY());
        if (NodeConfig.ALT_ARROW.get()) {
            plainArrow(g, mc, direction, distance, where);
            return;
        }
        int s = PointerMath.spriteScale(NodeConfig.ARROW_SIZE.get());
        int size = PointerMath.CELL * s;
        int cx = Math.round(g.guiWidth() / 2.0F + NodeConfig.ARROW_X.get());
        int left = cx - size / 2;
        int top = 4 + NodeConfig.ARROW_Y.get();
        long now = Util.getMillis();
        int frame = PointerMath.frame(-direction);
        int aspect = PointerMath.lift(aspectColour(mc, node));
        double pulse = PointerMath.pulse(distance, now);
        ArrowStyle style = NodeConfig.ARROW_STYLE.get();
        int ink;
        switch (style) {
            case DIAL -> {
                whole(g, "dial/base", left, top, s, 0xFFFFFF, 1);
                whole(g, "dial/glass_tint", left, top, s, aspect, 1);
                if (pulse >= 0) {
                    whole(g, "dial/pulse_tint", left, top, s, aspect, 0.35 + 0.65 * pulse);
                }
                turned(g, "dial/needle", left, top, s, frame, 0xFFFFFF, 1);
                whole(g, "dial/glint", left, top, s, 0xFFFFFF, 1);
                ink = 0xF4E2BE;
            }
            case ARCANE -> {
                int y = top + PointerMath.bob(now) * s;
                turned(g, "arcane/glow_tint", left, y, s, frame, aspect, 0.7);
                if (pulse >= 0) {
                    turned(g, "arcane/glow_tint", left, y, s, frame, aspect, pulse);
                }
                for (int k = 0; k < 3; k++) {
                    int[] m = PointerMath.mote(frame, k, now);
                    dot(g, left + m[0] * s, y + m[1] * s, s, aspect, m[2]);
                    if (m[2] > 117) {
                        dot(g, left + (m[0] + 1) * s, y + m[1] * s, s, aspect, m[2] / 3);
                        dot(g, left + m[0] * s, y + (m[1] + 1) * s, s, aspect, m[2] / 3);
                    }
                }
                turned(g, "arcane/arrow_tint", left, y, s, frame, aspect, 1);
                turned(g, "arcane/core", left, y, s, frame, 0xFFFFFF, 1);
                ink = PointerMath.mix(aspect, 0.55);
            }
            case STAR_CHART -> {
                whole(g, "star_chart/base", left, top, s, 0xFFFFFF, 1);
                turned(g, "star_chart/line", left, top, s, frame, 0xFFFFFF, 1);
                if (pulse >= 0) {
                    int[] tip = PointerMath.starTip(frame);
                    blit(g, "star_chart/pulse_tint", left + (tip[0] - 4) * s, top + (tip[1] - 4) * s, 0, 0, 9, 9, s, 9, 9,
                            aspect, 0.5 + 0.5 * pulse);
                }
                turned(g, PointerMath.twinkle(now) ? "star_chart/star_twinkle_tint" : "star_chart/star_tint", left, top, s,
                        frame, aspect, 1);
                ink = 0xE2E6FF;
            }
            default -> {
                whole(g, "compass/base", left, top, s, 0xFFFFFF, 1);
                if (pulse >= 0) {
                    whole(g, "compass/pulse_tint", left, top, s, aspect, 0.45 + 0.55 * pulse);
                }
                turned(g, "compass/needle", left, top, s, frame, 0xFFFFFF, 1);
                turned(g, "compass/needle_tint", left, top, s, frame, aspect, 1);
                ink = 0xFDECAA;
            }
        }
        label(g, mc, distance, where, cx, top + size + 2 * s, s, ink, PointerMath.mix(aspect, 0.4));
    }

    /** Distance line: the small pixel font when it has every letter, else the game font, both with the mark in front. */
    private static void label(GuiGraphics g, Minecraft mc, int distance, String where, int cx, int y, int s, int ink,
                              int markColour) {
        String text = Component.translatable("nodeatlas.pointer.short", distance).getString();
        int mark = where.equals("above") ? 0 : where.equals("below") ? 1 : 2;
        if (PointerMath.smallFontCovers(text)) {
            String up = text.toUpperCase(java.util.Locale.ROOT);
            int w = (5 + 2 + PointerMath.smallWidth(up)) * s;
            int x0 = cx - w / 2;
            // soft halo, firm drop shadow, then ink
            int[][] passes = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {1, 1}, {0, 0}};
            for (int p = 0; p < passes.length; p++) {
                boolean shadow = p < 5;
                double alpha = p < 4 ? 110 / 255.0 : 1;
                if (p == 4) {
                    alpha = 220 / 255.0;
                }
                int ox = passes[p][0] * s;
                int oy = passes[p][1] * s;
                blit(g, "marks", x0 + ox, y + oy, mark * 5, 0, 5, 5, s, 15, 5, shadow ? SHADOW : markColour, alpha);
                int x = x0 + 7 * s;
                for (int i = 0; i < up.length(); i++) {
                    char c = up.charAt(i);
                    int gw = PointerMath.glyphWidth(c);
                    blit(g, "small_font", x + ox, y + oy, PointerMath.glyphU(c), PointerMath.glyphV(c), gw, 5, s, 96, 36,
                            shadow ? SHADOW : ink, alpha);
                    x += (gw + 1) * s;
                }
            }
        } else {
            int w = 7 + mc.font.width(text);
            int x0 = cx - w / 2;
            blit(g, "marks", x0 + 1, y + 2, mark * 5, 0, 5, 5, 1, 15, 5, SHADOW, 220 / 255.0);
            blit(g, "marks", x0, y + 1, mark * 5, 0, 5, 5, 1, 15, 5, markColour, 1);
            g.drawString(mc.font, text, x0 + 7, y, 0xFF000000 | ink, true);
        }
    }

    private static int aspectColour(Minecraft mc, TrackedNode node) {
        String main = PointerMath.mainAspect(node.aspects());
        ResourceLocation id = main == null ? null : ResourceLocation.tryParse(main);
        if (id == null) {
            return DEFAULT_ASPECT;
        }
        return mc.level.registryAccess().registry(IAspect.REGISTRY_KEY).flatMap(r -> r.getOptional(id))
                .map(IAspect::color).orElse(DEFAULT_ASPECT);
    }

    private static ResourceLocation tex(String name) {
        return NodeTracker.id("textures/gui/pointer/" + name + ".png");
    }

    private static void whole(GuiGraphics g, String name, int x, int y, int s, int rgb, double alpha) {
        blit(g, name, x, y, 0, 0, PointerMath.CELL, PointerMath.CELL, s, PointerMath.CELL, PointerMath.CELL, rgb, alpha);
    }

    private static void turned(GuiGraphics g, String name, int x, int y, int s, int frame, int rgb, double alpha) {
        blit(g, name, x, y, frame % 8 * PointerMath.CELL, frame / 8 * PointerMath.CELL, PointerMath.CELL, PointerMath.CELL, s,
                PointerMath.SHEET, PointerMath.SHEET, rgb, alpha);
    }

    /** Draws a w x h part of a texture at scale s, tinted (a plain colour multiply) and faded. */
    private static void blit(GuiGraphics g, String name, int x, int y, int u, int v, int w, int h, int s, int texW,
                             int texH, int rgb, double alpha) {
        if (alpha <= 0) {
            return;
        }
        // 1.21.1's blit draws with blending off unless asked, which turns see-through glass and soft glows solid.
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        g.setColor((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F, (float) Math.min(1, alpha));
        g.blit(tex(name), x, y, w * s, h * s, u, v, w, h, texW, texH);
        g.setColor(1F, 1F, 1F, 1F);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }

    private static void dot(GuiGraphics g, int x, int y, int s, int rgb, int alpha) {
        g.fill(x, y, x + s, y + s, alpha << 24 | rgb & 0xFFFFFF);
    }

    /** The original-style plain red arrow, kept as an option. */
    private static void plainArrow(GuiGraphics g, Minecraft mc, double direction, int distance, String where) {
        float scale = NodeConfig.ARROW_SIZE.get().floatValue();
        float cx = g.guiWidth() / 2.0F + NodeConfig.ARROW_X.get();
        float cy = SIZE * scale / 2.0F + 5 + NodeConfig.ARROW_Y.get();
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.toRadians(-direction)));
        g.pose().scale(scale, scale, 1);
        triangle(g, 20, 0xFFFF0000);
        g.pose().popPose();
        int colour = where.equals("below") ? 0xFFFF5555 : where.equals("level") ? 0xFFFFFFFF : 0xFF55FF55;
        Component text = Component.translatable("nodeatlas.pointer." + where, distance);
        int ty = (int) (SIZE * scale + 5 * scale + NodeConfig.ARROW_Y.get());
        g.drawString(mc.font, text, (int) cx - mc.font.width(text) / 2, ty, colour, true);
    }

    /** An upward-pointing triangle centred on the origin, half-height {@code r}, filled one row at a time. */
    private static void triangle(GuiGraphics g, int r, int colour) {
        for (int y = -r; y < r; y++) {
            int half = Math.round((y + r) * 0.55F);
            g.fill(-half, y, half + 1, y + 1, colour);
        }
    }
}

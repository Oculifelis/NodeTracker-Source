package com.nodetracker;

import java.util.Locale;
import java.util.Map;

/**
 * The goggle pointer's arithmetic, kept free of game classes so it can be unit tested: which of the 64 turned frames to
 * draw, the size step, the close pulse, the aspect tint, and the small pixel font's glyph table. The textures live in
 * assets/nodeatlas/textures/gui/pointer/ and can be replaced by resource packs; turned parts are 8x8 grids of 32 px
 * frames, frame i turned i * 5.625 degrees clockwise from straight up.
 */
final class PointerMath {
    static final int CELL = 32;
    static final int FRAMES = 64;
    static final int SHEET = 256;
    /** Blocks within which the pointer pulses softly. */
    static final double CLOSE = 6.0;
    /** Glyph widths of small_font.png, one digit per ASCII character from space (32) to DEL (127); 0 = not in the font. */
    private static final String WIDTHS =
            "200000010000031333333333331000000333333333333543333333353330000000000000000000000000000000000000";

    private PointerMath() {
    }

    /** Frame for a pointer turned {@code clockwise} degrees from straight up (any value, wraps). */
    static int frame(double clockwise) {
        return Math.floorMod((int) Math.round(clockwise / (360.0 / FRAMES)), FRAMES);
    }

    /** Drawn styles stay pixel-clean by using whole steps only: under 1.5 is 32 GUI pixels, 1.5 and up is 64. */
    static int spriteScale(double size) {
        return size >= 1.5 ? 2 : 1;
    }

    /** Where the node lies from the player's block row: "above", "below" or "level". */
    static String where(int playerY, int nodeY) {
        return playerY > nodeY ? "below" : playerY == nodeY ? "level" : "above";
    }

    /** -1 when far; otherwise 0..1, a soft 1.2 Hz breath. */
    static double pulse(double distance, long millis) {
        if (distance > CLOSE) {
            return -1;
        }
        return 0.5 + 0.5 * Math.sin(millis / 1000.0 * 2 * Math.PI * 1.2);
    }

    /** The node star twinkles one beat in three, 2.5 beats a second. */
    static boolean twinkle(long millis) {
        return (int) (millis / 400) % 3 == 0;
    }

    /** The arcane arrow floats one pixel up and down, a 2 s cycle. */
    static int bob(long millis) {
        return Math.sin(millis / 1000.0 * Math.PI) > 0.3 ? 1 : 0;
    }

    /** Dark aspects (Perditio) are lifted so the tinted parts still read; others are used as they are. */
    static int lift(int rgb) {
        int r = rgb >> 16 & 255;
        int g = rgb >> 8 & 255;
        int b = rgb & 255;
        int max = Math.max(r, Math.max(g, b));
        if (max >= 160) {
            return rgb & 0xFFFFFF;
        }
        double k = 160.0 / Math.max(max, 1);
        return (int) Math.min(255, r * k + 40) << 16 | (int) Math.min(255, g * k + 40) << 8 | (int) Math.min(255, b * k + 40);
    }

    /** The node's main aspect: the largest amount, ties broken by id; null for a node with no aspects. */
    static String mainAspect(Map<String, Integer> aspects) {
        String best = null;
        int amount = Integer.MIN_VALUE;
        for (var e : aspects.entrySet()) {
            int v = e.getValue();
            if (v > amount || v == amount && e.getKey().compareTo(best) < 0) {
                best = e.getKey();
                amount = v;
            }
        }
        return best;
    }

    /** Text colour mixed from the aspect, for the arcane arrow and the above/below mark. */
    static int mix(int rgb, double toWhite) {
        int r = rgb >> 16 & 255;
        int g = rgb >> 8 & 255;
        int b = rgb & 255;
        return ch(r + (255 - r) * toWhite) << 16 | ch(g + (255 - g) * toWhite) << 8 | ch(b + (255 - b) * toWhite);
    }

    /** Pixel of the star chart's node star inside its 32 px frame, {x, y}. */
    static int[] starTip(int frame) {
        double a = Math.toRadians(frame * 360.0 / FRAMES);
        return new int[] {(int) Math.floor(16 + Math.sin(a) * 10.6), (int) Math.floor(16 - Math.cos(a) * 10.6)};
    }

    /** Arcane trail motes: {x, y, alpha 0-255} for mote k (0-2) at the given time, inside the 32 px frame. */
    static int[] mote(int frame, int k, long millis) {
        double a = Math.toRadians(frame * 360.0 / FRAMES);
        double u = ((millis % 1000) / 1000.0 + k / 3.0) % 1.0;
        double dist = 6.0 + 7.0 * u;
        return new int[] {(int) Math.floor(16 - Math.sin(a) * dist), (int) Math.floor(16 + Math.cos(a) * dist), (int) (200 * (1 - u) * 0.9)};
    }

    /** True when the small pixel font can draw every character of {@code text} (after upper-casing). */
    static boolean smallFontCovers(String text) {
        String up = text.toUpperCase(Locale.ROOT);
        if (up.isEmpty()) {
            return false;
        }
        for (int i = 0; i < up.length(); i++) {
            if (glyphWidth(up.charAt(i)) == 0) {
                return false;
            }
        }
        return true;
    }

    static int glyphWidth(char c) {
        return c < 32 || c > 127 ? 0 : WIDTHS.charAt(c - 32) - '0';
    }

    /** Width in GUI pixels of {@code text} in the small font, one pixel between glyphs. */
    static int smallWidth(String text) {
        String up = text.toUpperCase(Locale.ROOT);
        int w = 0;
        for (int i = 0; i < up.length(); i++) {
            w += glyphWidth(up.charAt(i)) + 1;
        }
        return Math.max(0, w - 1);
    }

    /** Top-left of a glyph's 6 px cell in small_font.png (96x36, 16 columns from space). */
    static int glyphU(char c) {
        return (c - 32) % 16 * 6;
    }

    static int glyphV(char c) {
        return (c - 32) / 16 * 6;
    }

    static int argb(int rgb, double alpha) {
        return ch(alpha * 255) << 24 | rgb & 0xFFFFFF;
    }

    private static int ch(double v) {
        return (int) Math.max(0, Math.min(255, Math.round(v)));
    }
}

package com.nodetracker;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

public final class PointerMathTest {
    @Test
    void framesWrapAndRound() {
        assertEquals(0, PointerMath.frame(0));
        assertEquals(1, PointerMath.frame(5.625));
        assertEquals(16, PointerMath.frame(90));
        assertEquals(48, PointerMath.frame(-90));
        assertEquals(0, PointerMath.frame(360));
        assertEquals(0, PointerMath.frame(-2.0));
        assertEquals(63, PointerMath.frame(-5.0));
        assertEquals(32, PointerMath.frame(180 + 720));
    }

    @Test
    void drawnStylesUseWholeSteps() {
        assertEquals(1, PointerMath.spriteScale(0.1));
        assertEquals(1, PointerMath.spriteScale(1.0));
        assertEquals(1, PointerMath.spriteScale(1.49));
        assertEquals(2, PointerMath.spriteScale(1.5));
        assertEquals(2, PointerMath.spriteScale(2.0));
    }

    @Test
    void aboveBelowLevel() {
        assertEquals("above", PointerMath.where(60, 70));
        assertEquals("below", PointerMath.where(80, 70));
        assertEquals("level", PointerMath.where(70, 70));
    }

    @Test
    void pulsesOnlyWhenClose() {
        assertEquals(-1, PointerMath.pulse(6.5, 0));
        for (long t = 0; t < 2000; t += 37) {
            double k = PointerMath.pulse(3, t);
            assertTrue(k >= 0 && k <= 1, "pulse in range at " + t);
        }
        assertEquals(0.5, PointerMath.pulse(6, 0), 1e-9);
    }

    @Test
    void darkAspectsAreLifted() {
        assertEquals(0xFF5A01, PointerMath.lift(0xFF5A01));
        assertEquals(0x3CD4FC, PointerMath.lift(0x3CD4FC));
        int perditio = PointerMath.lift(0x404040);
        assertEquals(0xC8C8C8, perditio);
        assertEquals(0xFFFFFF, PointerMath.lift(0xFFFFFF));
    }

    @Test
    void mainAspectIsLargestThenById() {
        Map<String, Integer> a = new LinkedHashMap<>();
        assertNull(PointerMath.mainAspect(a));
        a.put("thaumaturge:ordo", 9);
        a.put("thaumaturge:ignis", 14);
        a.put("thaumaturge:aer", 14);
        assertEquals("thaumaturge:aer", PointerMath.mainAspect(a));
        a.put("thaumaturge:aqua", 20);
        assertEquals("thaumaturge:aqua", PointerMath.mainAspect(a));
    }

    @Test
    void smallFontCoversEnglishAndFallsBackOtherwise() {
        assertTrue(PointerMath.smallFontCovers("24 BLOCKS"));
        assertTrue(PointerMath.smallFontCovers("24 blocks"));
        assertFalse(PointerMath.smallFontCovers("24 BLÖCKE"));
        assertFalse(PointerMath.smallFontCovers("24 блоков"));
        assertFalse(PointerMath.smallFontCovers(""));
        // 2+4 (digits 3 wide + gap) + space 2 + gap + BLOCKS 6 letters 3 wide + gaps
        assertEquals(3 + 1 + 3 + 1 + 2 + 1 + 6 * 4 - 1, PointerMath.smallWidth("24 BLOCKS"));
        assertEquals(5, PointerMath.glyphWidth('M'));
        assertEquals(4, PointerMath.glyphWidth('N'));
        assertEquals(0, PointerMath.glyphWidth('a'));
        assertEquals(0, PointerMath.glyphU(' '));
        assertEquals(6, PointerMath.glyphV('0'));
        assertEquals(1 * 6, PointerMath.glyphU('1'));
    }

    @Test
    void starTipAndMotesStayInTheFrame() {
        assertArrayEquals(new int[] {16, 5}, PointerMath.starTip(0));
        assertArrayEquals(new int[] {26, 16}, PointerMath.starTip(16));
        for (int f = 0; f < PointerMath.FRAMES; f++) {
            int[] tip = PointerMath.starTip(f);
            assertTrue(tip[0] >= 4 && tip[0] <= 27 && tip[1] >= 4 && tip[1] <= 27, "star ring fits at frame " + f);
            for (int k = 0; k < 3; k++) {
                int[] m = PointerMath.mote(f, k, 250 * k);
                assertTrue(m[0] >= 0 && m[0] < 31 && m[1] >= 0 && m[1] < 31 && m[2] >= 0 && m[2] <= 180);
            }
        }
    }

    @Test
    void argbAndMix() {
        assertEquals(0xFF123456, PointerMath.argb(0x123456, 1));
        assertEquals(0x00123456, PointerMath.argb(0x123456, 0));
        assertEquals(0xFFFFFF, PointerMath.mix(0x000000, 1));
        assertEquals(0x808080, PointerMath.mix(0x000000, 0.5));
    }
}

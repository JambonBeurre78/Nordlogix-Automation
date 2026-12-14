package com.jambonbeurre78.automation.client;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.*;

/** HMI text and elements stay inside their area for any screen size (1 to 8+ blocks, 64 px each) and any text length. */
class HmiFitTest {
    /** A font of 6 px per character. */
    private static final ToIntFunction<String> W = s -> 6 * s.length();

    @Test
    void textNeverExceedsItsWidth() {
        String text = "A very long machine name that goes on and on";
        for (int n = 0; n <= text.length(); n++)
            for (int w = 0; w <= 600; w += 7)
                for (float sc : new float[]{0.45f, 0.75f, 1f, 2f}) {
                    String t = HmiDraw.fitText(W, text.substring(0, n), w, sc);
                    assertTrue(W.applyAsInt(t) * sc <= w + 1e-3, "'" + t + "' in " + w + " at " + sc);
                }
        assertEquals("abc", HmiDraw.fitText(W, "abc", 18, 1));
        assertEquals("a..", HmiDraw.fitText(W, "abcdef", 18, 1));
        assertEquals("", HmiDraw.fitText(W, "abcdef", 10, 1));
    }

    @Test
    void elementsMadeForABigWallAreCutToASmallOne() {
        // an element made on 8 blocks (512 px), shown on 1..8 blocks
        for (int blocks = 1; blocks <= 9; blocks++) {
            int sw = blocks * 64, sh = 64 * 2;
            for (int x = 0; x < 512; x += 24)
                for (int y = 0; y < 128; y += 20) {
                    int[] r = HmiDraw.clampRect(x, y, 90, 30, sw, sh);
                    if (r == null) continue;
                    assertTrue(r[0] >= 0 && r[1] >= 0 && r[0] + r[2] <= sw && r[1] + r[3] <= sh, "rect " + java.util.Arrays.toString(r) + " on " + sw);
                }
        }
        assertNull(HmiDraw.clampRect(100, 0, 40, 10, 64, 64));
        assertArrayEquals(new int[]{40, 0, 24, 10}, HmiDraw.clampRect(40, 0, 40, 10, 64, 64));
    }

    @Test
    void wrappedHintsFitTheirColumn() {
        String hint = "Name tags in NX Studio to see them here and then some more words to be sure";
        for (int w = 20; w < 400; w += 9) {
            List<String> lines = ProcessView.wrap(W, hint, w, 3);
            assertTrue(lines.size() <= 3);
            for (String l : lines) assertTrue(W.applyAsInt(l) <= w, "'" + l + "' in " + w);
        }
    }
}

package com.jambonbeurre78.automation.sensor;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HscLogicTest {
    @Test
    void countsOnlyWhileEnabledAndKeepsTheDirection() {
        HscLogic h = new HscLogic();
        int s = h.step(0, 0, 100, 5, false);
        assertEquals(0, h.count, "disabled: no counting");
        assertEquals(HscLogic.S_CARD, s);
        s = h.step(HscLogic.C_ENABLE, 0, 100, 5, false);
        assertEquals(5, h.count);
        assertTrue((s & HscLogic.S_ENABLED) != 0 && (s & HscLogic.S_UP) != 0 && (s & HscLogic.S_DOWN) == 0);
        s = h.step(HscLogic.C_ENABLE, 0, 100, -7, false);
        assertEquals(-2, h.count);
        assertTrue((s & HscLogic.S_DOWN) != 0);
        h.step(HscLogic.C_ENABLE | HscLogic.C_INVERT, 0, 100, 3, false);
        assertEquals(-5, h.count, "invert counts the other way");
        h.step(0, 0, 100, 4, true);
        assertEquals(-1, h.count, "standalone counts without a PLC");
    }

    @Test
    void resetHoldsZeroAndPresetLoadsOnTheRisingEdge() {
        HscLogic h = new HscLogic();
        h.step(HscLogic.C_ENABLE, 0, 0, 40, false);
        h.step(HscLogic.C_ENABLE | HscLogic.C_RESET, 0, 0, 10, false);
        assertEquals(0, h.count);
        h.step(HscLogic.C_ENABLE | HscLogic.C_PRESET, 1000, 0, 0, false);
        assertEquals(1000, h.count);
        h.step(HscLogic.C_ENABLE | HscLogic.C_PRESET, 5, 0, 2, false);
        assertEquals(1002, h.count, "a held preset bit loads once");
        h.step(HscLogic.C_ENABLE, 5, 0, 0, false);
        h.step(HscLogic.C_ENABLE | HscLogic.C_PRESET, 5, 0, 0, false);
        assertEquals(5, h.count);
    }

    @Test
    void compareBits() {
        HscLogic h = new HscLogic();
        int s = h.step(HscLogic.C_ENABLE, 0, 10, 9, false);
        assertEquals(0, s & (HscLogic.S_EQ | HscLogic.S_GE));
        s = h.step(HscLogic.C_ENABLE, 0, 10, 1, false);
        assertEquals(HscLogic.S_EQ | HscLogic.S_GE, s & (HscLogic.S_EQ | HscLogic.S_GE));
        s = h.step(HscLogic.C_ENABLE, 0, 10, 1, false);
        assertEquals(HscLogic.S_GE, s & (HscLogic.S_EQ | HscLogic.S_GE));
    }

    @Test
    void overflowWrapsAndLatches() {
        HscLogic h = new HscLogic();
        h.step(HscLogic.C_ENABLE | HscLogic.C_PRESET, HscLogic.LIMIT - 1, 0, 0, false);
        assertEquals(HscLogic.LIMIT - 1, h.count);
        int s = h.step(HscLogic.C_ENABLE, 0, 0, 3, false);
        assertEquals(-HscLogic.LIMIT + 1, h.count, "wraps to the other end");
        assertTrue((s & HscLogic.S_OVERFLOW) != 0);
        s = h.step(HscLogic.C_ENABLE | HscLogic.C_RESET, 0, 0, 0, false);
        assertEquals(0, s & HscLogic.S_OVERFLOW);
        h.step(HscLogic.C_ENABLE | HscLogic.C_PRESET, 99_999_999L, 0, 0, false);
        assertEquals(HscLogic.LIMIT, h.count, "a preset beyond the range is clamped");
    }

    @Test
    void shaftTrackerGivesCountsRpmAndAngle() {
        ShaftTracker t = new ShaftTracker();
        HscLogic h = new HscLogic();
        int ppr = 100;
        long total = 0;
        for (int i = 0; i < 20; i++) {   // 1 s at 60 rpm = 1 revolution
            long d = t.advance(60, ppr);
            h.step(HscLogic.C_ENABLE, 0, 0, d, false);
            total += d;
        }
        assertEquals(100, total, 1);
        assertEquals(100, h.count, 1);
        assertEquals(60, h.rpm(ppr), 6.5, "rpm averaged over 10 ticks");
        assertEquals(0, t.degrees(ppr) % 360, 4);
        ShaftTracker u = new ShaftTracker();
        for (int i = 0; i < 20; i++) u.advance(-15, 400);   // quarter turn backwards
        assertEquals(270, u.degrees(400), 1.0);
        assertTrue(u.degrees(400) >= 0 && u.degrees(400) < 360);
    }
}

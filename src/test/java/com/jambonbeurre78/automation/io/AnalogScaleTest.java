package com.jambonbeurre78.automation.io;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AnalogScaleTest {
    @Test
    void rawIsTheRedstoneStrength() {
        for (int p = 0; p <= 15; p++) {
            assertEquals(p, AnalogScale.in(AnalogScale.RAW, 0, 100, p));
            assertEquals(p, AnalogScale.out(AnalogScale.RAW, 0, 100, p));
        }
        assertEquals(15f, AnalogScale.in(AnalogScale.RAW, 0, 100, 99), "input clamped to 15");
        assertEquals(15, AnalogScale.out(AnalogScale.RAW, 0, 100, 200f), "output clamped");
        assertEquals(0, AnalogScale.out(AnalogScale.RAW, 0, 100, -3f));
        assertEquals(12, AnalogScale.out(AnalogScale.RAW, 0, 100, 11.6f), "rounded");
        assertEquals(0, AnalogScale.out(AnalogScale.RAW, 0, 100, Float.NaN));
    }

    @Test
    void percent() {
        assertEquals(0f, AnalogScale.in(AnalogScale.PERCENT, 0, 0, 0));
        assertEquals(100f, AnalogScale.in(AnalogScale.PERCENT, 0, 0, 15), 1e-4);
        assertEquals(700f / 15f, AnalogScale.in(AnalogScale.PERCENT, 0, 0, 7), 1e-4);
        assertEquals(8, AnalogScale.out(AnalogScale.PERCENT, 0, 0, 50f));
        assertEquals(15, AnalogScale.out(AnalogScale.PERCENT, 0, 0, 1000f));
        for (int p = 0; p <= 15; p++) assertEquals(p, AnalogScale.out(AnalogScale.PERCENT, 0, 0, AnalogScale.in(AnalogScale.PERCENT, 0, 0, p)), "round trip " + p);
    }

    @Test
    void engineeringRange() {
        assertEquals(-50f, AnalogScale.in(AnalogScale.RANGE, -50, 250, 0), 1e-4);
        assertEquals(250f, AnalogScale.in(AnalogScale.RANGE, -50, 250, 15), 1e-4);
        assertEquals(90f, AnalogScale.in(AnalogScale.RANGE, -50, 250, 7), 1e-3);
        for (int p = 0; p <= 15; p++) assertEquals(p, AnalogScale.out(AnalogScale.RANGE, -50, 250, AnalogScale.in(AnalogScale.RANGE, -50, 250, p)), "round trip " + p);
        // a falling range: 20 mA .. 4 mA style
        assertEquals(15, AnalogScale.out(AnalogScale.RANGE, 100, 0, 0f));
        assertEquals(0, AnalogScale.out(AnalogScale.RANGE, 100, 0, 100f));
        assertEquals(0, AnalogScale.out(AnalogScale.RANGE, 5, 5, 3f), "empty range cannot divide by zero");
    }
}

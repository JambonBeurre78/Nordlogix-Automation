package com.jambonbeurre78.automation.iec;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IecTimeTest {
    @Test
    void formatsLikeTia() {
        assertEquals("T#0s", IecTime.format(0));
        assertEquals("T#5s", IecTime.format(100));
        assertEquals("T#1m30s", IecTime.format(1800));
        assertEquals("T#2s500ms", IecTime.format(50));
        assertEquals("T#1h", IecTime.format(72000));
    }

    @Test
    void parsesWhatPeopleType() {
        assertEquals(100, IecTime.parse("T#5s"));
        assertEquals(100, IecTime.parse("t#5S"));
        assertEquals(1800, IecTime.parse("T#1m30s"));
        assertEquals(10, IecTime.parse("500ms"));
        assertEquals(50, IecTime.parse("2.5"));
        assertEquals(100, IecTime.parse("TIME#5s"));
        assertEquals(-1, IecTime.parse("five"));
        assertEquals(-1, IecTime.parse("T#5x"));
        // round trip
        for (int t : new int[]{1, 20, 37, 1200, 1234, 72000}) assertEquals(t, IecTime.parse(IecTime.format(t)));
    }
}

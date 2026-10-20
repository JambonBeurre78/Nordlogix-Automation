package com.jambonbeurre78.automation.io;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LightMapTest {
    @Test
    void groupsTakeEightOutputs() {
        assertEquals(0, LightMap.output(0, 0));
        assertEquals(7, LightMap.output(0, 7));
        assertEquals(8, LightMap.output(1, 0));
        assertEquals(31, LightMap.output(LightMap.GROUPS - 1, 7));
    }

    @Test
    void banksCoverChannelsOneToSixtyFour() {
        Set<Integer> seen = new HashSet<>();
        for (int b = 0; b < LightMap.BANKS; b++)
            for (int k = 0; k < LightMap.OUTPUTS; k++) assertTrue(seen.add(LightMap.channel(b, k)), "channel twice");
        assertEquals(64, seen.size());
        assertTrue(seen.contains(1) && seen.contains(64) && !seen.contains(0), "channel 0 means none in MDG");
    }

    @Test
    void describesItself() {
        assertArrayEquals(new String[]{"Q8..Q15", "17..24"}, LightMap.describe(1, 2));
    }
}

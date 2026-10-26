package com.jambonbeurre78.automation;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogTest {
    @Test
    void warnsOncePerKey() {
        Log.reset();
        assertTrue(Log.warnOnce("a", "first", new RuntimeException("boom")));
        assertFalse(Log.warnOnce("a", "again", null));
        assertTrue(Log.warnOnce("b", "other key", null));
    }

    @Test
    void configFallsBackToTheOldBehaviourBeforeItLoads() {
        assertFalse(Config.SPEC.isLoaded());
        assertTrue(Config.maxPlc() == 4 && Config.fePerAmp() == 2 && Config.driveFe() == 32 && Config.buffer() == 2_000_000
                && Config.poe() == 4096 && Config.syncWatched() == 2 && Config.syncIdle() == 20 && Config.maxProjectChars() == 400_000
                && !Config.lockNew());
    }
}

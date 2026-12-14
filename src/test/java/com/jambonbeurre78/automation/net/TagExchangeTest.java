package com.jambonbeurre78.automation.net;

import com.jambonbeurre78.automation.net.lan.MessageBudget;
import com.jambonbeurre78.automation.net.lan.TagExchange;
import com.jambonbeurre78.automation.net.lan.TagExchange.Quality;
import com.jambonbeurre78.automation.net.lan.TagExchange.Sample;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class TagExchangeTest {
    /** A fake remote PLC with a few tags. */
    static final class Remote implements TagExchange.Peer {
        boolean up = true, running = true;
        int hops = 1;
        final Map<String, Double> tags = new HashMap<>();      // exported read only
        final Map<String, Double> rw = new HashMap<>();        // exported read / write
        int reads, writes;

        @Override public boolean reachable() { return up; }
        @Override public boolean running() { return running; }
        @Override public int hops() { return hops; }

        @Override
        public Sample read(String key) {
            reads++;
            Double v = tags.containsKey(key) ? tags.get(key) : rw.get(key);
            return v == null ? null : new Sample(v, false);
        }

        @Override
        public int write(String key, double v) {
            writes++;
            if (rw.containsKey(key)) {
                rw.put(key, v);
                return TagExchange.WRITE_OK;
            }
            return tags.containsKey(key) ? TagExchange.WRITE_DENIED : TagExchange.WRITE_MISSING;
        }
    }

    static final TagExchange.Policy HOLD = new TagExchange.Policy(2, 5, 40, 200, 4, true, 100);
    static final TagExchange.Policy ZERO = new TagExchange.Policy(2, 5, 40, 200, 4, false, 100);

    private static void run(TagExchange ex, TagExchange.Resolver r, long from, long to) {
        for (long t = from; t <= to; t++) ex.tick(t, r);
    }

    @Test
    void nothingHappensWithoutLinks() {
        var b = new MessageBudget(10);
        var ex = new TagExchange(b, HOLD);
        run(ex, u -> { throw new AssertionError("resolved with no link"); }, 0, 500);
        assertTrue(ex.isEmpty());
        assertEquals(0, b.total());
    }

    @Test
    void readArrivesAfterTheLatencyAndStaysFresh() {
        var r = new Remote();
        r.tags.put("LEVEL", 42.0);
        var ex = new TagExchange(new MessageBudget(10), HOLD);
        TagExchange.Resolver res = u -> u.equals("PLC_2") ? r : null;
        var l = ex.read("PLC_2", "LEVEL", 0);
        assertFalse(l.good(), "no data before the first answer");
        assertEquals(Quality.PENDING, l.quality());
        assertEquals(0, l.value());
        ex.tick(0, res);
        ex.tick(1, res);
        assertFalse(l.good(), "latency: 1 tunnel hop x 2 ticks");
        ex.tick(2, res);
        assertTrue(l.good());
        assertEquals(42.0, l.value());
        r.tags.put("LEVEL", 50.0);
        for (long t = 4; t <= 12; t++) {
            ex.read("PLC_2", "LEVEL", t);
            ex.tick(t, res);
        }
        assertEquals(50.0, l.value(), "refreshed every 5 ticks");
        assertTrue(l.good());
        assertTrue(r.reads >= 2 && r.reads <= 4, "reads " + r.reads);
    }

    @Test
    void tunnelDownMakesBadQualityAndHoldsOrZeroes() {
        for (boolean hold : new boolean[]{true, false}) {
            var r = new Remote();
            r.tags.put("LEVEL", 7.0);
            var ex = new TagExchange(new MessageBudget(10), hold ? HOLD : ZERO);
            TagExchange.Resolver res = u -> r;
            var l = ex.read("PLC_2", "LEVEL", 0);
            long t = 0;
            for (; t < 20; t++) {
                ex.read("PLC_2", "LEVEL", t);
                ex.tick(t, res);
            }
            assertTrue(l.good());
            assertEquals(7.0, l.value());
            r.up = false;   // the ME grid lost its energy
            for (; t < 40; t++) {
                ex.read("PLC_2", "LEVEL", t);
                ex.tick(t, res);
            }
            assertFalse(l.good(), "tunnel down");
            assertEquals(Quality.NO_ROUTE, l.quality());
            assertEquals(hold ? 7.0 : 0.0, l.value(), "fallback " + (hold ? "hold" : "zero"));
            r.up = true;
            for (; t < 60; t++) {
                ex.read("PLC_2", "LEVEL", t);
                ex.tick(t, res);
            }
            assertTrue(l.good(), "back after the tunnel is up");
            assertEquals(7.0, l.value());
        }
    }

    @Test
    void stoppedRemoteAndUnexportedTagAndUnknownUnit() {
        var r = new Remote();
        r.tags.put("LEVEL", 7.0);
        var ex = new TagExchange(new MessageBudget(10), HOLD);
        TagExchange.Resolver res = u -> u.equals("NOPE") ? null : r;
        var stopped = ex.read("A", "LEVEL", 0);
        var priv = ex.read("A", "SECRET", 0);
        var nobody = ex.read("NOPE", "LEVEL", 0);
        r.running = false;
        run(ex, res, 0, 3);
        assertEquals(Quality.STOPPED, stopped.quality());
        r.running = true;
        for (long t = 4; t < 30; t++) {
            ex.read("A", "LEVEL", t);
            ex.read("A", "SECRET", t);
            ex.read("NOPE", "LEVEL", t);
            ex.tick(t, res);
        }
        assertTrue(stopped.good());
        assertEquals(Quality.NO_TAG, priv.quality(), "a tag that is not exported does not exist for others");
        assertEquals(Quality.NO_ROUTE, nobody.quality());
    }

    @Test
    void silenceTurnsIntoStaleQuality() {
        var r = new Remote();
        r.tags.put("X", 1.0);
        // the budget never allows a second request: the first answer ages
        var b = new MessageBudget(1);
        var ex = new TagExchange(b, HOLD);
        var l = ex.read("U", "X", 0);
        ex.tick(0, u -> r);   // takes the only message of tick 0
        for (long t = 1; t <= 3; t++) ex.tick(t, u -> r);
        assertTrue(l.good());
        // now another consumer eats the budget every tick for a long time
        long t = 4;
        for (; t < 120; t++) {
            b.take(t);
            ex.read("U", "X", t);
            ex.tick(t, u -> r);
        }
        assertFalse(l.good(), "no answer for longer than the timeout");
        assertEquals(Quality.STALE, l.quality());
        assertEquals(1.0, l.value(), "held");
    }

    @Test
    void budgetIsRespectedAndSharedFairly() {
        var r = new Remote();
        for (int i = 0; i < 4; i++) r.tags.put("T" + i, (double) i);
        var b = new MessageBudget(1);
        var ex = new TagExchange(b, new TagExchange.Policy(0, 1, 1000, 200, 4, true, 100));
        for (long t = 0; t < 40; t++) {
            for (int i = 0; i < 4; i++) ex.read("U", "T" + i, t);
            ex.tick(t, u -> r);
            assertTrue(b.usedThisTick(t) <= 1, "budget exceeded at " + t);
        }
        for (var l : ex.links()) assertEquals(Quality.GOOD, l.quality(), l.key + " starved");
        assertTrue(b.refused() > 0, "the budget did hold messages back");
    }

    @Test
    void writesGoThroughOnlyWhereExportedReadWrite() {
        var r = new Remote();
        r.rw.put("SP", 0.0);
        r.tags.put("RO", 1.0);
        var ex = new TagExchange(new MessageBudget(10), HOLD);
        TagExchange.Resolver res = u -> r;
        var sp = ex.write("U", "SP", 12.5, 0);
        var ro = ex.write("U", "RO", 3, 0);
        var no = ex.write("U", "NOPE", 3, 0);
        run(ex, res, 0, 12);
        assertEquals(12.5, r.rw.get("SP"));
        assertEquals(Quality.GOOD, sp.writeQuality());
        assertEquals(1.0, r.tags.get("RO"), "read only tag untouched");
        assertEquals(Quality.DENIED, ro.writeQuality());
        assertEquals(Quality.NO_TAG, no.writeQuality());
        // the same value again is not sent again (only the periodic resend)
        int w = r.writes;
        for (long t = 13; t < 60; t++) {
            ex.write("U", "SP", 12.5, t);
            ex.tick(t, res);
        }
        assertEquals(w, r.writes, "no flood: " + r.writes + " vs " + w);
        // a new value is sent
        for (long t = 60; t < 75; t++) {
            ex.write("U", "SP", 20, t);
            ex.tick(t, res);
        }
        assertEquals(20.0, r.rw.get("SP"));
    }

    @Test
    void writeIsRepeatedWhenTheTunnelComesBackAndNeverQueuesUp() {
        var r = new Remote();
        r.rw.put("SP", 0.0);
        var ex = new TagExchange(new MessageBudget(10), HOLD);
        r.up = false;
        long t = 0;
        for (; t < 50; t++) {
            ex.write("U", "SP", t, t);   // a new value every tick for 50 ticks
            ex.tick(t, u -> r);
        }
        assertEquals(0, r.writes, "nothing gets through a dead tunnel");
        assertEquals(Quality.NO_ROUTE, ex.links().get(0).writeQuality());
        r.up = true;
        for (; t < 60; t++) {
            ex.write("U", "SP", 77, t);
            ex.tick(t, u -> r);
        }
        assertEquals(77.0, r.rw.get("SP"), "only the latest value is delivered");
        assertTrue(r.writes <= 3, "writes " + r.writes);
    }

    @Test
    void linksAreCappedAndIdleOnesDropped() {
        var r = new Remote();
        var ex = new TagExchange(new MessageBudget(100), HOLD);   // max 4 links
        for (int i = 0; i < 10; i++) ex.read("U", "T" + i, 0);
        assertEquals(4, ex.size());
        var over = ex.read("U", "T9", 0);
        assertEquals(Quality.TOO_MANY, over.quality(), "no room: bad quality, no crash");
        assertFalse(over.good());
        // nobody touches them any more
        run(ex, u -> r, 0, 250);
        assertTrue(ex.isEmpty(), "idle links are dropped");
    }

    @Test
    void localPeerHasNoLatency() {
        var r = new Remote();
        r.hops = 0;
        r.tags.put("X", 3.0);
        var ex = new TagExchange(new MessageBudget(10), HOLD);
        var l = ex.read("U", "X", 0);
        ex.tick(0, u -> r);
        ex.tick(1, u -> r);
        assertTrue(l.good());
    }

    @Test
    void linkKeyGivesTheQualityOfThePathAlone() {
        var r = new Remote();
        var ex = new TagExchange(new MessageBudget(10), HOLD);
        var l = ex.read("U", TagExchange.LINK_KEY, 0);
        for (long t = 0; t < 10; t++) {
            ex.read("U", TagExchange.LINK_KEY, t);
            ex.tick(t, u -> r);
        }
        assertTrue(l.good());
        r.running = false;
        for (long t = 10; t < 30; t++) {
            ex.read("U", TagExchange.LINK_KEY, t);
            ex.tick(t, u -> r);
        }
        assertFalse(l.good());
        assertEquals(0, r.reads, "the link key reads nothing");
    }
}

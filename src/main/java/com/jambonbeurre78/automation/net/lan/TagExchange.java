package com.jambonbeurre78.automation.net.lan;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The remote tags one PLC uses: "PLC_2.Level", "IP_10_77_0_3.Setpoint". A program that reads or writes a tag of a PLC it does
 * not share a network with opens a {@link Link}; the exchange then refreshes it every few ticks through the tunnel (with a
 * latency, and within a per-tick budget of messages). Nothing happens while no link exists. A link whose path is down, whose
 * PLC is stopped or whose tag is not exported has bad quality; its value then follows the fallback (hold the last value, or
 * zero). Every step is bounded (one request and one write in flight per link, a maximum of links): no queue grows, no loop
 * waits for an answer. Pure Java: the world is behind {@link Resolver}; unit tested.
 */
public final class TagExchange {
    /** Why a link is not good. */
    public enum Quality {
        PENDING, GOOD, NO_ROUTE, STOPPED, NO_TAG, DENIED, STALE, TOO_MANY;

        public boolean good() { return this == GOOD; }
    }

    /** What a tag read gives back. */
    public record Sample(double value, boolean bool) {}

    public static final int WRITE_OK = 0, WRITE_MISSING = 1, WRITE_DENIED = 2;

    /** The far end of a link (a PLC reached through the network, or on the same network). */
    public interface Peer {
        /** The path is up: tunnel powered, grids not split, chunk loaded. */
        boolean reachable();

        boolean running();

        /** Tunnel hops (0 on the same network): the latency is paid once per hop. */
        int hops();

        /** The tag's value, or null if there is no such tag or it is not exported. */
        @Nullable Sample read(String key);

        /** Writes an exported read/write tag; WRITE_OK, WRITE_MISSING (no such tag, not exported) or WRITE_DENIED (no right). */
        int write(String key, double value);
    }

    public interface Resolver {
        /** The device a unit name ("PLC_2", "FILLING", "IP_10_77_0_3") stands for, or null when none can be found right now. */
        @Nullable Peer resolve(String unit);
    }

    /** Settings (read from the config by the caller). */
    public record Policy(int latency, int refresh, int timeout, int idleDrop, int maxLinks, boolean holdLast, int resend) {
        public static Policy defaults() { return new Policy(2, 5, 40, 200, 64, true, 100); }
    }

    /** The key standing for the link itself (LINK_Q): nothing is read, the peer's presence is the answer. */
    public static final String LINK_KEY = "*";

    public static final class Link {
        public final String unit, key;
        double value;
        Quality quality = Quality.PENDING;
        Quality writeQuality = Quality.PENDING;
        long touched, updatedAt = -1, nextRead;
        boolean readUsed, readInFlight;
        long readAt;
        @Nullable Sample inRead;
        boolean writeUsed, writeDirty, writeInFlight;
        double writeValue, inWrite;
        long writeAt, nextWrite, lastWriteSent = Long.MIN_VALUE / 2;
        boolean writeEver;

        Link(String unit, String key, long now) {
            this.unit = unit;
            this.key = key;
            this.touched = now;
            this.nextRead = now;
        }

        public double value() { return value; }

        public Quality quality() { return quality; }

        /** Read links: the quality of the answers; a link only written: the quality of the last write. */
        public boolean good() { return readUsed ? quality.good() : writeQuality.good(); }

        public Quality writeQuality() { return writeQuality; }

        public long updatedAt() { return updatedAt; }
    }

    private final Map<String, Link> links = new LinkedHashMap<>();
    private final MessageBudget budget;
    private Policy policy;
    private int start;

    public TagExchange(MessageBudget budget, Policy policy) {
        this.budget = budget;
        this.policy = policy;
    }

    public void setPolicy(Policy p) {
        policy = p;
    }

    public boolean isEmpty() { return links.isEmpty(); }

    public int size() { return links.size(); }

    public List<Link> links() { return new ArrayList<>(links.values()); }

    private Link link(String unit, String key, long now) {
        String id = unit + "\u0000" + key;
        Link l = links.get(id);
        if (l == null) {
            if (links.size() >= policy.maxLinks()) return null;
            l = new Link(unit, key, now);
            links.put(id, l);
        }
        l.touched = now;
        return l;
    }

    /** A program reads a remote tag: its last value (the fallback until the first answer). */
    public Link read(String unit, String key, long now) {
        Link l = link(unit, key, now);
        if (l == null) return OVERFLOW;
        l.readUsed = true;
        return l;
    }

    /** A program writes a remote tag: sent when the value changes (and again now and then, and when the link comes back). */
    public Link write(String unit, String key, double v, long now) {
        Link l = link(unit, key, now);
        if (l == null) return OVERFLOW;
        l.writeUsed = true;
        if (!l.writeEver || l.writeValue != v) {
            l.writeValue = v;
            l.writeEver = true;
            l.writeDirty = true;
        }
        return l;
    }

    private static final Link OVERFLOW = new Link("", "", 0);

    static {
        OVERFLOW.quality = Quality.TOO_MANY;
        OVERFLOW.writeQuality = Quality.TOO_MANY;
    }

    private void bad(Link l, Quality q) {
        l.quality = q;
        if (!policy.holdLast()) l.value = 0;
    }

    /** One game tick of the exchange: deliveries first, then new requests while the budget lasts. */
    public void tick(long now, Resolver res) {
        if (links.isEmpty()) return;
        List<Link> order = new ArrayList<>(links.values());
        int n = order.size();
        start = n == 0 ? 0 : start % n;
        // the start moves on every tick: when the budget is short, every link gets its turn
        for (int k = 0; k < n; k++) {
            Link l = order.get(k + start >= n ? k + start - n : k + start);
            if (now - l.touched > policy.idleDrop()) {
                links.remove(l.unit + "\u0000" + l.key);
                continue;
            }
            step(l, now, res);
        }
        start++;
    }

    private void step(Link l, long now, Resolver res) {
        // answers that arrive now
        if (l.readInFlight && now >= l.readAt) {
            l.readInFlight = false;
            Sample s = l.inRead;
            if (s != null) {
                l.value = s.value();
                l.quality = Quality.GOOD;
                l.updatedAt = now;
                if (l.writeEver && !l.writeInFlight) l.writeDirty = true;   // the path is back: say again what the program wants
            }
        }
        if (l.writeInFlight && now >= l.writeAt) {
            l.writeInFlight = false;
            Peer p = res.resolve(l.unit);
            if (p == null || !p.reachable()) {
                l.writeQuality = Quality.NO_ROUTE;
                l.writeDirty = true;
            } else if (!p.running()) {
                l.writeQuality = Quality.STOPPED;
                l.writeDirty = true;
            } else {
                int r = p.write(l.key, l.inWrite);
                l.writeQuality = r == WRITE_OK ? Quality.GOOD : r == WRITE_DENIED ? Quality.DENIED : Quality.NO_TAG;
                l.lastWriteSent = now;   // refused too: not again before the resend period (no flood on a refusing target)
            }
        }
        // a link that stopped getting answers
        if (l.quality.good() && l.updatedAt >= 0 && now - l.updatedAt > policy.timeout()) bad(l, Quality.STALE);
        // new request
        if (l.readUsed && !l.readInFlight && now >= l.nextRead && budget.take(now)) {
            l.nextRead = now + policy.refresh();
            Peer p = res.resolve(l.unit);
            if (p == null || !p.reachable()) bad(l, Quality.NO_ROUTE);
            else if (!p.running()) bad(l, Quality.STOPPED);
            else {
                Sample s = LINK_KEY.equals(l.key) ? new Sample(1, true) : p.read(l.key);
                if (s == null) bad(l, Quality.NO_TAG);
                else {
                    l.readInFlight = true;
                    l.inRead = s;
                    l.readAt = now + (long) policy.latency() * p.hops();
                }
            }
        }
        // new write (not for the link-only key); an attempt at most every `refresh` ticks, so a dead path costs nothing
        if (l.writeUsed && !l.writeInFlight && !LINK_KEY.equals(l.key) && now >= l.nextWrite
                && (l.writeDirty || l.writeEver && now - l.lastWriteSent >= policy.resend()) && budget.take(now)) {
            l.nextWrite = now + policy.refresh();
            Peer p = res.resolve(l.unit);
            l.writeDirty = false;
            if (p == null || !p.reachable()) {
                l.writeQuality = Quality.NO_ROUTE;
                l.writeDirty = true;
            } else {
                l.writeInFlight = true;
                l.inWrite = l.writeValue;
                l.writeAt = now + (long) policy.latency() * p.hops();
            }
        }
    }
}

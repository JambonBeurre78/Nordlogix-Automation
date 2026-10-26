package com.jambonbeurre78.automation.electrotech.core;

import com.jambonbeurre78.automation.electrotech.core.ComponentType.Kind;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The circuit solver. Every terminal of every device is a node; wires and the closed contacts of the devices join nodes
 * (union-find), and a net that holds a 24 V supply's L+ is live, one that holds its M is at 0 V. A coil or a lamp is
 * energised when its two terminals sit on a live and a 0 V net. One call is one tick: the relays pull in or drop out
 * (their contacts follow on the next call, like the real delay), timers count, the PLC scans, and the FE of the power
 * side flows from the mains infeed through the closed poles to the motor outputs. It returns whether it still has
 * something to do next tick, so an idle panel costs nothing.
 */
public final class Solver {
    private Solver() {}

    public static final int PRESS_TICKS = 6, FE_PER_PHASE = 2000, PSU_DRAW = 2;
    public static final int FLOAT = 0, LIVE = 1, ZERO = 2, SHORT = 3;

    /** The nets of the last evaluation: what the tester shows. */
    public static final class Snapshot {
        private final Map<Long, Map<Integer, Comp>> byId = new HashMap<>();
        private final IdentityHashMap<Comp, Integer> base = new IdentityHashMap<>();
        private final List<Object[]> nodes = new ArrayList<>();    // node -> {siteId, comp, term}
        private int[] parent = new int[0];
        private boolean[] live = new boolean[0], zero = new boolean[0];
        private float[] analog = new float[0];
        /** Something still to do next tick. */
        public boolean active;

        private int find(int x) {
            while (parent[x] != x) {
                parent[x] = parent[parent[x]];
                x = parent[x];
            }
            return x;
        }

        private void union(int a, int b) {
            a = find(a);
            b = find(b);
            if (a != b) parent[a] = b;
        }

        private int node(long site, int comp, int term) {
            Map<Integer, Comp> m = byId.get(site);
            Comp c = m == null ? null : m.get(comp);
            if (c == null || term < 0 || term >= c.type.terms.length) return -1;
            return base.get(c) + term;
        }

        /** FLOAT, LIVE (on a 24 V net), ZERO (on a 0 V net) or SHORT (both: a short circuit). */
        public int status(long site, int comp, int term) {
            int n = node(site, comp, term);
            if (n < 0) return FLOAT;
            int r = find(n);
            return live[r] && zero[r] ? SHORT : live[r] ? LIVE : zero[r] ? ZERO : FLOAT;
        }

        public float analog(long site, int comp, int term) {
            int n = node(site, comp, term);
            return n < 0 ? 0 : analog[find(n)];
        }

        /** Every terminal on the same net as the given one: {site, comp, term}. */
        public List<long[]> net(long site, int comp, int term) {
            List<long[]> out = new ArrayList<>();
            int n = node(site, comp, term);
            if (n < 0) return out;
            int r = find(n);
            for (int i = 0; i < nodes.size(); i++)
                if (find(i) == r) {
                    Object[] o = nodes.get(i);
                    out.add(new long[]{(Long) o[0], (Integer) o[1], (Integer) o[2]});
                }
            return out;
        }
    }

    /** Numbers the cards (DI, DQ, AI, AQ) of a site in rail order: top level first, left to right. */
    public static void layout(Site site) {
        List<Comp> sorted = new ArrayList<>(site.comps());
        sorted.sort(Comparator.comparingInt((Comp c) -> -c.level).thenComparingInt(c -> c.cx));
        int di = 0, dq = 0, ai = 0, aq = 0;
        for (Comp c : sorted)
            switch (c.type.kind) {
                case DI -> c.ord = di++;
                case DQ -> c.ord = dq++;
                case AI -> c.ord = ai++;
                case AQ -> c.ord = aq++;
                default -> { }
            }
    }

    public static Snapshot evaluate(Collection<? extends Site> sites) {
        Snapshot s = new Snapshot();
        List<Comp> all = new ArrayList<>();
        List<Site> owner = new ArrayList<>();
        int n = 0;
        for (Site site : sites) {
            layout(site);
            Map<Integer, Comp> m = new HashMap<>();
            s.byId.put(site.id(), m);
            for (Comp c : site.comps()) {
                m.put(c.id, c);
                s.base.put(c, n);
                for (int i = 0; i < c.type.terms.length; i++) s.nodes.add(new Object[]{site.id(), c.id, i});
                n += c.type.terms.length;
                all.add(c);
                owner.add(site);
            }
        }
        s.parent = new int[n];
        for (int i = 0; i < n; i++) s.parent[i] = i;
        s.live = new boolean[n];
        s.zero = new boolean[n];
        s.analog = new float[n];
        float[] flow = new float[n];
        boolean changed = false;

        for (Site site : sites)
            for (Wire w : site.wires()) {
                int a = s.node(w.hostA(), w.compA(), w.termA()), b = s.node(w.hostB(), w.compB(), w.termB());
                if (a >= 0 && b >= 0) s.union(a, b);
            }
        for (Comp c : all) conduct(s, c);
        // control cables: core k of every gland strip on the same cable network is one wire
        Map<Long, Integer> cores = new HashMap<>();
        for (int i = 0; i < all.size(); i++) {
            Comp c = all.get(i);
            if (c.type.kind != Kind.CORES) continue;
            for (long net : owner.get(i).coreNets(c.id))
                for (int k = 0; k < 8; k++) {
                    Integer first = cores.putIfAbsent(net << 3 | k, s.base.get(c) + k);
                    if (first != null) s.union(first, s.base.get(c) + k);
                }
        }

        // ---- supplies: a net with L+ is live, a net with M is 0 V; a supply wired onto itself trips (reset by hand)
        for (int pass = 0; pass < 3; pass++) {
            java.util.Arrays.fill(s.live, false);
            java.util.Arrays.fill(s.zero, false);
            for (int i = 0; i < all.size(); i++) {
                Comp c = all.get(i);
                if (c.type.kind == Kind.PSU && supplyOn(c, owner.get(i))) {
                    s.live[s.find(s.base.get(c))] = true;
                    s.zero[s.find(s.base.get(c) + 1)] = true;
                }
            }
            for (Site site : sites)
                for (int[] r : site.redstoneIn()) {
                    int rn = s.node(site.id(), r[0], r[1]);
                    if (rn >= 0 && r[2] > 0) s.live[s.find(rn)] = true;
                }
            boolean tripped = false;
            for (int i = 0; i < all.size(); i++) {
                Comp c = all.get(i);
                if (c.type.kind != Kind.PSU || !supplyOn(c, owner.get(i))) continue;
                int r = s.find(s.base.get(c));
                if (s.live[r] && s.zero[r]) {
                    c.tripped = true;
                    tripped = changed = true;
                }
            }
            if (!tripped) break;
        }
        for (int i = 0; i < all.size(); i++) {
            Comp c = all.get(i);
            if (c.type.kind != Kind.PSU) continue;
            boolean on = supplyOn(c, owner.get(i));
            if (on) owner.get(i).extract(PSU_DRAW);
            if (c.powered != on) {
                c.powered = on;
                changed = true;
            }
        }

        // ---- analog levels (0..15) carried by a net: potentiometer wipers, analog outputs, redstone strength on a face
        for (Site site : sites)
            for (int[] r : site.redstoneIn()) {
                int rn = s.node(site.id(), r[0], r[1]);
                if (rn >= 0) lift(s, rn, r[2]);
            }
        for (Comp c : all) {
            int b = s.base.get(c);
            if (c.type.kind == Kind.POT && s.live[s.find(b)] && s.zero[s.find(b + 2)]) lift(s, b + 1, c.setting);
            else if (c.type.kind == Kind.AQ && c.ord < PlcPort.MAX_AQ)
                for (int j = 0; j < 4; j++) if (s.zero[s.find(b + 4 + j)]) lift(s, b + j, c.q[j]);
        }

        // ---- coils, lamps, timers
        for (Comp c : all) {
            int b = s.base.get(c);
            switch (c.type.kind) {
                case RELAY -> changed |= setCoil(c, energised(s, b, b + 4));
                case CONTACTOR -> changed |= setCoil(c, energised(s, b + 6, b + 7));
                case LAMP -> changed |= setCoil(c, energised(s, b, b + 1));
                case TIMER -> {
                    boolean e = energised(s, b, b + 4);
                    boolean was = c.out;
                    c.coil = e;
                    int delay = Math.max(0, c.setting) * 20;
                    if (c.mode == 0) {
                        if (e) {
                            if (!c.out && ++c.ticks >= delay) c.out = true;
                            changed |= !c.out;
                        } else c.ticks = 0;
                        if (!e) c.out = false;
                    } else {
                        if (e) {
                            c.out = true;
                            c.ticks = 0;
                        } else if (c.out) {
                            if (++c.ticks >= delay) {
                                c.out = false;
                                c.ticks = 0;
                            }
                            changed |= c.out;
                        }
                    }
                    changed |= was != c.out;
                }
                default -> { }
            }
            if (c.pressed > 0) {
                c.pressed--;
                changed = true;
            }
        }

        // ---- the PLC of each site: the cards' terminals in, the scan, the outputs onto the DQ / AQ cards
        for (Site site : sites) changed |= plc(s, site);

        // ---- redstone out: a face gives power while its terminal is live
        for (Site site : sites)
            for (int[] r : site.redstoneOutTargets()) {
                int rn = s.node(site.id(), r[1], r[2]);
                site.redstoneOut(r[0], rn >= 0 && s.live[s.find(rn)]);
            }

        // ---- power: FE from the mains infeed through the closed poles to the motor outputs
        Map<Integer, Site> source = new HashMap<>();
        for (int i = 0; i < all.size(); i++)
            if (all.get(i).type.kind == Kind.MAINS && owner.get(i).energy() > 0)
                for (int k = 0; k < 3; k++) source.putIfAbsent(s.find(s.base.get(all.get(i)) + k), owner.get(i));
        Map<Integer, Comp> motorAt = new HashMap<>();
        for (int i = 0; i < all.size(); i++) {
            Comp c = all.get(i);
            if (c.type.kind != Kind.MOTOR && c.type.kind != Kind.MOTOR6) continue;
            int b = s.base.get(c);
            // a six-terminal motor: star (U2 V2 W2 joined and not fed) gets a third of the power, delta (each end on the next phase) all of it
            double factor = 1;
            if (c.type.kind == Kind.MOTOR6) {
                int u1 = s.find(b), v1 = s.find(b + 1), w1 = s.find(b + 2), w2 = s.find(b + 3), u2 = s.find(b + 4), v2 = s.find(b + 5);
                boolean star = u2 == v2 && v2 == w2 && !source.containsKey(u2);
                boolean delta = u1 == w2 && v1 == u2 && w1 == v2;
                factor = u1 == v1 || v1 == w1 ? 0 : delta ? 1 : star ? 1.0 / 3 : 0;
            }
            int cap = (int) Math.round(FE_PER_PHASE * factor);
            for (int k = 0; k < 3; k++) {
                int r = s.find(b + k);
                motorAt.put(r, c);
                Site src = source.get(r);
                if (src == null || src.energy() <= 0 || cap <= 0) continue;
                int got = owner.get(i).push(c.id, Math.min(cap, src.energy()));
                if (got > 0) {
                    src.extract(got);
                    flow[r] += got;
                    changed = true;
                }
            }
            float[] m = owner.get(i).senseMotor();
            if (m != null) {
                if (c.motorRpm != m[0] || c.motorTrip != (m[2] != 0)) changed = true;
                c.motorRpm = m[0];
                c.motorTemp = m[1];
                c.motorTrip = m[2] != 0;
            }
        }
        for (Comp c : all) {
            int b = s.base.get(c);
            switch (c.type.kind) {
                case OVERLOAD -> {
                    Comp mo = motorAt.get(s.find(b + 3));
                    changed |= thermal(c, Math.max(flow[s.find(b + 3)], Math.max(flow[s.find(b + 4)], flow[s.find(b + 5)])), mo);
                }
                case MCB -> {
                    c.flow = Math.max(flow[s.find(b + 3)], Math.max(flow[s.find(b + 4)], flow[s.find(b + 5)]));
                    if (c.pos > 0 && !c.tripped && c.flow > c.setting) {
                        c.tripped = true;
                        c.pos = 0;
                        changed = true;
                    }
                }
                case FUSE -> {
                    c.flow = flow[s.find(b)];
                    if (!c.tripped && c.flow > c.setting) {
                        c.tripped = true;
                        changed = true;
                    }
                }
                default -> { }
            }
        }
        s.active = changed;
        return s;
    }

    private static boolean supplyOn(Comp c, Site site) {
        return !c.tripped && site.energy() >= PSU_DRAW;
    }

    private static void lift(Snapshot s, int node, float level) {
        int r = s.find(node);
        s.analog[r] = Math.max(s.analog[r], level);
    }

    private static boolean energised(Snapshot s, int a, int b) {
        int ra = s.find(a), rb = s.find(b);
        return s.live[ra] && s.zero[rb] || s.live[rb] && s.zero[ra];
    }

    private static boolean setCoil(Comp c, boolean on) {
        if (c.coil == on) return false;
        c.coil = on;
        return true;
    }

    /** Trip class of the overload relay, in ticks: heat grows by (ratio^2 - 1) / TRIP_K per tick (7x the setting trips in about 3 s, 2x in 65 s). */
    public static final float TRIP_K = 4000f, COOL = 0.0005f, COOL_TRIPPED = 0.001f;
    /** Winding temperatures of an MDG motor (degC) between which the relay's sensor reads 0 .. 1 of its heat (the motor itself trips at 155). */
    public static final float SENSE_FROM = 40f, SENSE_TO = 140f;

    /**
     * Thermal model of an overload relay: heat grows with the square of the current over the setting, trips at 1, cools slowly.
     * Next to a Mekanism Diesel Generators motor the relay also reads the motor's winding temperature (like a thermistor relay).
     */
    private static boolean thermal(Comp c, float cur, Comp motor) {
        c.flow = cur;
        float before = c.heat;
        boolean was = c.tripped;
        float ratio = c.setting <= 0 ? 0 : cur / c.setting;
        if (c.tripped) c.heat = Math.max(0, c.heat - COOL_TRIPPED);
        else {
            if (ratio > 1f) c.heat += (ratio * ratio - 1f) / TRIP_K;
            else c.heat = Math.max(0, c.heat - COOL);
            if (motor != null && motor.motorTemp > SENSE_FROM) c.heat = Math.max(c.heat, Math.min(1f, (motor.motorTemp - SENSE_FROM) / (SENSE_TO - SENSE_FROM)));
            if (c.heat >= 1f) {
                c.heat = 1f;
                c.tripped = true;
            }
        }
        return was != c.tripped || c.heat != before;
    }

    /** The contacts that are closed right now join their two terminals. */
    private static void conduct(Snapshot s, Comp c) {
        int b = s.base.get(c);
        switch (c.type.kind) {
            case TERMINAL -> s.union(b, b + 1);
            case FUSE -> { if (!c.tripped) s.union(b, b + 1); }
            case PB_NO -> { if (c.pressed > 0) s.union(b, b + 1); }
            case PB_NC -> { if (c.pressed <= 0) s.union(b, b + 1); }
            case ESTOP -> { if (!c.latched) s.union(b, b + 1); }
            case SEL2, KEY -> { if (c.pos > 0) s.union(b, b + 1); }
            case SEL3 -> {
                if (c.pos == 0) s.union(b, b + 1);
                if (c.pos == 2) s.union(b + 2, b + 3);
            }
            case RELAY -> {
                if (c.coil) {
                    s.union(b + 2, b + 3);
                    s.union(b + 6, b + 7);
                } else {
                    s.union(b + 2, b + 1);
                    s.union(b + 6, b + 5);
                }
            }
            case CONTACTOR -> {
                if (c.coil) {
                    for (int k = 0; k < 3; k++) s.union(b + k, b + 3 + k);
                    s.union(b + 8, b + 9);
                } else s.union(b + 10, b + 11);
            }
            case OVERLOAD -> {
                if (!c.tripped) {
                    for (int k = 0; k < 3; k++) s.union(b + k, b + 3 + k);
                    s.union(b + 6, b + 7);
                } else s.union(b + 8, b + 9);
            }
            case MCB -> { if (c.pos > 0 && !c.tripped) for (int k = 0; k < 3; k++) s.union(b + k, b + 3 + k); }
            case TIMER -> { if (c.out) s.union(b + 2, b + 3); else s.union(b + 2, b + 1); }
            case DQ -> {
                if (c.powered) for (int j = 0; j < 8; j++) if ((c.bits >> j & 1) != 0) s.union(b, b + 2 + j);
            }
            default -> { }
        }
    }

    /** Reads the cards of a site, scans its controller, writes the outputs back; true when something changed. */
    private static boolean plc(Snapshot s, Site site) {
        Comp cpu = null;
        for (Comp c : site.comps()) if (c.type.kind == Kind.CPU && cpu == null) cpu = c;
        boolean changed = false;
        PlcPort port = site.plc();
        boolean[] in = new boolean[32], out = new boolean[32];
        float[] iw = new float[8], qw = new float[8];
        for (Comp c : site.comps()) {
            int b = s.base.get(c);
            switch (c.type.kind) {
                case DI -> {
                    boolean p = s.zero[s.find(b)];
                    changed |= c.powered != p;
                    c.powered = p;
                    if (c.ord < PlcPort.MAX_DI)
                        for (int j = 0; j < 8; j++) in[8 * c.ord + j] = p && s.live[s.find(b + 1 + j)];
                }
                case AI -> {
                    c.powered = true;
                    if (c.ord < PlcPort.MAX_AI)
                        for (int j = 0; j < 4; j++) iw[4 * c.ord + j] = s.zero[s.find(b + 4 + j)] ? s.analog[s.find(b + j)] : 0f;
                }
                case DQ -> {
                    boolean p = s.live[s.find(b)] && s.zero[s.find(b + 1)];
                    changed |= c.powered != p;
                    c.powered = p;
                }
                case CPU -> {
                    boolean p = s.live[s.find(b)] && s.zero[s.find(b + 1)];
                    changed |= c.powered != p;
                    c.powered = p;
                }
                default -> { }
            }
        }
        boolean running = false;
        if (cpu != null && port != null) running = port.scan(cpu, cpu.powered, in, iw, out, qw);
        if (cpu != null) {
            changed |= cpu.running != running;
            cpu.running = running;
        }
        for (Comp c : site.comps()) {
            if (c.type.kind == Kind.DQ) {
                int bits = 0;
                if (running && c.powered && c.ord < PlcPort.MAX_DQ) for (int j = 0; j < 8; j++) if (out[8 * c.ord + j]) bits |= 1 << j;
                changed |= bits != c.bits;
                c.bits = bits;
            } else if (c.type.kind == Kind.AQ) {
                for (int j = 0; j < 4; j++) {
                    int v = running && c.ord < PlcPort.MAX_AQ ? Math.max(0, Math.min(15, Math.round(qw[4 * c.ord + j]))) : 0;
                    changed |= v != c.q[j];
                    c.q[j] = v;
                }
            }
        }
        return changed || running;
    }
}

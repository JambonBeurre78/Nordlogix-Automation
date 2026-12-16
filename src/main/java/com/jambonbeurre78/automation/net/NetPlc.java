package com.jambonbeurre78.automation.net;

import com.jambonbeurre78.automation.Config;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.net.lan.Ip4;
import com.jambonbeurre78.automation.net.lan.MessageBudget;
import com.jambonbeurre78.automation.net.lan.TagExchange;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nullable;
import java.util.List;
import java.util.WeakHashMap;

/**
 * The network side of one PLC cabinet: finds the PLC a program names (on its own network, or across the tunnels of the patch
 * cabinets), reads and writes the tags that PLC exports, and keeps the {@link TagExchange} of the remote ones going. Created
 * only while the feature is on; does nothing while the program uses no remote tag.
 */
public final class NetPlc {
    private final SectionBlockEntity self;
    private final TagExchange exchange;
    private NetTopology.View view;
    private long viewAt = Long.MIN_VALUE / 2;
    private List<SectionBlockEntity> local = List.of();
    private long now;

    /** One message budget per server tick, shared by every PLC of a level. */
    private static final WeakHashMap<ServerLevel, MessageBudget> BUDGETS = new WeakHashMap<>();

    public NetPlc(SectionBlockEntity self, MessageBudget budget) {
        this.self = self;
        this.exchange = new TagExchange(budget, Config.netPolicy());
    }

    public static MessageBudget budget(ServerLevel level) {
        MessageBudget b = BUDGETS.computeIfAbsent(level, l -> new MessageBudget(Config.netBudget()));
        b.setLimit(Config.netBudget());
        return b;
    }

    public TagExchange exchange() { return exchange; }

    /** Names (upper case) of the PLCs across the tunnels, for the compiler (so that a tag named Run or Speed stays a tag). */
    public java.util.Set<String> remoteNames() {
        var v = view();
        java.util.Set<String> out = new java.util.HashSet<>();
        if (v != null) for (SectionBlockEntity h : v.remoteHeads()) if (!h.customName().isEmpty()) out.add(h.customName().toUpperCase(java.util.Locale.ROOT));
        return out;
    }

    public boolean idle() { return exchange.isEmpty(); }

    /** Called every tick by the cabinet, with the PLCs of its own network. */
    public void tick(long gameTime, List<SectionBlockEntity> localHeads) {
        now = gameTime;
        local = localHeads;
        if (exchange.isEmpty()) return;
        exchange.setPolicy(Config.netPolicy());
        exchange.tick(gameTime, this::resolve);
    }

    public void setLocal(long gameTime, List<SectionBlockEntity> localHeads) {
        now = gameTime;
        local = localHeads;
    }

    // ---- what the program calls (from the cabinet's External)

    /** The value of PLC.key as the program sees it; null when the unit is not a PLC this layer knows (nothing changes for it). */
    @Nullable
    public Double get(String unit, String key) {
        boolean linkQ = key.equals("LINK_Q"), tagQ = !linkQ && key.endsWith("_Q") && key.length() > 2;
        String base = linkQ ? TagExchange.LINK_KEY : tagQ ? key.substring(0, key.length() - 2) : key;
        SectionBlockEntity t = localTarget(unit);
        // a machine signal of a coupler that is gone (SEP.RUNNING): not a PLC, not ours: stays what it was (0)
        if (t == null && Ip4.parseUnit(unit) == null && plcNumber(unit) < 0 && Plc.machineKey(key) && !linkQ && !tagQ && !isRemoteName(unit)) return null;
        if (t != null && !linkQ && !tagQ) {
            // a PLC on the same network: read at once, like before the network existed (only exported tags)
            TagExchange.Sample s = new Peer(t, 0, true).read(base);
            return s == null ? 0.0 : s.value();
        }
        TagExchange.Link l = exchange.read(unit, base, now);
        return linkQ || tagQ ? (l.good() ? 1.0 : 0.0) : l.value();
    }

    public void set(String unit, String key, double v) {
        if (key.endsWith("_Q")) return;
        SectionBlockEntity t = localTarget(unit);
        if (t != null) {
            if (t != self) new Peer(t, 0, true).write(key, v);
            return;
        }
        exchange.write(unit, key, v, now);
    }

    // ---- finding the PLC

    @Nullable
    private SectionBlockEntity localTarget(String unit) {
        Ip4 ip = Ip4.parseUnit(unit);
        if (ip != null) {
            SectionBlockEntity h = byIp(ip, local);
            return h;
        }
        int named = -1;
        for (int k = 0; k < local.size(); k++) if (SectionBlockEntity.nameOf(local, k).equalsIgnoreCase(unit)) named = k;
        if (named >= 0) return local.get(named);
        int n = plcNumber(unit);
        return n >= 1 && n <= local.size() ? local.get(n - 1) : null;
    }

    /** A name some PLC across the tunnels answers to (its own name). */
    private boolean isRemoteName(String unit) {
        var v = view();
        if (v == null) return false;
        for (SectionBlockEntity h : v.remoteHeads()) if (!h.customName().isEmpty() && h.customName().equalsIgnoreCase(unit)) return true;
        return false;
    }

    private static int plcNumber(String unit) {
        if (unit.length() < 5 || !unit.regionMatches(true, 0, "PLC_", 0, 4)) return -1;
        try {
            return Integer.parseInt(unit.substring(4));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Nullable
    private SectionBlockEntity byIp(Ip4 ip, List<SectionBlockEntity> among) {
        if (!(self.getLevel() instanceof ServerLevel sl)) return null;
        var e = NetService.dir(sl.getServer()).byIp(ip);
        if (e == null) return null;
        for (SectionBlockEntity h : among) if (e.id.equals(h.netIdentity().id)) return h;
        return null;
    }

    private NetTopology.View view() {
        var g = self.grid();
        if (g == null) return null;
        if (view == null || view.start != g || now - viewAt >= 10 || now < viewAt) {
            view = NetTopology.explore(g, now);
            viewAt = now;
        }
        return view;
    }

    /** The PLC a unit name stands for across the tunnels, or null. */
    @Nullable
    private TagExchange.Peer resolve(String unit) {
        SectionBlockEntity t = localTarget(unit);
        if (t != null) return new Peer(t, 0, !t.isRemoved());
        var v = view();
        if (v == null) return null;
        Ip4 ip = Ip4.parseUnit(unit);
        SectionBlockEntity found = null;
        NetTopology.Seg seg = null;
        List<SectionBlockEntity> remote = v.remoteHeads();
        if (ip != null) {
            found = byIp(ip, remote);
        } else {
            for (SectionBlockEntity h : remote) {
                if (!h.customName().isEmpty() && h.customName().equalsIgnoreCase(unit)) {
                    found = h;
                    break;
                }
            }
            int n = plcNumber(unit);
            // PLC_k beyond the PLCs of the own network: the k-th one across the tunnels (nearest first)
            if (found == null && n > local.size() && n - local.size() <= remote.size()) found = remote.get(n - local.size() - 1);
        }
        if (found == null) return null;
        seg = v.segOf(found);
        if (seg == null) return null;
        return new Peer(found, seg.hops, seg.up && !found.isRemoved());
    }

    /** A PLC on the other end of a link. */
    private final class Peer implements TagExchange.Peer {
        final SectionBlockEntity t;
        final int hops;
        final boolean up;

        Peer(SectionBlockEntity t, int hops, boolean up) {
            this.t = t;
            this.hops = hops;
            this.up = up;
        }

        @Override public boolean reachable() { return up && t.getLevel() != null && !t.isRemoved(); }

        @Override public boolean running() { return t.plc.running && t.fault() == Hardware.Fault.NONE; }

        @Override public int hops() { return hops; }

        /** The tag of the target: by name or by address; "NAME_R" is "NAME" read as a number. */
        @Nullable
        private Integer find(String key) {
            Plc o = t.plc;
            Integer op = o.findTag(key);
            if (op == null && key.endsWith("_R") && key.length() > 2) op = o.findTag(key.substring(0, key.length() - 2));
            if (op == null) {
                int ad = Plc.parseAddress(key);
                if (ad >= 0) op = ad;
            }
            return op;
        }

        @Override
        public TagExchange.Sample read(String key) {
            if (TagExchange.LINK_KEY.equals(key)) return new TagExchange.Sample(1, true);
            Integer op = find(key);
            if (op == null || t.plc.shareMode(op) < Plc.SHARE_READ) return null;
            boolean num = Operand.numeric(op);
            return new TagExchange.Sample(num ? t.plc.value(op) : t.plc.bit(op) ? 1 : 0, !num);
        }

        @Override
        public int write(String key, double v) {
            Integer op = find(key);
            if (op == null) return TagExchange.WRITE_MISSING;
            int mode = t.plc.shareMode(op);
            if (mode == Plc.SHARE_NONE) return TagExchange.WRITE_MISSING;
            int area = Operand.area(op), i = Operand.index(op);
            if (mode < Plc.SHARE_RW || area != Operand.M && area != Operand.MW) return TagExchange.WRITE_DENIED;
            var server = self.getLevel() == null ? null : self.getLevel().getServer();
            if (!com.jambonbeurre78.automation.security.PlcAccess.mayRemoteWrite(t, self, server)) return TagExchange.WRITE_DENIED;
            if (area == Operand.M) t.plc.mem[i] = v != 0;
            else t.plc.mw[i] = (float) v;
            return TagExchange.WRITE_OK;
        }
    }
}

package com.jambonbeurre78.automation.net;

import appeng.api.networking.IGrid;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.net.bus.PatchCabinetBlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a sub-network can reach: the other sub-networks tied to it through patch cabinet pairs of one ME network. A sub-network
 * (the AE2 grid of the lower halves of a patch cabinet: cabinets, laptop, couplers) is a segment; the ME grid above is the
 * tunnel. A tunnel is up while the ME grid is powered and booted (and both patch cabinets are in it); a grid that is split,
 * unpowered or half unloaded gives a tunnel that is down (or no tunnel at all). The grids stay separate for AE2: only data
 * crosses. Walked breadth first, bounded; built when asked and cached by the caller for a few ticks.
 */
public final class NetTopology {
    private NetTopology() {}

    public static final int MAX_HOPS = 4, MAX_GRIDS = 16;

    /** One sub-network seen from the start. */
    public static final class Seg {
        public final IGrid grid;
        public final int hops;
        public boolean up;
        public final int index;
        public final List<SectionBlockEntity> heads = new ArrayList<>();
        public final List<PatchCabinetBlockEntity> patches = new ArrayList<>();

        Seg(IGrid grid, int hops, boolean up, int index) {
            this.grid = grid;
            this.hops = hops;
            this.up = up;
            this.index = index;
        }
    }

    public static final class View {
        public final IGrid start;
        public final List<Seg> segs = new ArrayList<>();
        public final long builtAt;

        View(IGrid start, long now) {
            this.start = start;
            this.builtAt = now;
        }

        public Seg origin() { return segs.get(0); }

        public Seg segOf(SectionBlockEntity h) {
            for (Seg s : segs) if (s.heads.contains(h)) return s;
            return null;
        }

        /** The PLC cabinets of the other sub-networks (reachable or not), nearest first, in a fixed order. */
        public List<SectionBlockEntity> remoteHeads() {
            List<SectionBlockEntity> out = new ArrayList<>();
            for (int i = 1; i < segs.size(); i++) out.addAll(segs.get(i).heads);
            return out;
        }

        public List<SectionBlockEntity> allHeads() {
            List<SectionBlockEntity> out = new ArrayList<>();
            for (Seg s : segs) out.addAll(s.heads);
            return out;
        }
    }

    /** Names (upper case) of the named PLCs of the other sub-networks reachable from this grid, tunnel up or not. */
    public static java.util.Set<String> remoteNames(IGrid start, long now) {
        java.util.Set<String> out = new java.util.HashSet<>();
        if (start == null) return out;
        for (SectionBlockEntity h : explore(start, now).remoteHeads())
            if (!h.customName().isEmpty()) out.add(h.customName().toUpperCase(java.util.Locale.ROOT));
        return out;
    }

    /** Whether the ME grid above a patch cabinet carries data: both halves have power and have booted. */
    public static boolean tunnelUp(PatchCabinetBlockEntity lower, IGrid me) {
        PatchCabinetBlockEntity upper = lower.partner();
        if (upper == null || upper.isRemoved() || lower.isRemoved()) return false;
        return upper.nodeActive() && me.getEnergyService().isNetworkPowered() && !me.getPathingService().isNetworkBooting();
    }

    public static View explore(IGrid start, long now) {
        View v = new View(start, now);
        Map<IGrid, Seg> seen = new LinkedHashMap<>();
        Seg first = new Seg(start, 0, true, 0);
        seen.put(start, first);
        v.segs.add(first);
        List<Seg> queue = new ArrayList<>();
        queue.add(first);
        for (int qi = 0; qi < queue.size(); qi++) {
            Seg s = queue.get(qi);
            fill(s);
            if (s.hops >= MAX_HOPS) continue;
            // every patch cabinet of this sub-network leads to an ME grid; every patch cabinet of that grid leads to another sub-network
            for (PatchCabinetBlockEntity lower : new ArrayList<>(s.patches)) {
                IGrid me = lower.uplink();
                if (me == null) continue;
                boolean up = tunnelUp(lower, me);
                PatchCabinetBlockEntity mine = lower.partner();
                for (PatchCabinetBlockEntity q : new ArrayList<>(me.getMachines(PatchCabinetBlockEntity.class))) {
                    if (!q.upper() || q.isRemoved() || q == mine) continue;
                    PatchCabinetBlockEntity low2 = q.partner();
                    IGrid g2 = low2 == null || low2.isRemoved() ? null : low2.grid();
                    if (g2 == null) continue;
                    Seg old = seen.get(g2);
                    if (old != null) {
                        if (up && s.up && !old.up) old.up = true;
                        continue;
                    }
                    if (seen.size() >= MAX_GRIDS) break;
                    Seg n = new Seg(g2, s.hops + 1, up && s.up, seen.size());
                    seen.put(g2, n);
                    v.segs.add(n);
                    queue.add(n);
                }
            }
        }
        return v;
    }

    private static void fill(Seg s) {
        for (SectionBlockEntity h : s.grid.getMachines(SectionBlockEntity.class)) if (h.isHead() && !h.isRemoved()) s.heads.add(h);
        s.heads.sort(Comparator.comparing(SectionBlockEntity::getBlockPos));
        for (PatchCabinetBlockEntity p : s.grid.getMachines(PatchCabinetBlockEntity.class)) if (!p.upper() && !p.isRemoved()) s.patches.add(p);
        s.patches.sort(Comparator.comparing(PatchCabinetBlockEntity::getBlockPos));
    }
}

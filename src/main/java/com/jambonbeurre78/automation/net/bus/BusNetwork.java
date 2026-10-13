package com.jambonbeurre78.automation.net.bus;

import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.jambonbeurre78.automation.io.IoBlock;
import com.jambonbeurre78.automation.io.MotorTerminalBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * One network of field cables and what is plugged into it: cabinet sections, I/O modules, motor terminals, modems
 * (data), and the energy sources around the cables (power). A field cable carries the three at once, like an AE2 cable.
 * Networks are cached per level and rebuilt when a cable or a device next to one changes. Never loads a chunk.
 */
public final class BusNetwork {
    private static final int MAX_CABLES = 4096;
    private static final Map<Level, Map<BlockPos, BusNetwork>> CACHE = Collections.synchronizedMap(new WeakHashMap<>());

    public final Set<BlockPos> cables = new HashSet<>();
    /** Lower blocks of the cabinet sections plugged in. */
    public final Set<BlockPos> sections = new HashSet<>();
    public final Set<BlockPos> devices = new HashSet<>();
    public final Set<BlockPos> modems = new HashSet<>();
    /** Energy sources: (block, face of it touching the cable). */
    public final List<Map.Entry<BlockPos, Direction>> sources = new ArrayList<>();

    /** Forgets every network of the level (a cable or a device changed). */
    public static void invalidate(Level level) {
        Map<BlockPos, BusNetwork> m = CACHE.get(level);
        if (m != null) m.clear();
    }

    public static boolean isDevice(Block b) {
        return b instanceof IoBlock || b instanceof com.jambonbeurre78.automation.io.AnalogBlock || b instanceof MotorTerminalBlock || b instanceof ModemBlock
                || b instanceof com.jambonbeurre78.automation.station.LaptopBlock || b instanceof BusDevice;
    }

    /** The network a cable belongs to (built on first use). */
    public static BusNetwork of(Level level, BlockPos cable) {
        Map<BlockPos, BusNetwork> m = CACHE.computeIfAbsent(level, l -> new HashMap<>());
        BusNetwork n = m.get(cable);
        if (n != null) return n;
        n = build(level, cable);
        for (BlockPos p : n.cables) m.put(p, n);
        return n;
    }

    private static BusNetwork build(Level level, BlockPos start) {
        BusNetwork n = new BusNetwork();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        todo.add(start.immutable());
        n.cables.add(start.immutable());
        while (!todo.isEmpty() && n.cables.size() < MAX_CABLES) {
            BlockPos p = todo.poll();
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                if (!level.hasChunkAt(q)) continue;
                var qs = level.getBlockState(q);
                Block b = qs.getBlock();
                if (b instanceof FieldCableBlock) {
                    // another colour is another line
                    if (FieldCableBlock.linked(level.getBlockState(p), qs) && n.cables.add(q.immutable())) todo.add(q.immutable());
                } else if (b instanceof CabinetSectionBlock) {
                    n.sections.add(CabinetSectionBlock.lower(q, level.getBlockState(q)).immutable());
                } else if (b instanceof ModemBlock) {
                    n.modems.add(q.immutable());
                    n.devices.add(q.immutable());
                } else if (isDevice(b)) {
                    n.devices.add(q.immutable());
                } else {
                    IEnergyStorage e = level.getCapability(Capabilities.EnergyStorage.BLOCK, q, d.getOpposite());
                    if (e != null && e.canExtract()) n.sources.add(Map.entry(q.immutable(), d.getOpposite()));
                }
            }
        }
        return n;
    }

    /**
     * Everything a cabinet reaches: the networks of the cables touching its sections, plus the networks bridged by
     * wireless modems on the same frequency (data only: the bridged networks bring no power).
     */
    public static Reach reach(Level level, List<BlockPos> sectionLowers) {
        Reach r = new Reach();
        Set<BusNetwork> seen = new HashSet<>();
        ArrayDeque<BusNetwork> todo = new ArrayDeque<>();
        for (BlockPos s : sectionLowers)
            for (BlockPos half : new BlockPos[]{s, s.above()})
                for (Direction d : Direction.values()) {
                    BlockPos q = half.relative(d);
                    if (!level.hasChunkAt(q)) continue;
                    Block b = level.getBlockState(q).getBlock();
                    if (b instanceof FieldCableBlock) {
                        BusNetwork n = of(level, q);
                        if (seen.add(n)) {
                            todo.add(n);
                            r.sources.addAll(n.sources);
                        }
                    } else if (b instanceof CabinetSectionBlock) {
                        r.sections.add(CabinetSectionBlock.lower(q, level.getBlockState(q)).immutable());
                    } else if (isDevice(b)) {
                        r.devices.add(q.immutable());
                    }
                }
        // wireless and over the ME network: data only
        boolean patchStart = hasPatch(level, seen, r.devices);
        bridge(level, r.devices, patchStart, seen, todo);
        while (!todo.isEmpty()) {
            BusNetwork n = todo.poll();
            r.devices.addAll(n.devices);
            r.sections.addAll(n.sections);
            bridge(level, n.devices, hasPatch(level, java.util.List.of(n), java.util.List.of()), seen, todo);
            for (BlockPos m : n.modems)
                for (BlockPos other : ModemBlock.partners(level, m)) {
                    for (BusNetwork on : ModemBlock.networksOf(level, other))
                        if (seen.add(on)) todo.add(on);
                }
        }
        return r;
    }

    /**
     * The cabinets (their head sections) a device at pos talks to: through the cables touching it, the modems bridged
     * from there (data), or a cabinet section it touches. Sorted by position, never loads a chunk.
     */
    public static List<BlockPos> stations(Level level, BlockPos pos) {
        Set<BlockPos> lowers = new HashSet<>();
        Set<BusNetwork> seen = new HashSet<>();
        ArrayDeque<BusNetwork> todo = new ArrayDeque<>();
        java.util.List<BlockPos> loose = new ArrayList<>();
        for (Direction d : Direction.values()) {
            BlockPos q = pos.relative(d);
            if (!level.hasChunkAt(q)) continue;
            var st = level.getBlockState(q);
            if (st.getBlock() instanceof FieldCableBlock) {
                BusNetwork n = of(level, q);
                if (seen.add(n)) todo.add(n);
            } else if (st.getBlock() instanceof CabinetSectionBlock) {
                lowers.add(CabinetSectionBlock.lower(q, st));
            } else if (isDevice(st.getBlock())) {
                loose.add(q.immutable());
            }
        }
        bridge(level, loose, hasPatch(level, seen, loose), seen, todo);
        while (!todo.isEmpty()) {
            BusNetwork n = todo.poll();
            lowers.addAll(n.sections);
            bridge(level, n.devices, hasPatch(level, java.util.List.of(n), java.util.List.of()), seen, todo);
            for (BlockPos m : n.modems)
                for (BlockPos other : ModemBlock.partners(level, m))
                    for (BusNetwork on : ModemBlock.networksOf(level, other))
                        if (seen.add(on)) todo.add(on);
        }
        java.util.TreeSet<BlockPos> heads = new java.util.TreeSet<>();
        for (BlockPos l : lowers) {
            if (!level.hasChunkAt(l)) continue;
            var h = com.jambonbeurre78.automation.cabinet.SectionBlockEntity.headOf(level, l);
            if (h != null) heads.add(h.getBlockPos());
        }
        return new ArrayList<>(heads);
    }


    /** Whether a patch cabinet is part of these networks (or touches the given extra devices). */
    public static boolean hasPatch(Level level, java.util.Collection<BusNetwork> nets, java.util.Collection<BlockPos> extra) {
        for (BusNetwork n : nets) for (BlockPos d : n.devices) if (level.getBlockState(d).getBlock() instanceof PatchCabinetBlock) return true;
        for (BlockPos d : extra) if (level.getBlockState(d).getBlock() instanceof PatchCabinetBlock) return true;
        return false;
    }

    /** The networks and the loose devices touching a block (what a device sees around it). */
    private static BusNetwork networkAround(Level level, BlockPos pos, java.util.List<BlockPos> looseDevices, java.util.List<BusNetwork> nets) {
        for (Direction d : Direction.values()) {
            BlockPos q = pos.relative(d);
            if (!level.hasChunkAt(q)) continue;
            Block b = level.getBlockState(q).getBlock();
            if (b instanceof FieldCableBlock) {
                BusNetwork n = of(level, q);
                if (!nets.contains(n)) nets.add(n);
            } else if (isDevice(b)) looseDevices.add(q.immutable());
        }
        return null;
    }

    /**
     * Network adapters among `adapters` carry the bus over the other network: the networks around the partner adapters that
     * may carry it too (see {@link Uplinks}) are added to `todo`.
     */
    private static void bridge(Level level, java.util.Collection<BlockPos> adapters, boolean patchHere, Set<BusNetwork> seen, ArrayDeque<BusNetwork> todo) {
        var acc = Uplinks.ACCESS;
        if (acc == null) return;
        for (BlockPos a : adapters) {
            if (!(level.getBlockState(a).getBlock() instanceof BusUplink) || !acc.allowed(level, a, patchHere)) continue;
            for (BlockPos p : acc.partners(level, a)) {
                java.util.List<BlockPos> loose = new ArrayList<>();
                java.util.List<BusNetwork> nets = new ArrayList<>();
                networkAround(level, p, loose, nets);
                if (!acc.allowed(level, p, hasPatch(level, nets, loose))) continue;
                for (BusNetwork on : nets) if (seen.add(on)) todo.add(on);
            }
        }
    }

    /** What a cabinet reaches through its cables. */
    public static final class Reach {
        public final Set<BlockPos> devices = new HashSet<>();
        /** Lower blocks of every cabinet section reached (this cabinet's included). */
        public final Set<BlockPos> sections = new HashSet<>();
        public final List<Map.Entry<BlockPos, Direction>> sources = new ArrayList<>();
    }
}

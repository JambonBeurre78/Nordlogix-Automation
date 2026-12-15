package com.jambonbeurre78.automation.mfg;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The plan of one machining multiblock: what every cell of its box must hold, counted and ready to draw. It is derived from
 * {@link MbLayout} (data/mcautomation/mfg/layouts.json, written by tools/gen_manufacturing.py from tools/mb_machines.py), the single
 * source of truth: nothing about a machine is written down twice. Used by the plan item, its screen and the in-world overlay.
 * Cells are (x, y, z) as in MbLayout: x left to right seen from the front, y the depth (0 = front), z up.
 */
public final class MfgPlan {
    /** What a cell holds. */
    public enum Kind {
        CASING("casing", 0xFF8A93A0), CONTROLLER("controller", 0xFF2E3640),
        PORT_FE("fe", 0xFFF4C424), PORT_ITEM("item", 0xFF3C78DC), PORT_FLUID("fluid", 0xFF32BEC8), PORT_NET("net", 0xFFECECEC);

        public final String id;
        /** ARGB colour of the kind in the plan (port colours as in the concept sheet: FE yellow, item blue, fluid cyan, network white). */
        public final int colour;

        Kind(String id, int colour) {
            this.id = id;
            this.colour = colour;
        }

        public boolean isPort() { return this.ordinal() >= PORT_FE.ordinal(); }

        public static Kind ofPort(String type) {
            return switch (type) {
                case "fe" -> PORT_FE;
                case "item" -> PORT_ITEM;
                case "fluid" -> PORT_FLUID;
                case "net" -> PORT_NET;
                default -> throw new IllegalArgumentException("port type " + type);
            };
        }
    }

    /** State of one cell in the world. */
    public enum Status { OK, MISSING, WRONG }

    public final MbLayout layout;
    private final Kind[] kinds;
    private final MbLayout.Port[] portOf;
    private final Map<Kind, Integer> counts = new EnumMap<>(Kind.class);

    private MfgPlan(MbLayout l) {
        layout = l;
        kinds = new Kind[l.cells()];
        portOf = new MbLayout.Port[l.cells()];
        for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
            int i = l.cellIndex(x, y, z);
            MbLayout.Port p = l.portAt(x, y, z);
            Kind k = x == l.cx && y == l.cy && z == l.cz ? Kind.CONTROLLER : p != null ? Kind.ofPort(p.type()) : Kind.CASING;
            kinds[i] = k;
            portOf[i] = p;
            counts.merge(k, 1, Integer::sum);
        }
    }

    private static final Map<String, MfgPlan> CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    @Nullable
    public static MfgPlan of(String machineId) {
        MbLayout l = MbLayout.BY_ID.get(machineId);
        return l == null ? null : CACHE.computeIfAbsent(machineId, id -> new MfgPlan(l));
    }

    public static List<MfgPlan> all() {
        List<MfgPlan> out = new ArrayList<>();
        for (String id : MbLayout.ORDER) out.add(of(id));
        return out;
    }

    public Kind kind(int x, int y, int z) { return kinds[layout.cellIndex(x, y, z)]; }

    @Nullable
    public MbLayout.Port port(int x, int y, int z) { return portOf[layout.cellIndex(x, y, z)]; }

    /** Number of blocks of a kind the machine needs (the controller counts as one). */
    public int count(Kind k) { return counts.getOrDefault(k, 0); }

    public int total() { return layout.cells(); }

    /** The block a kind stands for. */
    public static Block block(MbLayout l, Kind k) {
        return switch (k) {
            case CASING -> Mfg.CASING.get();
            case CONTROLLER -> Mfg.CONTROLLERS.get(l.id).get();
            default -> Mfg.PORTS.get(k.id).get();
        };
    }

    /** Compares the world with the plan around a controller at {@code ctrl} facing {@code f}; one status per cell, indexed like MbLayout.cellIndex.
     * A formed part is the same block as the loose one, so a formed machine reads all OK. Cells in unloaded chunks read MISSING. */
    public Status[] scan(Level level, BlockPos ctrl, Direction f) {
        Status[] out = new Status[layout.cells()];
        for (int z = 0; z < layout.h; z++) for (int y = 0; y < layout.d; y++) for (int x = 0; x < layout.w; x++) {
            int i = layout.cellIndex(x, y, z);
            BlockPos p = layout.pos(ctrl, f, x, y, z);
            if (!level.isLoaded(p)) { out[i] = Status.MISSING; continue; }
            var s = level.getBlockState(p);
            out[i] = s.getBlock() == block(layout, kinds[i]) ? Status.OK : s.isAir() || s.canBeReplaced() ? Status.MISSING : Status.WRONG;
        }
        return out;
    }
}

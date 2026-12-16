package com.jambonbeurre78.automation.mfg;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The plan of one machining multiblock: what every cell of its box must hold, counted and ready to draw. It is derived from
 * {@link MbLayout} (data/mcautomation/mfg/layouts.json, written by tools/gen_manufacturing.py from tools/mb_machines.py), the single
 * source of truth: nothing about a machine is written down twice. Used by the plan item, its screen and the in-world overlay.
 * Cells are (x, y, z) as in MbLayout: x left to right seen from the front, y the depth (0 = front), z up.
 * <p>
 * The default plan puts every hatch where the layout designed it. A plan can also be customised: any casing cell may be turned into any hatch
 * (the controller accepts them anywhere, within the limits of the machine); the choice is kept by the plan item as a {@link #code()}.
 */
public final class MfgPlan {
    /** What a cell holds. */
    public enum Kind {
        CASING("casing", 0xFF8A93A0, 'c'), CONTROLLER("controller", 0xFF2E3640, 'X'),
        PORT_FE("fe", 0xFFF4C424, 'e'), PORT_ITEM_IN("item_in", 0xFF3C78DC, 'i'), PORT_ITEM_OUT("item_out", 0xFFF08C32, 'o'), PORT_ITEM("item", 0xFF9670DC, 'b'),
        PORT_FLUID_IN("fluid_in", 0xFF32BEC8, 'f'), PORT_FLUID_OUT("fluid_out", 0xFF46C88C, 'g'), PORT_FLUID("fluid", 0xFF96D7FF, 'w'), PORT_NET("net", 0xFFECECEC, 'n');

        public final String id;
        /** ARGB colour of the kind in the plan, the accent of the hatch (FE yellow, item in blue / out orange / both violet, fluid in cyan / out green / coolant pale blue, network white). */
        public final int colour;
        /** One character of the {@link MfgPlan#code()}. */
        public final char code;

        Kind(String id, int colour, char code) {
            this.id = id;
            this.colour = colour;
            this.code = code;
        }

        /** True for the hatches. */
        public boolean isPort() { return this.ordinal() >= PORT_FE.ordinal(); }

        /** The hatch kind of a default layout entry. */
        public static Kind ofPort(MbLayout.Port p) { return ofHatch(MbLayout.hatchType(p)); }

        /** The hatch kind of a hatch type (a key of {@link Mfg#PORTS}). */
        public static Kind ofHatch(String type) {
            for (Kind k : values()) if (k.isPort() && k.id.equals(type)) return k;
            throw new IllegalArgumentException("hatch type " + type);
        }

        @Nullable
        public static Kind ofCode(char c) {
            for (Kind k : values()) if (k.code == c) return k;
            return null;
        }

        /** The kinds a casing cell can be turned into, in the order the plan screen cycles them. */
        public static List<Kind> cellChoices() {
            List<Kind> out = new ArrayList<>();
            out.add(CASING);
            for (Kind k : values()) if (k.isPort()) out.add(k);
            return out;
        }
    }

    /** State of one cell in the world. */
    public enum Status { OK, MISSING, WRONG }

    public final MbLayout layout;
    private final Kind[] kinds;
    private final MbLayout.Port[] portOf;
    private final Map<Kind, Integer> counts = new EnumMap<>(Kind.class);
    private final Map<String, Integer> groups = new LinkedHashMap<>();
    private final boolean custom;

    private MfgPlan(MbLayout l, @Nullable Kind[] override) {
        layout = l;
        custom = override != null;
        kinds = new Kind[l.cells()];
        portOf = new MbLayout.Port[l.cells()];
        for (int z = 0; z < l.h; z++) for (int y = 0; y < l.d; y++) for (int x = 0; x < l.w; x++) {
            int i = l.cellIndex(x, y, z);
            MbLayout.Port p = l.portAt(x, y, z);
            Kind k = x == l.cx && y == l.cy && z == l.cz ? Kind.CONTROLLER : override != null ? override[i] : p != null ? Kind.ofPort(p) : Kind.CASING;
            kinds[i] = k;
            portOf[i] = p != null && k == Kind.ofPort(p) ? p : null;
            counts.merge(k, 1, Integer::sum);
            if (k.isPort()) for (String g : MbLayout.groupsOf(k.id)) groups.merge(g, 1, Integer::sum);
        }
    }

    private static final Map<String, MfgPlan> CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    /** The default plan of a machine. */
    @Nullable
    public static MfgPlan of(String machineId) {
        MbLayout l = MbLayout.BY_ID.get(machineId);
        return l == null ? null : CACHE.computeIfAbsent(machineId, id -> new MfgPlan(l, null));
    }

    /** The plan of a machine with the hatch layout of {@code code} (see {@link #code()}); the default plan for a null or invalid code. */
    @Nullable
    public static MfgPlan of(String machineId, @Nullable String code) {
        MfgPlan def = of(machineId);
        if (def == null || code == null || code.length() != def.total()) return def;
        Kind[] k = new Kind[code.length()];
        for (int i = 0; i < k.length; i++) {
            Kind c = Kind.ofCode(code.charAt(i));
            boolean isCtrl = i == def.layout.cellIndex(def.layout.cx, def.layout.cy, def.layout.cz);
            if (c == null || isCtrl != (c == Kind.CONTROLLER)) return def;
            k[i] = c;
        }
        MfgPlan p = new MfgPlan(def.layout, k);
        return p.code().equals(def.code()) ? def : p;
    }

    public static List<MfgPlan> all() {
        List<MfgPlan> out = new ArrayList<>();
        for (String id : MbLayout.ORDER) out.add(of(id));
        return out;
    }

    /** One character per cell (cell index order, see {@link Kind#code}): the whole hatch layout in a string. */
    public String code() {
        StringBuilder b = new StringBuilder();
        for (Kind k : kinds) b.append(k.code);
        return b.toString();
    }

    /** True when the hatches are not where the layout designed them. */
    public boolean isCustom() { return custom; }

    /** This plan with one cell changed (never the controller's); the same plan when the change is refused. */
    public MfgPlan with(int cell, Kind k) {
        if (cell < 0 || cell >= kinds.length || kinds[cell] == Kind.CONTROLLER || k == Kind.CONTROLLER) return this;
        Kind[] n = kinds.clone();
        n[cell] = k;
        return of(layout.id, new MfgPlan(layout, n).code());
    }

    public Kind kind(int x, int y, int z) { return kinds[layout.cellIndex(x, y, z)]; }

    /** The default layout entry of the cell when the plan still holds that hatch there, otherwise null. */
    @Nullable
    public MbLayout.Port port(int x, int y, int z) { return portOf[layout.cellIndex(x, y, z)]; }

    /** Number of blocks of a kind the machine needs (the controller counts as one). */
    public int count(Kind k) { return counts.getOrDefault(k, 0); }

    /** Number of hatches in a group of {@link MbLayout#GROUPS} (a bidirectional bus counts in both item groups). */
    public int groupCount(String group) { return groups.getOrDefault(group, 0); }

    /** True when the hatches of the plan are within the limits of the machine (so that the controller forms). */
    public boolean valid() { return layout.checkCounts(groups) == null; }

    public int total() { return layout.cells(); }

    /** The block a kind stands for. */
    public static Block block(MbLayout l, Kind k) {
        return switch (k) {
            case CASING -> Mfg.CASING.get();
            case CONTROLLER -> Mfg.CONTROLLERS.get(l.id).get();
            default -> Mfg.PORTS.get(k.id).get();
        };
    }

    /** Compares the world with the plan, strictly (see {@link #scan(Level, BlockPos, Direction, boolean)}). */
    public Status[] scan(Level level, BlockPos ctrl, Direction f) { return scan(level, ctrl, f, false); }

    /** Compares the world with the plan around a controller at {@code ctrl} facing {@code f}; one status per cell, indexed like MbLayout.cellIndex.
     * A formed part is the same block as the loose one, so a formed machine reads all OK. Cells in unloaded chunks read MISSING.
     * {@code lenient}: a casing or any hatch is right wherever the plan wants a casing or a hatch (the controller accepts them anywhere), used when there is no projection. */
    public Status[] scan(Level level, BlockPos ctrl, Direction f, boolean lenient) {
        Status[] out = new Status[layout.cells()];
        for (int z = 0; z < layout.h; z++) for (int y = 0; y < layout.d; y++) for (int x = 0; x < layout.w; x++) {
            int i = layout.cellIndex(x, y, z);
            BlockPos p = layout.pos(ctrl, f, x, y, z);
            if (!level.isLoaded(p)) { out[i] = Status.MISSING; continue; }
            var s = level.getBlockState(p);
            boolean ok = s.getBlock() == block(layout, kinds[i]) || lenient && kinds[i] != Kind.CONTROLLER && s.getBlock() instanceof MbPartBlock;
            out[i] = ok ? Status.OK : s.isAir() || s.canBeReplaced() ? Status.MISSING : Status.WRONG;
        }
        return out;
    }
}

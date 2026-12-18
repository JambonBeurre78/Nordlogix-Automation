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
        /** The old machine casing (old shape only). */
        CASING("casing", 0xFF8A93A0, 'c'), CONTROLLER("controller", 0xFF2E3640, 'X'),
        /** Hollow cell of the new shape: nothing is built there. */
        AIR("air", 0xFF1B2129, '.'),
        // structure blocks of the new shape (Mfg.STRUCT keys); a hatch may replace the first three
        PLATED("plated", 0xFF8499B3, 'p'), FRAME("frame", 0xFF5A6E8A, 'r'), STAIN("stain", 0xFFC4CCD6, 's'), HEAT("heat", 0xFF706C8C, 'h'),
        PIPE("pipe", 0xFF3CAABE, 'P'), GEAR("gear", 0xFF7A8AA6, 'G'), FILT("filt", 0xFF5C7078, 'l'), VENT("vent", 0xFF8A94A4, 'v'),
        GLASS("glass", 0xFF9CC6E4, 'a'), BED("bed", 0xFFAAB2BE, 't'), COILC("coilc", 0xFFC47846, 'C'), COILH("coilh", 0xFFE26028, 'H'),
        COILL("coill", 0xFF28969E, 'O'), PLINTH("plinth", 0xFFD4B020, 'L'), ARM("arm", 0xFFE0E4EA, 'A'),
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

        /** True for the structure blocks of the new shape. */
        public boolean isStruct() { return this.ordinal() >= PLATED.ordinal() && this.ordinal() < PORT_FE.ordinal(); }

        /** True when a hatch may stand instead of this kind of cell. */
        public boolean hatchCapable() { return this == CASING || this == PLATED || this == FRAME || this == STAIN; }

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

        /** The kinds a cell whose structure is {@code base} can be turned into, in the order the plan screen cycles them (just the base for a cell no hatch can replace). */
        public static List<Kind> cellChoices(Kind base) {
            List<Kind> out = new ArrayList<>();
            out.add(base);
            if (base.hatchCapable()) for (Kind k : values()) if (k.isPort()) out.add(k);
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
            Kind k = x == l.cx && y == l.cy && z == l.cz ? Kind.CONTROLLER : override != null ? override[i] : p != null ? Kind.ofPort(p) : base(l, i);
            kinds[i] = k;
            portOf[i] = p != null && k == Kind.ofPort(p) ? p : null;
            counts.merge(k, 1, Integer::sum);
            if (k.isPort()) for (String g : MbLayout.groupsOf(k.id)) groups.merge(g, 1, Integer::sum);
        }
    }

    /** The structure kind of a cell without a hatch: the machine casing (old shape) or the block of its structure character. */
    public static Kind base(MbLayout l, int cell) {
        Kind k = Kind.ofCode(l.cellChar(cell));
        return k == null || k == Kind.CONTROLLER ? Kind.CASING : k;
    }

    /** The kind of a cell of the default plan before any hatch: what stands there when the hatch is taken away. */
    public Kind baseKind(int x, int y, int z) { return base(layout, layout.cellIndex(x, y, z)); }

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
            Kind b = base(def.layout, i);
            if (!isCtrl && c != b && !(c.isPort() && b.hatchCapable())) return def; // only a hatch can replace a casing cell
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
        Kind b = base(layout, cell);
        if (k != b && !(k.isPort() && b.hatchCapable())) return this;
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
            case AIR -> net.minecraft.world.level.block.Blocks.AIR;
            default -> k.isStruct() ? Mfg.STRUCT.get(k.id).get() : Mfg.PORTS.get(k.id).get();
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
            if (kinds[i] == Kind.AIR) { out[i] = s.isAir() || s.canBeReplaced() ? Status.OK : Status.WRONG; continue; }
            boolean ok = s.getBlock() == block(layout, kinds[i]);
            if (!ok && lenient && (kinds[i].hatchCapable() || kinds[i].isPort()) && s.getBlock() instanceof MbPartBlock pb)
                ok = pb.isHatch() || layout.legacy && pb.isLegacyPart() || kinds[i].isPort() && s.getBlock() == block(layout, base(layout, i));
            out[i] = ok ? Status.OK : s.isAir() || s.canBeReplaced() ? Status.MISSING : Status.WRONG;
        }
        return out;
    }
}

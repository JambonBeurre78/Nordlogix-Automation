package com.jambonbeurre78.automation.mfg;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shape of a machining multiblock, read from data/mcautomation/mfg/layouts.json (written by tools/gen_manufacturing.py from tools/mb_machines.py).
 * Cells (x, y, z) are seen from the front of the machine: x from left to right, y the depth (0 = front), z up. The controller's FACING is the
 * direction its front looks.
 * <p>
 * Each machine has two shapes. The current one ({@link #BY_ID}) is a Modern Industrialization style multiblock: a shell of plated steel casing, frame
 * columns and a stainless roof around a mostly hollow room, with functional blocks (pipes, gearboxes, coils, glass, ...) at fixed cells, given as
 * {@code layers} of structure characters (the palette of layouts.json, see {@link MfgPlan.Kind}); a hatch may replace any plated, frame or stainless
 * cell. The old shape ({@link #LEGACY}, a solid 3 x 2 x 3 box of machine casing and hatches) is still accepted by the controller, so machines
 * built before keep working.
 */
public final class MbLayout {
    public record Port(String type, String io, int x, int y, int z, String face) {}

    /** The current (new) layout of each machine. */
    public static final Map<String, MbLayout> BY_ID = new LinkedHashMap<>();
    /** The old layout of each machine (solid box of machine casing and hatches), kept so that machines built with it still form. */
    public static final Map<String, MbLayout> LEGACY = new LinkedHashMap<>();
    /** Machine ids in order. The machine property of a formed part of the old layout is its index + 1 (1..8), of the new layout its index + 9 (0 = not formed). */
    public static final List<String> ORDER = new ArrayList<>();
    /** The machine property of a part formed in the new shape (the old shape uses 1..8, the index of the machine + 1). */
    public static final int NEW_FORMED = 9;

    public final String id;
    /** True for the old solid-box shape. */
    public final boolean legacy;
    /** One structure character per cell (index {@link #cellIndex}), null for the old shape. */
    @Nullable
    private final char[] cells;
    /** The old shape of the same machine (null for an old shape itself). */
    @Nullable
    public final MbLayout legacyShape;
    public final MachineKind kind;
    public final int w, d, h, cx, cy, cz;
    /** The default hatch layout (what the plan prints): one entry per hatch, at the cell the machine was designed with. Any casing cell may hold a hatch instead. */
    public final List<Port> ports = new ArrayList<>();
    /** Allowed number of hatches per group ({@link #GROUPS}): {min, max}. Read from the "hatches" entry of layouts.json. */
    private final Map<String, int[]> limits = new LinkedHashMap<>();

    /** Hatch groups that are counted: power, item input, item output, fluid, network. A bidirectional item bus counts for both item groups. */
    public static final List<String> GROUPS = List.of("fe", "item_in", "item_out", "fluid", "net");

    /** Groups a hatch type counts in. */
    public static List<String> groupsOf(String type) {
        return switch (type) {
            case "fe" -> List.of("fe");
            case "item_in" -> List.of("item_in");
            case "item_out" -> List.of("item_out");
            case "item" -> List.of("item_in", "item_out");
            case "fluid", "fluid_in", "fluid_out" -> List.of("fluid");
            case "net" -> List.of("net");
            default -> List.of();
        };
    }

    /** The hatch type (a key of {@link Mfg#PORTS}) of a default layout entry. */
    public static String hatchType(Port p) {
        if (!p.type().equals("item")) return p.type();
        return p.io().equals("in") ? "item_in" : p.io().equals("out") ? "item_out" : "item";
    }

    static {
        try (var in = MbLayout.class.getResourceAsStream("/data/mcautomation/mfg/layouts.json")) {
            if (in != null) {
                JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (JsonElement e : root.getAsJsonArray("machines")) {
                    JsonObject o = e.getAsJsonObject();
                    MbLayout old = o.has("legacy") ? new MbLayout(o, o.getAsJsonObject("legacy"), null) : null;
                    MbLayout l = new MbLayout(o, o, old);
                    BY_ID.put(l.id, l);
                    if (old != null) LEGACY.put(l.id, old);
                    ORDER.add(l.id);
                }
            }
        } catch (java.io.IOException | RuntimeException ex) {
            throw new IllegalStateException("layouts.json", ex);
        }
    }

    /** {@code o} holds id and kind, {@code shape} the size, controller, ports, hatch limits and (new shape) layers. */
    private MbLayout(JsonObject o, JsonObject shape, @Nullable MbLayout old) {
        id = o.get("id").getAsString();
        kind = MachineKind.valueOf(o.get("kind").getAsString());
        legacy = shape != o;
        legacyShape = old;
        JsonArray s = shape.getAsJsonArray("size"), c = shape.getAsJsonArray("controller");
        w = s.get(0).getAsInt(); d = s.get(1).getAsInt(); h = s.get(2).getAsInt();
        cx = c.get(0).getAsInt(); cy = c.get(1).getAsInt(); cz = c.get(2).getAsInt();
        for (String g : GROUPS) limits.put(g, new int[]{0, 99});
        if (shape.has("hatches")) for (var e : shape.getAsJsonObject("hatches").entrySet()) {
            JsonArray a = e.getValue().getAsJsonArray();
            limits.put(e.getKey(), new int[]{a.get(0).getAsInt(), a.get(1).getAsInt()});
        }
        for (JsonElement e : shape.getAsJsonArray("ports")) {
            JsonObject p = e.getAsJsonObject();
            JsonArray cell = p.getAsJsonArray("cell");
            ports.add(new Port(p.get("type").getAsString(), p.get("io").getAsString(), cell.get(0).getAsInt(), cell.get(1).getAsInt(), cell.get(2).getAsInt(), p.get("face").getAsString()));
        }
        if (legacy || !o.has("layers")) {
            cells = null;
        } else {
            cells = new char[w * d * h];
            JsonArray layers = o.getAsJsonArray("layers");
            for (int z = 0; z < h; z++) for (int y = 0; y < d; y++) {
                String row = layers.get(z).getAsJsonArray().get(y).getAsString();
                for (int x = 0; x < w; x++) cells[cellIndex(x, y, z)] = row.charAt(x);
            }
        }
    }

    /** The structure character of a cell of the new shape ('X' controller, '.' air, see the palette of layouts.json); 'c' (machine casing) for the old shape. */
    public char cellChar(int cell) { return cells == null ? 'c' : cells[cell]; }

    /** The machine-property value of a part formed in this shape. */
    public int machineIndex() { return legacy ? ORDER.indexOf(id) + 1 : NEW_FORMED; }

    /** The old shape of the machine a formed part of the old layout belongs to (machine property 1..8), or null for 0, 9 and out of range. */
    @Nullable
    public static MbLayout ofMachineIndex(int m) {
        return m >= 1 && m <= ORDER.size() && m < NEW_FORMED ? LEGACY.get(ORDER.get(m - 1)) : null;
    }

    /**
     * Bit mask of the faces of a cell of the box that look out of the machine (north = front 1, south 2, east 4, west 8, up 16, down 32; only a cell
     * with no other outside face has down): the block state "cell" of a formed part of the new shape, used by the hatch plate models.
     */
    public int exteriorMask(int x, int y, int z) {
        int m = 0;
        if (y == 0) m |= 1;
        if (y == d - 1) m |= 2;
        if (x == 0) m |= 4;
        if (x == w - 1) m |= 8;
        if (z == h - 1) m |= 16;
        if (m == 0 && z == 0) m |= 32;
        return m;
    }

    /** {min, max} number of hatches of a group. */
    public int[] limit(String group) { return limits.get(group); }

    public int cellIndex(int x, int y, int z) { return x + w * (y + d * z); }

    public int cells() { return w * d * h; }

    @Nullable
    public Port portAt(int x, int y, int z) {
        for (Port p : ports) if (p.x() == x && p.y() == y && p.z() == z) return p;
        return null;
    }

    @Nullable
    public Port portOfCell(int cell) {
        for (Port p : ports) if (cellIndex(p.x(), p.y(), p.z()) == cell) return p;
        return null;
    }

    /** World position of cell (x, y, z) when the controller stands at {@code ctrl} looking towards {@code f}. */
    public BlockPos pos(BlockPos ctrl, Direction f, int x, int y, int z) {
        // seen from outside the front, the right of the viewer is -x for a machine facing north; the depth goes into the machine
        int dx = -(x - cx), dz = y - cy, dy = z - cz;
        return switch (f) {
            case EAST -> ctrl.offset(-dz, dy, dx);
            case SOUTH -> ctrl.offset(-dx, dy, -dz);
            case WEST -> ctrl.offset(dz, dy, -dx);
            default -> ctrl.offset(dx, dy, dz);
        };
    }

    /** The block a cell must hold (a hatch may stand on a casing cell instead, see {@link #check}). */
    public Block expected(int x, int y, int z) {
        if (legacy) {
            Port p = portAt(x, y, z);
            return p == null ? Mfg.CASING.get() : Mfg.PORTS.get(hatchType(p)).get();
        }
        return MfgPlan.block(this, MfgPlan.Kind.ofCode(cellChar(cellIndex(x, y, z))));
    }

    /** The block the default layout puts in a cell: the hatch of the default hatch layout where there is one, else {@link #expected}. */
    public Block defaultBlock(int x, int y, int z) {
        Port p = portAt(x, y, z);
        return p != null ? Mfg.PORTS.get(hatchType(p)).get() : expected(x, y, z);
    }

    /** The message for a hatch count outside its limits, or null when every group is within them. {@code counts} maps a group to its number of hatches. */
    @Nullable
    public Component checkCounts(Map<String, Integer> counts) {
        for (String g : GROUPS) {
            int n = counts.getOrDefault(g, 0);
            int[] lim = limits.get(g);
            if (n < lim[0]) return Component.translatable("message.mcautomation.mb.hatch_min", Component.translatable("gui.mcautomation.plan.group." + g), lim[0], n);
            if (n > lim[1]) return Component.translatable("message.mcautomation.mb.hatch_max", Component.translatable("gui.mcautomation.plan.group." + g), lim[1], n);
        }
        return null;
    }

    /**
     * Checks the structure around a controller. Old shape: every cell of the box is a machine casing or a hatch. New shape: every cell holds the
     * block of its structure character (air cells must be empty), except that a hatch may stand on any plated, frame or stainless cell. The number
     * of hatches of each group must be within the limits of the machine. Returns null when it is complete (the parts are appended to {@code parts},
     * air cells are not parts), otherwise the message naming the first wrong cell or hatch count. Parts already formed by another controller are refused.
     */
    @Nullable
    public Component check(Level level, BlockPos ctrl, Direction f, List<BlockPos> parts) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (int z = 0; z < h; z++) for (int y = 0; y < d; y++) for (int x = 0; x < w; x++) {
            if (x == cx && y == cy && z == cz) continue;
            BlockPos p = pos(ctrl, f, x, y, z);
            if (!level.isLoaded(p)) return Component.translatable("message.mcautomation.mb.unloaded");
            BlockState s = level.getBlockState(p);
            MfgPlan.Kind want = legacy ? MfgPlan.Kind.CASING : MfgPlan.Kind.ofCode(cellChar(cellIndex(x, y, z)));
            if (want == MfgPlan.Kind.AIR) {
                if (!s.isAir() && !s.canBeReplaced())
                    return Component.translatable("message.mcautomation.mb.expected", Component.translatable("gui.mcautomation.plan.kind.air"), p.getX(), p.getY(), p.getZ(), s.getBlock().getName());
                continue;
            }
            boolean ok = s.getBlock() instanceof MbPartBlock pb && (legacy ? pb.isLegacyPart()
                    : s.getBlock() == MfgPlan.block(this, want) || want.hatchCapable() && pb.isHatch());
            if (!ok) return Component.translatable("message.mcautomation.mb.expected", expected(x, y, z).getName(), p.getX(), p.getY(), p.getZ(), s.getBlock().getName());
            MbPartBlock pb = (MbPartBlock) s.getBlock();
            if (level.getBlockEntity(p) instanceof MbPart part && part.controllerPos() != null && !part.controllerPos().equals(ctrl))
                return Component.translatable("message.mcautomation.mb.busy", p.getX(), p.getY(), p.getZ());
            for (String g : groupsOf(pb.type)) counts.merge(g, 1, Integer::sum);
            parts.add(p);
        }
        Component bad = checkCounts(counts);
        if (bad != null) parts.clear();
        return bad;
    }
}

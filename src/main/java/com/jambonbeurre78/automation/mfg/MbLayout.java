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
 * Shape of a machining multiblock, read from data/mcautomation/mfg/layouts.json (written by tools/gen_manufacturing.py, which also draws the
 * models of each cell). Cells (x, y, z) are seen from the front of the machine: x from left to right, y the depth (0 = front), z up. Every cell of
 * the box is a block: the controller, a port (casing with a plate) or a plain casing. The controller's FACING is the direction its front looks.
 */
public final class MbLayout {
    public record Port(String type, String io, int x, int y, int z, String face) {}

    public static final Map<String, MbLayout> BY_ID = new LinkedHashMap<>();
    /** The machine property value of a formed part is its index in this list + 1 (0 = not formed). */
    public static final List<String> ORDER = new ArrayList<>();

    public final String id;
    public final MachineKind kind;
    public final int w, d, h, cx, cy, cz;
    public final List<Port> ports = new ArrayList<>();

    static {
        try (var in = MbLayout.class.getResourceAsStream("/data/mcautomation/mfg/layouts.json")) {
            if (in != null) {
                JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (JsonElement e : root.getAsJsonArray("machines")) {
                    MbLayout l = new MbLayout(e.getAsJsonObject());
                    BY_ID.put(l.id, l);
                    ORDER.add(l.id);
                }
            }
        } catch (java.io.IOException | RuntimeException ex) {
            throw new IllegalStateException("layouts.json", ex);
        }
    }

    private MbLayout(JsonObject o) {
        id = o.get("id").getAsString();
        kind = MachineKind.valueOf(o.get("kind").getAsString());
        JsonArray s = o.getAsJsonArray("size"), c = o.getAsJsonArray("controller");
        w = s.get(0).getAsInt(); d = s.get(1).getAsInt(); h = s.get(2).getAsInt();
        cx = c.get(0).getAsInt(); cy = c.get(1).getAsInt(); cz = c.get(2).getAsInt();
        for (JsonElement e : o.getAsJsonArray("ports")) {
            JsonObject p = e.getAsJsonObject();
            JsonArray cell = p.getAsJsonArray("cell");
            ports.add(new Port(p.get("type").getAsString(), p.get("io").getAsString(), cell.get(0).getAsInt(), cell.get(1).getAsInt(), cell.get(2).getAsInt(), p.get("face").getAsString()));
        }
    }

    public int machineIndex() { return ORDER.indexOf(id) + 1; }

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

    /** The block a cell must hold. */
    public Block expected(int x, int y, int z) {
        Port p = portAt(x, y, z);
        if (p == null) return Mfg.CASING.get();
        return Mfg.PORTS.get(p.type()).get();
    }

    /**
     * Checks the structure around a controller. Returns null when it is complete (the parts are appended to {@code parts}), otherwise the message
     * naming the first wrong cell. Parts already formed by another controller are refused.
     */
    @Nullable
    public Component check(Level level, BlockPos ctrl, Direction f, List<BlockPos> parts) {
        for (int z = 0; z < h; z++) for (int y = 0; y < d; y++) for (int x = 0; x < w; x++) {
            if (x == cx && y == cy && z == cz) continue;
            BlockPos p = pos(ctrl, f, x, y, z);
            if (!level.isLoaded(p)) return Component.translatable("message.mcautomation.mb.unloaded");
            BlockState s = level.getBlockState(p);
            Block want = expected(x, y, z);
            if (s.getBlock() != want)
                return Component.translatable("message.mcautomation.mb.expected", want.getName(), p.getX(), p.getY(), p.getZ(), s.getBlock().getName());
            if (level.getBlockEntity(p) instanceof MbPart part && part.controllerPos() != null && !part.controllerPos().equals(ctrl))
                return Component.translatable("message.mcautomation.mb.busy", p.getX(), p.getY(), p.getZ());
            parts.add(p);
        }
        return null;
    }
}

package com.jambonbeurre78.automation.net;

import appeng.api.networking.IGrid;
import com.jambonbeurre78.automation.cabinet.Family;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.drive.DriveBlockEntity;
import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import com.jambonbeurre78.automation.net.NetOverview.Row;
import com.jambonbeurre78.automation.net.bus.PatchCabinetBlockEntity;
import com.jambonbeurre78.automation.net.lan.Mac;
import com.jambonbeurre78.automation.robot.RobotBlockEntity;
import com.jambonbeurre78.automation.security.PlcAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Server side of the network overview: walks the sub-networks the laptop reaches (through the patch cabinet tunnels) and describes
 * every device in {@link Row}s, plus the devices the world's address book remembers that are out of reach. Everything the client sees
 * comes from here (positions included); the client only sends row ids back, which are looked up again in a fresh snapshot.
 */
public final class NetOverviewBuilder {
    private NetOverviewBuilder() {}

    /** Id of a device without a network identity (drive, robot, machine): its position. */
    public static String posId(BlockPos p) {
        return "pos:" + p.asLong();
    }

    /**
     * @param grid   the sub-network of the laptop
     * @param viewer the player looking (rights of the rows); may be null
     * @param from   where the laptop is (distances)
     */
    public static List<Row> build(IGrid grid, ServerLevel level, @Nullable ServerPlayer viewer, BlockPos from, long now) {
        List<Row> out = new ArrayList<>();
        if (grid == null) return out;
        NetTopology.View v = NetTopology.explore(grid, now);
        var dir = NetService.dir(level.getServer());
        String dim = level.dimension().location().toString();
        long tick = level.getServer().getTickCount();
        IdentityHashMap<IGrid, Integer> meIndex = new IdentityHashMap<>();
        Set<UUID> reached = new HashSet<>();
        for (NetTopology.Seg s : v.segs) {
            int me = -1;
            for (PatchCabinetBlockEntity p : s.patches) {
                IGrid up = p.uplink();
                if (up == null) continue;
                Integer i = meIndex.get(up);
                if (i == null) {
                    i = meIndex.size();
                    meIndex.put(up, i);
                }
                if (me < 0) me = i;
            }
            for (int i = 0; i < s.heads.size(); i++) {
                SectionBlockEntity h = s.heads.get(i);
                String name = SectionBlockEntity.nameOf(s.heads, i);
                var e = NetService.ensure(h);
                if (e != null) reached.add(e.id);
                Hardware hw = h.hardware();
                boolean redwell = h.family() == Family.REDWELL;
                Hardware.Fault f = h.fault();
                String cpu = hw.cpuSlot < 0 ? "" : redwell ? "RX-" + hw.cpuTier : "NX-1200";
                add(out, new Row(e == null ? posId(h.getBlockPos()) : e.id.toString(), redwell ? NetOverview.REDWELL : NetOverview.PLC, name,
                        e == null || e.ip == null ? "" : e.ip.toString(), e != null && e.fixed, e == null ? "" : Mac.format(e.id), me, s.index, s.hops, s.up,
                        cpu, h.netState(), f == Hardware.Fault.NONE ? "" : f.name().toLowerCase(java.util.Locale.ROOT), h.scanMicros(), h.plc.tags.size(),
                        Hardware.tagCap(hw.cpuTier), dim, h.getBlockPos().getX(), h.getBlockPos().getY(), h.getBlockPos().getZ(), dist(from, h.getBlockPos()), 0,
                        h.ownerName(), h.isLocked(), viewer == null ? !h.isLocked() : PlcAccess.mayControl(h, viewer), true));
            }
            for (PatchCabinetBlockEntity p : s.patches) {
                var e = NetService.ensure(p);
                if (e != null) reached.add(e.id);
                BlockPos at = p.netPos();
                add(out, new Row(e == null ? posId(at) : e.id.toString(), NetOverview.PATCH, "", e == null || e.ip == null ? "" : e.ip.toString(), e != null && e.fixed,
                        e == null ? "" : Mac.format(e.id), me, s.index, s.hops, s.up, "", p.netState(), "", 0, 0, 0, dim, at.getX(), at.getY(), at.getZ(),
                        dist(from, at), 0, "", false, false, true));
            }
            for (FabBlockEntity m : new ArrayList<>(s.grid.getMachines(FabBlockEntity.class))) {
                if (m.isRemoved() || !m.isFormed()) continue;
                int st = m.status;
                boolean fault = st == FabBlockEntity.ST_NO_KEY || st == FabBlockEntity.ST_NO_TOOL || st == FabBlockEntity.ST_NO_POWER || st == FabBlockEntity.ST_NOT_FORMED;
                String state = st == FabBlockEntity.ST_RUN ? NetOverview.RUN : fault ? NetOverview.FAULT : NetOverview.IDLE;
                String why = st == FabBlockEntity.ST_NO_KEY ? "no_key" : st == FabBlockEntity.ST_NO_TOOL ? "no_tool" : st == FabBlockEntity.ST_NO_POWER ? "no_power" : "";
                device(out, m.getBlockPos(), NetOverview.MACHINE, m.kind.id(), me, s, state, why, dim, from);
            }
            for (RobotBlockEntity r : new ArrayList<>(s.grid.getMachines(RobotBlockEntity.class)))
                if (!r.isRemoved()) device(out, r.getBlockPos(), NetOverview.ROBOT, "", me, s, r.isRunning() ? NetOverview.RUN : NetOverview.IDLE, "", dim, from);
            for (DriveBlockEntity d : new ArrayList<>(s.grid.getMachines(DriveBlockEntity.class)))
                if (!d.isRemoved()) device(out, d.getBlockPos(), NetOverview.DRIVE, "", me, s, d.networked() ? NetOverview.RUN : NetOverview.IDLE, "", dim, from);
        }
        // known by the address book but not in reach (unloaded, unpowered, split off, other dimension)
        for (var e : dir.all()) {
            if (reached.contains(e.id) || !(e.kind.equals("plc") || e.kind.equals("patch")) || e.dim.isEmpty()) continue;
            BlockPos p = BlockPos.of(e.pos);
            add(out, new Row(e.id.toString(), e.kind.equals("plc") ? NetOverview.PLC : NetOverview.PATCH, "", e.ip == null ? "" : e.ip.toString(), e.fixed, Mac.format(e.id),
                    -1, -1, 0, false, "", NetOverview.OFFLINE, "", 0, 0, 0, e.dim, p.getX(), p.getY(), p.getZ(), e.dim.equals(dim) ? dist(from, p) : -1,
                    Math.max(0, tick - e.seen), "", false, false, false));
        }
        return out;
    }

    private static void device(List<Row> out, BlockPos p, String kind, String name, int me, NetTopology.Seg s, String state, String fault, String dim, BlockPos from) {
        add(out, new Row(posId(p), kind, name, "", false, "", me, s.index, s.hops, s.up, "", state, fault, 0, 0, 0, dim, p.getX(), p.getY(), p.getZ(), dist(from, p), 0,
                "", false, false, true));
    }

    private static void add(List<Row> out, Row r) {
        if (out.size() < NetOverview.MAX_ROWS) out.add(r);
    }

    private static int dist(BlockPos a, BlockPos b) {
        return (int) Math.round(Math.sqrt(a.distSqr(b)));
    }

    /** The row with this id in a fresh snapshot (null: gone). The id is all the client sends; the position comes from here. */
    @Nullable
    public static Row find(List<Row> rows, String id) {
        for (Row r : rows) if (r.id().equals(id)) return r;
        return null;
    }
}

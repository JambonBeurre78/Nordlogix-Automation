package com.jambonbeurre78.automation.net;

import appeng.api.networking.IGrid;
import com.jambonbeurre78.automation.Config;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.net.bus.PatchCabinetBlockEntity;
import com.jambonbeurre78.automation.net.lan.AddressDirectory;
import com.jambonbeurre78.automation.net.lan.Ip4;
import com.jambonbeurre78.automation.net.lan.Mac;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** What the engineering laptop shows of the network (its address field and its network page), and how it sets an address. Server side. */
public final class NetPage {
    private NetPage() {}

    /** Most devices a page lists (and gives an address to). */
    public static final int MAX_DEVICES = 64;

    /** A device of the network and where it sits. */
    public record Row(NetDevice device, NetTopology.Seg seg, String name) {}

    /** Every PLC cabinet and patch cabinet the grid reaches, own sub-network first. */
    public static List<Row> devices(IGrid grid, long now) {
        List<Row> out = new ArrayList<>();
        if (grid == null) return out;
        NetTopology.View v = NetTopology.explore(grid, now);
        for (NetTopology.Seg s : v.segs) {
            for (int i = 0; i < s.heads.size() && out.size() < MAX_DEVICES; i++) out.add(new Row(s.heads.get(i), s, SectionBlockEntity.nameOf(s.heads, i)));
            for (PatchCabinetBlockEntity p : s.patches) if (out.size() < MAX_DEVICES) out.add(new Row(p, s, ""));
        }
        return out;
    }

    /** The address of one PLC for the field of the device view (empty while it has none: nothing is made just to look). */
    public static CompoundTag self(@Nullable SectionBlockEntity head, @Nullable ServerLevel level) {
        CompoundTag t = new CompoundTag();
        if (head == null || level == null || !head.netIdentity().has()) return t;
        AddressDirectory.Entry e = NetService.dir(level.getServer()).get(head.netIdentity().id);
        if (e == null) return t;
        fill(t, e, null);
        return t;
    }

    private static void fill(CompoundTag t, AddressDirectory.Entry e, @Nullable AddressDirectory dir) {
        t.putString("Id", e.id.toString());
        t.putString("Ip", e.ip == null ? "" : e.ip.toString());
        t.putBoolean("Fixed", e.fixed);
        t.putString("Mac", Mac.format(e.id));
        if (e.conflict != null) {
            t.putString("Wanted", e.wanted == null ? "" : e.wanted.toString());
            t.putString("Conflict", e.conflict.toString());
        }
    }

    /** The network page: every device in reach (they all get an address now: opening the page is what asks for them), and the remote tags of the target PLC. */
    public static CompoundTag page(IGrid grid, ServerLevel level, long now, @Nullable SectionBlockEntity target) {
        CompoundTag t = new CompoundTag();
        var dir = NetService.dir(level.getServer());
        ListTag list = new ListTag();
        for (Row r : devices(grid, now)) {
            var e = NetService.ensure(r.device());
            if (e == null) continue;
            CompoundTag c = new CompoundTag();
            fill(c, e, dir);
            c.putString("Kind", r.device().netKind());
            c.putString("Name", r.name());
            c.putString("State", r.device().netState());
            c.putInt("Seg", r.seg().index);
            c.putInt("Hops", r.seg().hops);
            c.putBoolean("Up", r.seg().up);
            c.putLong("Pos", r.device().netPos().asLong());
            c.putBoolean("Self", target != null && r.device() == target);
            list.add(c);
        }
        t.put("Devices", list);
        if (target != null) t.put("Links", target.netLinks());
        return t;
    }

    public enum Outcome { OK, OFF, BAD_IP, DUPLICATE, NOT_FOUND }

    /** Result of {@link #setAddress}: the outcome and, for a duplicate, who has the address. */
    public record Set(Outcome outcome, String holder) {}

    /**
     * Sets (text = an address) or clears (blank: automatic) the fixed address of a device the grid reaches. The rights of the player
     * are checked by the caller.
     */
    public static Set setAddress(NetDevice d, String text) {
        if (!Config.netEnabled()) return new Set(Outcome.OFF, "");
        String s = text == null ? "" : text.trim();
        Ip4 ip = null;
        if (!s.isEmpty()) {
            ip = Ip4.parse(s);
            if (ip == null) return new Set(Outcome.BAD_IP, "");
        }
        var r = NetService.setFixed(d, ip);
        if (r == AddressDirectory.Result.DUPLICATE) {
            String who = "?";
            if (d.be().getLevel() instanceof ServerLevel sl) {
                var h = NetService.dir(sl.getServer()).byIp(ip);
                if (h != null) who = h.ip + " / " + Mac.format(h.id);
            }
            return new Set(Outcome.DUPLICATE, who);
        }
        return new Set(r == AddressDirectory.Result.OK ? Outcome.OK : Outcome.BAD_IP, "");
    }

    @Nullable
    public static NetDevice find(List<Row> rows, String id) {
        try {
            UUID u = UUID.fromString(id);
            for (Row r : rows) if (u.equals(r.device().netIdentity().id)) return r.device();
        } catch (IllegalArgumentException ignored) {
        }
        return null;
    }
}

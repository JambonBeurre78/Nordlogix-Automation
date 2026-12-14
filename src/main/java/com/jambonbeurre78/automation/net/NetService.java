package com.jambonbeurre78.automation.net;

import com.jambonbeurre78.automation.Config;
import com.jambonbeurre78.automation.net.lan.AddressDirectory;
import com.jambonbeurre78.automation.net.lan.Ip4;
import com.jambonbeurre78.automation.net.lan.Mac;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The address book of the world (a SavedData of the overworld, one per save) and the few things the devices do with it. Nothing
 * here runs, and nothing is saved, until a device gets an address: a player opens the network page, sets an address, or a
 * program uses a remote tag.
 */
public final class NetService {
    private NetService() {}

    private static final String NAME = "mcautomation_network";
    /** An entry nobody refreshed for this long (ticks) and whose block is gone from a loaded chunk is forgotten. */
    public static final int FORGET_TICKS = 600, MAINTAIN_TICKS = 200;

    public static final class Data extends SavedData {
        public final AddressDirectory dir = new AddressDirectory();

        public static Data load(CompoundTag tag, HolderLookup.Provider reg) {
            Data d = new Data();
            d.dir.setCursor(tag.getInt("Cursor"));
            ListTag list = tag.getList("Devices", 10);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag t = list.getCompound(i);
                if (!t.hasUUID("Id")) continue;
                d.dir.restore(t.getUUID("Id"), t.getString("Kind"), t.contains("Ip", 8) ? Ip4.parse(t.getString("Ip")) : null,
                        t.getBoolean("Fixed"), t.getString("Dim"), t.getLong("Pos"));
            }
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider reg) {
            tag.putInt("Cursor", dir.cursor());
            ListTag list = new ListTag();
            for (var e : dir.all()) {
                CompoundTag t = new CompoundTag();
                t.putUUID("Id", e.id);
                t.putString("Kind", e.kind);
                if (e.ip != null) t.putString("Ip", e.ip.toString());
                t.putBoolean("Fixed", e.fixed);
                t.putString("Dim", e.dim);
                t.putLong("Pos", e.pos);
                list.add(t);
            }
            tag.put("Devices", list);
            return tag;
        }
    }

    public static Data data(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Data::new, Data::load, null), NAME);
    }

    public static AddressDirectory dir(MinecraftServer server) {
        return data(server).dir;
    }

    public static void configChanged() {}

    private static long lastMaintain = Long.MIN_VALUE;

    /** The device gets its identity (first time) and its entry in the directory. Null when the network is off or on the client. */
    @Nullable
    public static AddressDirectory.Entry ensure(NetDevice d) {
        BlockEntity be = d.be();
        if (!Config.netEnabled() || !(be.getLevel() instanceof ServerLevel sl)) return null;
        NetIdentity ni = d.netIdentity();
        Data data = data(sl.getServer());
        AddressDirectory dir = data.dir;
        boolean changed = false;
        String dim = sl.dimension().location().toString();
        long pos = d.netPos().asLong();
        if (!ni.has()) {
            ni.id = UUID.randomUUID();
            changed = true;
        } else {
            var old = dir.get(ni.id);
            // a copy of a device (structure, clone, a pasted block entity) carries the same id: the newcomer gets a new one
            if (old != null && !old.dim.isEmpty() && (!old.dim.equals(dim) || old.pos != pos)) {
                ServerLevel ol = sl.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(old.dim)));
                BlockPos op = BlockPos.of(old.pos);
                if (ol != null && ol.isLoaded(op) && ol.getBlockEntity(op) instanceof NetDevice od && od.be() != be && !d.sameDevice(od.be())
                        && ni.id.equals(od.netIdentity().id)) {
                    ni.id = UUID.randomUUID();
                    ni.fixed = null;
                    changed = true;
                }
            }
        }
        var e = dir.register(ni.id, d.netKind(), ni.fixed);
        if (!e.dim.equals(dim) || e.pos != pos || changed) {
            e.dim = dim;
            e.pos = pos;
            data.setDirty();
        }
        e.seen = sl.getServer().getTickCount();
        if (changed) d.netChanged();
        return e;
    }

    /** Sets (ip != null) or clears (null: automatic) the fixed address of a device. */
    public static AddressDirectory.Result setFixed(NetDevice d, @Nullable Ip4 ip) {
        var e = ensure(d);
        if (e == null || !(d.be().getLevel() instanceof ServerLevel sl)) return AddressDirectory.Result.INVALID;
        Data data = data(sl.getServer());
        NetIdentity ni = d.netIdentity();
        if (ip == null) {
            data.dir.clearFixed(ni.id);
            ni.fixed = null;
        } else {
            var r = data.dir.setFixed(ni.id, ip);
            if (r != AddressDirectory.Result.OK) return r;
            ni.fixed = ip;
        }
        data.setDirty();
        d.netChanged();
        return AddressDirectory.Result.OK;
    }

    /** Every 200 ticks, called by a device that has an identity: keeps its entry current, forgets the devices that are gone. */
    public static void maintain(NetDevice d) {
        BlockEntity be = d.be();
        if (!(be.getLevel() instanceof ServerLevel sl) || !Config.netEnabled() || !d.netIdentity().has()) return;
        ensure(d);
        MinecraftServer server = sl.getServer();
        long tick = server.getTickCount();
        if (lastMaintain != Long.MIN_VALUE && tick - lastMaintain < MAINTAIN_TICKS / 2 && tick >= lastMaintain) return;
        lastMaintain = tick;
        Data data = data(server);
        for (var e : data.dir.all()) {
            ServerLevel lv = e.dim.isEmpty() ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(e.dim)));
            if (lv == null) continue;
            BlockPos p = BlockPos.of(e.pos);
            if (!lv.isLoaded(p)) continue;
            if (lv.getBlockEntity(p) instanceof NetDevice nd && e.id.equals(nd.netIdentity().id)) {
                e.seen = tick;
            } else if (tick - e.seen > FORGET_TICKS) {
                data.dir.remove(e.id);
                data.setDirty();
            }
        }
    }

    // ---- text for the pages and messages

    public static String mac(UUID id) {
        return Mac.format(id);
    }

    public static ResourceKey<Level> dimKey(String dim) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dim));
    }
}

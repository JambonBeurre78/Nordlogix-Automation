package com.jambonbeurre78.automation.net;

import com.jambonbeurre78.automation.net.lan.Ip4;
import net.minecraft.nbt.CompoundTag;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * What a networked device keeps in its own save: its id (the MAC is derived from it) and the fixed address a player gave it, if
 * any. Created on first use (never for a device nobody touched): a world without the network feature has none of these keys.
 */
public final class NetIdentity {
    @Nullable public UUID id;
    @Nullable public Ip4 fixed;

    public boolean has() { return id != null; }

    public void save(CompoundTag tag) {
        if (id == null) return;
        CompoundTag t = new CompoundTag();
        t.putUUID("Id", id);
        if (fixed != null) t.putString("Ip", fixed.toString());
        tag.put("NxNet", t);
    }

    public void load(CompoundTag tag) {
        id = null;
        fixed = null;
        if (!tag.contains("NxNet", 10)) return;
        CompoundTag t = tag.getCompound("NxNet");
        if (t.hasUUID("Id")) id = t.getUUID("Id");
        if (id != null && t.contains("Ip", 8)) fixed = Ip4.parse(t.getString("Ip"));
    }

    public void copyFrom(NetIdentity o) {
        id = o.id;
        fixed = o.fixed;
    }
}

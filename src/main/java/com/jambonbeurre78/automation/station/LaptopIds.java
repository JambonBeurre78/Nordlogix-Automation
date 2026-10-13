package com.jambonbeurre78.automation.station;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Hands out laptop numbers (like ComputerCraft computer ids): each number is a folder of the world. */
public class LaptopIds extends SavedData {
    private int last;

    public static int next(MinecraftServer server) {
        LaptopIds ids = server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(LaptopIds::new, LaptopIds::load, null), "mcautomation_laptops");
        ids.last++;
        ids.setDirty();
        return ids.last;
    }

    private static LaptopIds load(CompoundTag t, HolderLookup.Provider reg) {
        LaptopIds ids = new LaptopIds();
        ids.last = t.getInt("Last");
        return ids;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider reg) {
        t.putInt("Last", last);
        return t;
    }
}

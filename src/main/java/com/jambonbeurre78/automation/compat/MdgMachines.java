package com.jambonbeurre78.automation.compat;

import java.lang.reflect.Method;
import java.util.Map;
import javax.annotation.Nullable;
import com.jambonbeurre78.automation.Log;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/** Mekanism Diesel Generators' machine signals and commands (its MachineInfo API), by reflection. */
public final class MdgMachines {
    private MdgMachines() {}

    private static Method kind, read, write;
    private static boolean tried;

    private static boolean ready() {
        if (!tried) {
            tried = true;
            if (ModList.get().isLoaded("mekanismdieselgenerators")) try {
                Class<?> c = Class.forName("com.jambonbeurre78.mdg.api.MachineInfo");
                kind = c.getMethod("kind", Level.class, BlockPos.class);
                read = c.getMethod("read", Level.class, BlockPos.class);
                write = c.getMethod("write", Level.class, BlockPos.class, String.class, double.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                Log.warnOnce("MdgMachines.init", "MDG API for MdgMachines not usable, the link is off", e);
            }
        }
        return read != null;
    }

    /** The MDG machine's id at pos ("separator"...), or null. */
    @Nullable
    public static String kind(Level level, BlockPos pos) {
        if (!ready()) return null;
        try {
            return (String) kind.invoke(null, level, pos);
        } catch (ReflectiveOperationException e) {
            Log.warnOnce("MdgMachines.kind", "MDG call MdgMachines.kind failed", e);
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Double> read(Level level, BlockPos pos) {
        if (!ready()) return Map.of();
        try {
            return (Map<String, Double>) read.invoke(null, level, pos);
        } catch (ReflectiveOperationException e) {
            Log.warnOnce("MdgMachines.read", "MDG call MdgMachines.read failed", e);
            return Map.of();
        }
    }

    public static boolean write(Level level, BlockPos pos, String key, double value) {
        if (!ready()) return false;
        try {
            return (boolean) write.invoke(null, level, pos, key, value);
        } catch (ReflectiveOperationException e) {
            Log.warnOnce("MdgMachines.write", "MDG call MdgMachines.write failed", e);
            return false;
        }
    }
}

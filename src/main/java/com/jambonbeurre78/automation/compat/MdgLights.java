package com.jambonbeurre78.automation.compat;

import java.lang.reflect.Method;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/** Mekanism Diesel Generators' wireless light channels (its LightChannels API), by reflection: soft dependency. */
public final class MdgLights {
    private MdgLights() {}

    private static Method set, isOn;
    private static boolean tried;

    private static boolean ready() {
        if (!tried) {
            tried = true;
            if (ModList.get().isLoaded("mekanismdieselgenerators")) try {
                Class<?> c = Class.forName("com.jambonbeurre78.mdg.api.LightChannels");
                set = c.getMethod("setChannel", Level.class, int.class, boolean.class);
                isOn = c.getMethod("isOn", Level.class, int.class);
            } catch (ReflectiveOperationException ignored) { }
        }
        return set != null;
    }

    /** Whether MDG's lights are there to be switched. */
    public static boolean available() {
        return ready();
    }

    /** Switches an MDG light channel (1..64) of the level's dimension; false without MDG or when nothing changed. */
    public static boolean set(Level level, int channel, boolean on) {
        if (!ready()) return false;
        try {
            return (boolean) set.invoke(null, level, channel, on);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    public static boolean isOn(Level level, int channel) {
        if (!ready()) return false;
        try {
            return (boolean) isOn.invoke(null, level, channel);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}

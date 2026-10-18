package com.jambonbeurre78.automation.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;

/** Mekanism Diesel Generators' electric motors (any block of a big motor, a small motor's body) through its MotorSpeed API. */
public final class MdgMotors {
    private MdgMotors() {}

    private static Method driveEnd, set;
    private static boolean tried;

    private static boolean ready() {
        if (!tried) {
            tried = true;
            if (ModList.get().isLoaded("mekanismdieselgenerators")) try {
                Class<?> c = Class.forName("com.jambonbeurre78.mdg.api.MotorSpeed");
                driveEnd = c.getMethod("driveEnd", Level.class, BlockPos.class);
                set = c.getMethod("set", Level.class, BlockPos.class, int.class);
            } catch (ReflectiveOperationException ignored) { }
        }
        return set != null;
    }

    /** Whether the block at pos belongs to an MDG motor. */
    public static boolean isMotor(Level level, BlockPos pos) {
        if (!ready()) return false;
        try {
            return driveEnd.invoke(null, level, pos) != null;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    public static boolean set(Level level, BlockPos pos, int rpm) {
        if (!ready()) return false;
        try {
            return (boolean) set.invoke(null, level, pos, rpm);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}

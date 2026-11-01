package com.jambonbeurre78.automation.compat;

import com.jambonbeurre78.automation.Log;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;

/** Mekanism Diesel Generators' electric motors (any block of a big motor, a small motor's body) through its MotorSpeed API. */
public final class MdgMotors {
    private MdgMotors() {}

    private static Method driveEnd, set, supervise, supervised;
    /** Game tests stand in for the MDG motors: which blocks are motors, and where the speed settings go. */
    public static java.util.function.Predicate<BlockPos> testMotor;
    public static java.util.function.BiConsumer<BlockPos, Integer> testSet;
    private static boolean tried;

    private static boolean ready() {
        if (!tried) {
            tried = true;
            if (ModList.get().isLoaded("mekanismdieselgenerators")) try {
                Class<?> c = Class.forName("com.jambonbeurre78.mdg.api.MotorSpeed");
                driveEnd = c.getMethod("driveEnd", Level.class, BlockPos.class);
                set = c.getMethod("set", Level.class, BlockPos.class, int.class);
                supervise = Class.forName("com.jambonbeurre78.mdg.api.PlantControl").getMethod("supervise", Level.class, BlockPos.class, int.class);
                supervised = Class.forName("com.jambonbeurre78.mdg.api.PlantControl").getMethod("supervised", Level.class, BlockPos.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                Log.warnOnce("MdgMotors.init", "MDG API for MdgMotors not usable, the link is off", e);
            }
        }
        return set != null;
    }

    /** Whether the block at pos belongs to an MDG motor. */
    public static boolean isMotor(Level level, BlockPos pos) {
        if (testMotor != null) return testMotor.test(pos);
        if (!ready()) return false;
        try {
            return driveEnd.invoke(null, level, pos) != null;
        } catch (ReflectiveOperationException e) {
            Log.warnOnce("MdgMotors.isMotor", "MDG call MdgMotors.isMotor failed", e);
            return false;
        }
    }

    public static boolean set(Level level, BlockPos pos, int rpm) {
        if (testSet != null) {
            testSet.accept(pos, rpm);
            return true;
        }
        if (!ready()) return false;
        try {
            return (boolean) set.invoke(null, level, pos, rpm);
        } catch (ReflectiveOperationException e) {
            Log.warnOnce("MdgMotors.set", "MDG call MdgMotors.set failed", e);
            return false;
        }
    }

    /** A running PLC watching an MDG machine through a coupler keeps it supervised (it runs 40 % better). */
    public static void supervise(Level level, BlockPos pos, int ticks) {
        if (!ready() || supervise == null) return;
        try {
            supervise.invoke(null, level, pos, ticks);
        } catch (ReflectiveOperationException e) { Log.warnOnce("MdgMotors.supervise", "MDG call MdgMotors.supervise failed", e); }
    }

    public static boolean supervised(Level level, BlockPos pos) {
        if (!ready() || supervised == null) return false;
        try {
            return (boolean) supervised.invoke(null, level, pos);
        } catch (ReflectiveOperationException e) {
            Log.warnOnce("MdgMotors.supervised", "MDG call MdgMotors.supervised failed", e);
            return false;
        }
    }
}

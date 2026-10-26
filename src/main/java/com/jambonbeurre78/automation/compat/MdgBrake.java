package com.jambonbeurre78.automation.compat;

import com.jambonbeurre78.automation.Log;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;

/**
 * Mekanism Diesel Generators' brake API (MotorBrake): the kinetic energy of a motor, taking energy out of it and its own speed
 * ramps. Called by reflection; while the API is missing (older MDG) the motor just runs down freely and the drive keeps its
 * own model of the braking (one warning in the log).
 */
public final class MdgBrake {
    private MdgBrake() {}

    private static Method kinetic, brake, ramp;
    private static boolean tried;

    private static boolean ready() {
        if (!tried) {
            tried = true;
            if (ModList.get().isLoaded("mekanismdieselgenerators")) try {
                Class<?> c = Class.forName("com.jambonbeurre78.mdg.api.MotorBrake");
                kinetic = c.getMethod("kineticEnergy", Level.class, BlockPos.class);
                brake = c.getMethod("brake", Level.class, BlockPos.class, int.class, boolean.class);
                ramp = c.getMethod("setRamp", Level.class, BlockPos.class, int.class, int.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                kinetic = brake = ramp = null;
                Log.warnOnce("MdgBrake.init", "MDG MotorBrake API not found: drives let the motors run down freely", e);
            }
        }
        return kinetic != null;
    }

    public static boolean available() { return ready(); }

    /** Kinetic energy (FE) of the motor at pos, or -1 when unknown. */
    public static double kineticEnergy(Level level, BlockPos pos) {
        if (!ready()) return -1;
        try {
            return ((Number) kinetic.invoke(null, level, pos)).doubleValue();
        } catch (ReflectiveOperationException e) {
            Log.warnOnce("MdgBrake.kinetic", "MDG call MotorBrake.kineticEnergy failed", e);
            return -1;
        }
    }

    /** Takes up to maxFe out of the motor in one tick; returns what it gave (0 without the API). */
    public static int brake(Level level, BlockPos pos, int maxFe, boolean simulate) {
        if (!ready()) return 0;
        try {
            return ((Number) brake.invoke(null, level, pos, maxFe, simulate)).intValue();
        } catch (ReflectiveOperationException e) {
            Log.warnOnce("MdgBrake.brake", "MDG call MotorBrake.brake failed", e);
            return 0;
        }
    }

    /** Sets the motor's own speed ramps (ticks for 256 rpm); false when the motor or the API cannot. */
    public static boolean setRamp(Level level, BlockPos pos, int accelTicks, int decelTicks) {
        if (!ready()) return false;
        try {
            return (boolean) ramp.invoke(null, level, pos, accelTicks, decelTicks);
        } catch (ReflectiveOperationException e) {
            Log.warnOnce("MdgBrake.setRamp", "MDG call MotorBrake.setRamp failed", e);
            return false;
        }
    }
}

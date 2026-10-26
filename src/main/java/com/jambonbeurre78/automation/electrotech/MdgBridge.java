package com.jambonbeurre78.automation.electrotech;

import com.jambonbeurre78.automation.compat.MdgMachines;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/**
 * Mekanism Diesel Generators' motors seen from a motor output (soft dependency, through Nordlogix's MachineInfo link): any
 * motor of the mod answers, the small motors, the three-phase W22 / medium motors (any block of the multiblock) and the 5 MW
 * synchronous one. FE goes in through their energy inlets like into any block; this reads speed, winding temperature and trip.
 * Extension point for later lots: a soft starter or drive would command the speed through MDG's MotorSpeed API here.
 */
public final class MdgBridge {
    private MdgBridge() {}

    /** {rpm, winding degC, tripped 0/1} of the motor the block at pos belongs to, or null when it is no MDG motor. */
    @Nullable
    public static float[] motor(Level level, BlockPos pos) {
        var m = MdgMachines.read(level, pos);
        if (m.isEmpty() || !m.containsKey("WINDING_C")) return null;
        return new float[]{m.getOrDefault("RPM", 0.0).floatValue(), m.get("WINDING_C").floatValue(), m.getOrDefault("TRIPPED", 0.0) != 0 ? 1f : 0f};
    }

    /** Sets the speed setpoint of an MDG motor (rpm, -256..256, any value): the hook of a later drive / soft starter. */
    public static boolean setSpeed(Level level, BlockPos pos, int rpm) {
        return com.jambonbeurre78.automation.compat.MdgMotors.set(level, pos, rpm);
    }
}

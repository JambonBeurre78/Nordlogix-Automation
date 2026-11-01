package com.jambonbeurre78.automation.sensor;

import com.jambonbeurre78.automation.compat.CreateProbe;
import com.jambonbeurre78.automation.compat.MdgMachines;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * What an encoder, an angle sensor or a Hall sensor reads from the block it looks at: the speed of a Create shaft or kinetic machine,
 * of an MDG motor (its RPM signal), the extension of a rope pulley or piston, the travel of a gantry. NaN = nothing there. Game tests
 * stand in for the machines with the two hooks.
 */
public final class ShaftSource {
    private ShaftSource() {}

    /** Speed (rpm) of the block at a position, NaN = none; replaces the real lookup when set. */
    public static ToDoubleFunction<BlockPos> testRpm;
    /** Extension (blocks) of a linear mover at a position, NaN = none. */
    public static ToDoubleFunction<BlockPos> testLinear;

    private static boolean create() { return ModList.get().isLoaded("create"); }

    public static double rpm(Level level, BlockPos pos) {
        if (testRpm != null) return testRpm.applyAsDouble(pos);
        if (!level.hasChunkAt(pos)) return Double.NaN;
        if (create()) {
            double r = CreateProbe.rpm(level, pos);
            if (!Double.isNaN(r)) return r;
        }
        Map<String, Double> m = MdgMachines.read(level, pos);
        Double r = m.get("RPM");
        return r == null ? Double.NaN : r;
    }

    /** Absolute extension of a rope pulley / piston in blocks, NaN = none. */
    public static double linear(Level level, BlockPos pos) {
        if (testLinear != null) return testLinear.applyAsDouble(pos);
        if (!level.hasChunkAt(pos) || !create()) return Double.NaN;
        return CreateProbe.linear(level, pos);
    }

    /** Travel speed (blocks per tick) of a gantry on the shaft at pos, NaN = none. */
    public static double gantry(Level level, BlockPos pos) {
        if (testLinear != null || !level.hasChunkAt(pos) || !create()) return Double.NaN;
        return CreateProbe.gantry(level, pos);
    }

    /** Whether a Create belt / depot cell carries an item in its middle. */
    public static boolean itemOnBelt(Level level, BlockPos pos) {
        return create() && level.hasChunkAt(pos) && CreateProbe.itemOn(level, pos);
    }
}

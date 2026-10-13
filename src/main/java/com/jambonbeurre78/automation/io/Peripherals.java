package com.jambonbeurre78.automation.io;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * The ComputerCraft peripheral API read natively, no computer needed: set by the ComputerCraft compat when CC is loaded
 * (the "peripheral" of a block is what a computer would see next to it: Mekanism machines, MDG engines, any mod's).
 */
public final class Peripherals {
    private Peripherals() {}

    public interface Access {
        /** Type of the peripheral on the block (e.g. "digitalMiner"), null if the block has none. */
        String type(Level level, BlockPos target, Direction side);

        /** Names of its methods, empty if none. */
        List<String> methods(Level level, BlockPos target, Direction side);

        /** Calls a method; the first returned value (numbers, booleans, strings, maps), null on error. A dotted name digs in a table: "getTanks.cold.amount". */
        Object call(Level level, BlockPos target, Direction side, String method, Object... args);
    }

    public static Access ACCESS;
}

package com.jambonbeurre78.automation.compat;

import com.simibubi.create.content.contraptions.piston.LinearActuatorBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.gantry.GantryShaftBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Create only (loaded when Create is present): what the sensors read from Create blocks, see sensor/ShaftSource. */
public final class CreateProbe {
    private CreateProbe() {}

    /** Speed (rpm, signed) of the kinetic block at pos, NaN if it is none. */
    public static double rpm(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof KineticBlockEntity k ? k.getSpeed() : Double.NaN;
    }

    /** Extension of a rope pulley / mechanical piston in blocks, NaN if the block is none. */
    public static double linear(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof LinearActuatorBlockEntity a ? a.offset : Double.NaN;
    }

    /** Travel speed of the carriages on a gantry shaft in blocks per tick, NaN if the block is no gantry shaft. */
    public static double gantry(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof GantryShaftBlockEntity g ? g.getPinionMovementSpeed() : Double.NaN;
    }

    /** Whether an item rests on the depot / is carried through the middle of the belt block at pos. */
    public static boolean itemOn(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return false;
        DepotBehaviour depot = BlockEntityBehaviour.get(be, DepotBehaviour.TYPE);
        if (depot != null) return !depot.getHeldItemStack().isEmpty();
        if (be instanceof BeltBlockEntity belt) {
            BeltBlockEntity ctl = belt.getControllerBE();
            if (ctl == null || ctl.getInventory() == null) return false;
            for (var t : ctl.getInventory().getTransportedItems()) {
                float frac = t.beltPosition - belt.index;
                if (frac >= 0.1f && frac < 0.9f) return true;
            }
        }
        return false;
    }
}

package com.jambonbeurre78.automation.compat;

import com.simibubi.create.content.kinetics.belt.BeltBlock;
import com.simibubi.create.content.kinetics.belt.BeltPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

import javax.annotation.Nullable;

/** Create only (loaded when Create is present): the pieces of the factory demos, a belt line, a depot, a motor, a press. */
public final class FactoryCreate {
    private FactoryCreate() {}

    @Nullable
    public static Block block(String id) {
        ResourceLocation rl = ResourceLocation.parse(id);
        return BuiltInRegistries.BLOCK.containsKey(rl) ? BuiltInRegistries.BLOCK.get(rl) : null;
    }

    private static BlockState facing(Block b, Direction d) {
        BlockState st = b.defaultBlockState();
        if (b.getStateDefinition().getProperty("facing") instanceof DirectionProperty dp) st = st.setValue(dp, d);
        else if (b.getStateDefinition().getProperty("horizontal_facing") instanceof DirectionProperty dp) st = st.setValue(dp, d);
        return st;
    }

    /** A creative motor at pos whose shaft points to `out`. False if Create has none. */
    public static boolean motor(ServerLevel level, BlockPos pos, Direction out) {
        Block m = block("create:creative_motor");
        if (m == null) return false;
        level.setBlock(pos, facing(m, out), Block.UPDATE_ALL);
        return true;
    }

    /** A belt line along +x from x0 to x1-1 (cells at pos.getX()...), a depot at the end and a creative motor beside the first belt; false if Create lacks a part. */
    public static boolean beltLine(ServerLevel level, BlockPos first, int cells, Direction motorSide) {
        Block belt = block("create:belt"), depot = block("create:depot");
        if (belt == null || depot == null || block("create:creative_motor") == null) return false;
        BlockState base = belt.defaultBlockState();
        for (int i = 0; i < cells; i++) {
            BlockState st = base.setValue(BeltBlock.HORIZONTAL_FACING, Direction.EAST)
                    .setValue(BeltBlock.PART, i == 0 ? BeltPart.START : i == cells - 1 ? BeltPart.END : BeltPart.MIDDLE);
            level.setBlock(first.east(i), st, Block.UPDATE_ALL);
        }
        BeltBlock.initBelt(level, first);
        level.setBlock(first.east(cells), depot.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos m = first.relative(motorSide);
        if (!motor(level, m, motorSide.getOpposite())) return false;
        // the belt runs towards +x with a negative speed from this side of the line
        CreateSpeed.setAt(level, m, -16);
        return true;
    }

    /** A depot with a mechanical press above it and a creative motor feeding the press from the east; false if Create lacks a part. */
    public static boolean pressStation(ServerLevel level, BlockPos depotPos) {
        Block depot = block("create:depot"), press = block("create:mechanical_press");
        if (depot == null || press == null || block("create:creative_motor") == null) return false;
        level.setBlock(depotPos, depot.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(depotPos.above(2), facing(press, Direction.EAST), Block.UPDATE_ALL);
        return motor(level, depotPos.above(2).east(), Direction.WEST);
    }
}

package com.jambonbeurre78.automation.electrotech;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/** A thin cable block that joins its neighbours like a small pipe: a core and an arm on every connected side. */
public abstract class CableBlock extends Block {
    public static final Map<Direction, BooleanProperty> SIDE = new EnumMap<>(Direction.class);

    static {
        SIDE.put(Direction.NORTH, BlockStateProperties.NORTH);
        SIDE.put(Direction.EAST, BlockStateProperties.EAST);
        SIDE.put(Direction.SOUTH, BlockStateProperties.SOUTH);
        SIDE.put(Direction.WEST, BlockStateProperties.WEST);
        SIDE.put(Direction.UP, BlockStateProperties.UP);
        SIDE.put(Direction.DOWN, BlockStateProperties.DOWN);
    }

    private final VoxelShape[] shapes = new VoxelShape[64];
    private final double lo, hi;

    protected CableBlock(Properties p, int thicknessPx) {
        super(p);
        lo = (16 - thicknessPx) / 32.0;
        hi = 1 - lo;
        var s = stateDefinition.any();
        for (var e : SIDE.values()) s = s.setValue(e, false);
        registerDefaultState(s);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        for (var e : SIDE.values()) b.add(e);
    }

    /** Whether the cable joins whatever is on the side d of pos. */
    protected abstract boolean joins(Level level, BlockPos pos, Direction d);

    /** Called when the cable or its neighbourhood changed: the topology of the cabinets' cable networks changes with it. */
    protected void changed(Level level) {
        CabinetBlockEntity.bump();
    }

    public BlockState connections(Level level, BlockPos pos, BlockState s) {
        for (Direction d : Direction.values()) s = s.setValue(SIDE.get(d), joins(level, pos, d));
        return s;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (level.isClientSide) return;
        BlockState n = connections(level, pos, state);
        if (n != state) level.setBlock(pos, n, Block.UPDATE_CLIENTS);
        changed(level);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        if (!level.isClientSide) changed(level);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        if (level.isClientSide) return;
        BlockState n = connections(level, pos, state);
        if (n != state) level.setBlock(pos, n, Block.UPDATE_CLIENTS);
        changed(level);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        int mask = 0;
        for (Direction d : Direction.values()) if (s.getValue(SIDE.get(d))) mask |= 1 << d.ordinal();
        VoxelShape v = shapes[mask];
        if (v == null) {
            v = Shapes.box(lo, lo, lo, hi, hi, hi);
            for (Direction d : Direction.values())
                if ((mask >> d.ordinal() & 1) != 0) {
                    double x0 = d.getStepX() < 0 ? 0 : lo, x1 = d.getStepX() > 0 ? 1 : hi, y0 = d.getStepY() < 0 ? 0 : lo, y1 = d.getStepY() > 0 ? 1 : hi,
                            z0 = d.getStepZ() < 0 ? 0 : lo, z1 = d.getStepZ() > 0 ? 1 : hi;
                    v = Shapes.or(v, Shapes.box(x0, y0, z0, x1, y1, z1));
                }
            shapes[mask] = v;
        }
        return v;
    }
}

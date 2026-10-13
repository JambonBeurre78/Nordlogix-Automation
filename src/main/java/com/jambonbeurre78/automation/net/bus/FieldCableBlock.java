package com.jambonbeurre78.automation.net.bus;

import com.jambonbeurre78.automation.cabinet.CabinetSectionBlock;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;

import java.util.Map;

/**
 * The field cable: power, I/O signals and the device bus in one jacket. It joins other cables, cabinet sections, I/O
 * modules, motor terminals, modems and any block that gives or takes energy.
 */
public class FieldCableBlock extends Block {
    public static final Map<Direction, BooleanProperty> SIDES = PipeBlock.PROPERTY_BY_DIRECTION;
    private static final VoxelShape CORE = Block.box(5, 5, 5, 11, 11, 11);
    private static final Map<Direction, VoxelShape> ARMS = Map.of(
            Direction.NORTH, Block.box(5, 5, 0, 11, 11, 5), Direction.SOUTH, Block.box(5, 5, 11, 11, 11, 16),
            Direction.WEST, Block.box(0, 5, 5, 5, 11, 11), Direction.EAST, Block.box(11, 5, 5, 16, 11, 11),
            Direction.DOWN, Block.box(5, 0, 5, 11, 5, 11), Direction.UP, Block.box(5, 11, 5, 11, 16, 11));

    public FieldCableBlock(Properties p) {
        super(p);
        BlockState s = stateDefinition.any();
        for (BooleanProperty b : SIDES.values()) s = s.setValue(b, false);
        registerDefaultState(s);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return simpleCodec(FieldCableBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        SIDES.values().forEach(b::add);
    }

    /** Whether the cable joins the block on that side. */
    public static boolean joins(LevelAccessor level, BlockPos pos, Direction d) {
        BlockPos q = pos.relative(d);
        Block b = level.getBlockState(q).getBlock();
        if (b instanceof FieldCableBlock || b instanceof CabinetSectionBlock || BusNetwork.isDevice(b)) return true;
        return level instanceof Level l && l.getCapability(Capabilities.EnergyStorage.BLOCK, q, d.getOpposite()) != null;
    }

    private BlockState connect(BlockState s, LevelAccessor level, BlockPos pos) {
        for (Direction d : Direction.values()) s = s.setValue(SIDES.get(d), joins(level, pos, d));
        return s;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return connect(defaultBlockState(), ctx.getLevel(), ctx.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState s, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (level instanceof Level l) BusNetwork.invalidate(l);
        return s.setValue(SIDES.get(dir), joins(level, pos, dir));
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        BusNetwork.invalidate(level);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        BusNetwork.invalidate(level);
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        VoxelShape v = CORE;
        for (Direction d : Direction.values()) if (s.getValue(SIDES.get(d))) v = Shapes.or(v, ARMS.get(d));
        return v;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }
}

package com.jambonbeurre78.automation.io;

import com.jambonbeurre78.automation.net.bus.BusDevice;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * Data probe: put it against any machine (Mekanism, Modern Industrialization, MDG, a tank, a chest...), it reads the energy,
 * fluid and item capabilities of the block it faces and gives them to the cabinet on the bus, no computer needed. Probe n
 * (channel 0..3) fills %MW(16 + 4n) .. %MW(19 + 4n): energy %, fluid mB, fluid %, item count. Right click: next channel
 * (sneak: previous), shows the machine and its values.
 */
public class ProbeBlock extends BaseEntityBlock implements BusDevice {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final IntegerProperty CHANNEL = IntegerProperty.create("channel", 0, 3);

    public ProbeBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CHANNEL, 0));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(ProbeBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, CHANNEL);
    }

    /** Reads the block it was placed against. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getClickedFace().getOpposite());
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return switch (state.getValue(FACING)) {
            case NORTH -> Block.box(4, 4, 0, 12, 12, 10);
            case SOUTH -> Block.box(4, 4, 6, 12, 12, 16);
            case WEST -> Block.box(0, 4, 4, 10, 12, 12);
            case EAST -> Block.box(6, 4, 4, 16, 12, 12);
            case UP -> Block.box(4, 6, 4, 12, 16, 12);
            case DOWN -> Block.box(4, 0, 4, 12, 10, 12);
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        int ch = Math.floorMod(state.getValue(CHANNEL) + (player.isShiftKeyDown() ? -1 : 1), 4);
        level.setBlock(pos, state.setValue(CHANNEL, ch), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof ProbeBlockEntity be) player.displayClientMessage(be.describe(), false);
        return InteractionResult.CONSUME;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ProbeBlockEntity(pos, state);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!old.is(this)) com.jambonbeurre78.automation.net.bus.BusNetwork.invalidate(level);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        if (!now.is(this)) com.jambonbeurre78.automation.net.bus.BusNetwork.invalidate(level);
        super.onRemove(state, level, pos, now, moving);
    }
}

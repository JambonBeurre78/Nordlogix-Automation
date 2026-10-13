package com.jambonbeurre78.automation.cabinet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import com.mojang.serialization.MapCodec;

import javax.annotation.Nullable;

/**
 * The controller cabinet: 2 blocks wide, 2 high, 1 deep, placed in one go, its front towards the player. CELL = lx + 2 ly
 * (lx along the cabinet, towards FACING's clockwise side). Cell 0 holds the controller. Right click opens the doors and
 * the cabinet screen; they close when the last viewer leaves.
 */
public class CabinetBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final IntegerProperty CELL = IntegerProperty.create("cell", 0, 3);
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final MapCodec<CabinetBlock> CODEC = simpleCodec(CabinetBlock::new);

    public CabinetBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CELL, 0).setValue(OPEN, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, CELL, OPEN);
    }

    /** World position of cell (lx, ly) of a cabinet whose cell 0 is at origin. */
    public static BlockPos cellPos(BlockPos origin, Direction facing, int cell) {
        return origin.relative(facing.getClockWise(), cell % 2).above(cell / 2);
    }

    public static BlockPos origin(BlockPos pos, BlockState state) {
        int cell = state.getValue(CELL);
        return pos.relative(state.getValue(FACING).getCounterClockWise(), cell % 2).below(cell / 2);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction facing = ctx.getHorizontalDirection().getOpposite();
        // the clicked block is the cabinet's left half seen from the front: it grows to the player's right
        BlockPos origin = ctx.getClickedPos().relative(facing.getCounterClockWise());
        BlockState s = defaultBlockState().setValue(FACING, facing);
        for (int c = 0; c < 4; c++) {
            BlockPos p = cellPos(origin, facing, c);
            if (!p.equals(ctx.getClickedPos()) && !ctx.getLevel().getBlockState(p).canBeReplaced(ctx)) return null;
            if (!ctx.getLevel().isInWorldBounds(p)) return null;
        }
        return s.setValue(CELL, 1);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (level.isClientSide) return;
        Direction facing = state.getValue(FACING);
        BlockPos origin = origin(pos, state);
        for (int c = 0; c < 4; c++) {
            BlockPos p = cellPos(origin, facing, c);
            if (!p.equals(pos)) level.setBlock(p, state.setValue(CELL, c), Block.UPDATE_ALL);
        }
        if (level.getBlockEntity(origin) instanceof CabinetBlockEntity be) be.linkNearbyModules();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        boolean gone = !newState.is(this);
        super.onRemove(state, level, pos, newState, moved);
        if (!gone || level.isClientSide) return;
        BlockPos origin = origin(pos, state);
        Direction facing = state.getValue(FACING);
        for (int c = 0; c < 4; c++) {
            BlockPos p = cellPos(origin, facing, c);
            BlockState ps = level.getBlockState(p);
            if (!p.equals(pos) && ps.is(this) && ps.getValue(CELL) == c) {
                // the controller cell carries the drop (loot table: cell 0 only)
                if (c == 0 && state.getValue(CELL) != 0) level.destroyBlock(p, true);
                else level.removeBlock(p, false);
            }
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(origin(pos, state)) instanceof CabinetBlockEntity be) be.openFor(player);
        return InteractionResult.CONSUME;
    }

    /** Opens or closes the doors of the whole cabinet. */
    public static void setOpen(Level level, BlockPos origin, boolean open) {
        BlockState s = level.getBlockState(origin);
        if (!(s.getBlock() instanceof CabinetBlock) || s.getValue(OPEN) == open) return;
        Direction facing = s.getValue(FACING);
        for (int c = 0; c < 4; c++) {
            BlockPos p = cellPos(origin, facing, c);
            BlockState ps = level.getBlockState(p);
            if (ps.getBlock() instanceof CabinetBlock) level.setBlock(p, ps.setValue(OPEN, open), Block.UPDATE_CLIENTS);
        }
        level.playSound(null, origin.relative(facing.getClockWise()).above(), open ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE,
                SoundSource.BLOCKS, 0.8f, open ? 1.1f : 1.0f);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(CELL) == 0 ? new CabinetBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != com.jambonbeurre78.automation.Automation.CABINET_BE.get()) return null;
        return (l, p, s, be) -> ((CabinetBlockEntity) be).serverTick();
    }
}

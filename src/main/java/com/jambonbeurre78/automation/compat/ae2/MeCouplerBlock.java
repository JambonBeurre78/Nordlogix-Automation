package com.jambonbeurre78.automation.compat.ae2;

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
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

/**
 * The ME coupler: its back plugs onto an AE2 cable (it is a node of that grid), its head touches a field cable (or a
 * cabinet): the cabinet then sees the ME stock of up to 8 items as %MW8..%MW15. Sneak + right click with an item: watch it
 * (the next free word); sneak + empty hand: forget them all; right click: list the stocks.
 */
public class MeCouplerBlock extends HorizontalDirectionalBlock implements EntityBlock, com.jambonbeurre78.automation.net.bus.BusUplink {
    private static final VoxelShape N = Block.box(4, 4, 0, 12, 12, 16), S = Block.box(4, 4, 0, 12, 12, 16),
            E = Block.box(0, 4, 4, 16, 12, 12);

    public MeCouplerBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return simpleCodec(MeCouplerBlock::new);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return state.getValue(FACING).getAxis() == Direction.Axis.X ? E : N;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof MeCouplerBlockEntity be)) return InteractionResult.PASS;
        if (player.isShiftKeyDown()) {
            be.clearWatched();
            player.displayClientMessage(Component.translatable("message.mcautomation.me_coupler.cleared"), true);
        } else {
            player.displayClientMessage(be.describe(), false);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                                   Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (!player.isShiftKeyDown() || stack.isEmpty()) return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return net.minecraft.world.ItemInteractionResult.SUCCESS;
        if (level.getBlockEntity(pos) instanceof MeCouplerBlockEntity be) {
            int w = be.watch(stack.getItem());
            player.displayClientMessage(w < 0 ? Component.translatable("message.mcautomation.me_coupler.full")
                    : Component.translatable("message.mcautomation.me_coupler.watching", stack.getHoverName(), "%MW" + (8 + w)), true);
        }
        return net.minecraft.world.ItemInteractionResult.CONSUME;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MeCouplerBlockEntity(pos, state);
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
